package malteish.athlete.health

import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import malteish.waistline.Nutrients

// The persisted data contract is openScale 3.1.5, database 20. IDs and original units survive a round trip.
@Serializable
data class ScaleProfile(
    val id: Long, val name: String, val icon: String, val birthDate: Long, val gender: String,
    val heightCm: Double, val activityLevel: String, val useAssistedWeighing: Boolean, val amputations: String,
)

@Serializable
data class ScaleType(
    val id: Long, val identity: String, val name: String?, val color: Long, val icon: String,
    val unit: String, val inputType: String, val displayOrder: Long, val isDerived: Boolean,
    val isEnabled: Boolean, val isPinned: Boolean, val isOnRightYAxis: Boolean, val isInternal: Boolean,
    val evaluationOverride: String?,
)

@Serializable
data class ScaleEvent(val id: Long, val userId: Long, val timestamp: Long, val source: String)

@Serializable
data class ScaleValue(
    val id: Long, val measurementId: Long, val typeId: Long, val floatValue: Double? = null,
    val intValue: Long? = null, val textValue: String? = null, val dateValue: Long? = null, val inherited: Boolean = false,
)

@Serializable
data class ScaleGoal(
    val userId: Long, val measurementTypeId: Long, val goalValue: Double, val goalTargetDate: Long?, val startDate: Long,
)

val scaleImageName = Regex("""[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\.jpg""")

private val scaleUnits = mapOf("KG" to "kg", "LB" to "lb", "ST" to "st", "PERCENT" to "%", "CM" to "cm",
    "INCH" to "in", "KCAL" to "kcal", "BPM" to "bpm", "OHM" to "Ω", "NONE" to "")

val ScaleType.unitSymbol: String get() = scaleUnits.getValue(unit)

val ScaleType.area: Area? get() = when (identity) {
    "builtin.weight" -> Area.WEIGHT
    "builtin.body_fat" -> Area.FAT
    "builtin.water" -> Area.WATER
    "builtin.lbm" -> Area.LEAN
    "builtin.bone" -> Area.BONE
    "builtin.bmr" -> Area.BMR
    else -> null
}

private fun kilograms(value: Double, unit: String): Double? = when (unit) {
    "KG" -> value
    "LB" -> value * 0.45359237
    "ST" -> value * 14 * 0.45359237
    else -> null
}

private fun lengthInMm(value: Double, unit: String): Double? = when (unit) {
    "CM" -> value * 10
    "INCH" -> value * 25.4
    else -> null
}

@Serializable
data class ScaleData(
    val profiles: List<ScaleProfile>,
    val types: List<ScaleType>,
    val events: List<ScaleEvent>,
    val values: List<ScaleValue>,
    val goals: List<ScaleGoal>,
) {
    private val byType get() = types.associateBy { it.id }

    val photos get(): Set<String> {
        val images = types.filter { it.inputType == "IMAGE" }.map { it.id }.toSet()
        return values.filter { it.typeId in images }.mapNotNull { it.textValue?.takeIf(String::isNotEmpty) }.toSet()
    }

    fun checked(): ScaleData = apply {
        fun <T> ids(list: List<T>, key: (T) -> Long) =
            list.mapTo(hashSetOf(), key).also { ids -> require(ids.size == list.size && ids.all { it in 1..Int.MAX_VALUE }) }
        require(profiles.isNotEmpty())
        val users = ids(profiles, ScaleProfile::id)
        require(profiles.all { it.name.isNotBlank() && it.heightCm.isFinite() && it.gender in setOf("MALE", "FEMALE") &&
            it.activityLevel in setOf("SEDENTARY", "MILD", "MODERATE", "HEAVY", "EXTREME") })
        val fields = ids(types, ScaleType::id)
        require(types.map { it.identity }.toSet().size == types.size)
        require(types.all { it.identity.isNotBlank() && it.unit in scaleUnits &&
            it.inputType in setOf("FLOAT", "INT", "TEXT", "DATE", "TIME", "USER", "IMAGE", "SOURCE") })
        val measurements = ids(events, ScaleEvent::id)
        require(events.all { it.userId in users })
        require(events.distinctBy { it.userId to it.timestamp }.size == events.size)
        ids(values, ScaleValue::id)
        val index = byType
        require(values.all { it.typeId in fields && it.measurementId in measurements && it.floatValue?.isFinite() != false &&
            (index.getValue(it.typeId).inputType != "IMAGE" || it.textValue.isNullOrEmpty() || scaleImageName.matches(it.textValue)) })
        require(goals.all { it.userId in users && it.measurementTypeId in fields && it.goalValue.isFinite() })
        require(goals.distinctBy { it.userId to it.measurementTypeId }.size == goals.size)
    }

    fun select(profile: Long): ScaleData {
        val selected = events.filter { it.userId == profile }
        val wanted = selected.mapTo(hashSetOf()) { it.id }
        return copy(profiles = listOf(profiles.single { it.id == profile }), events = selected,
            values = values.filter { it.measurementId in wanted }, goals = goals.filter { it.userId == profile }).checked()
    }

    /** Values marked inherited are retained for return, never counted as new observations. */
    fun rows(zone: ZoneId, now: Instant): List<Reading> = buildList {
        profiles.single()
        val typeIndex = byType
        val entries = values.filterNot { it.inherited }.groupBy { it.measurementId }
        for (event in events) {
            val instant = Instant.ofEpochMilli(event.timestamp)
            val day = instant.atZone(zone).toLocalDate()
            val samples = entries[event.id].orEmpty()
            val weight = samples.singleOrNull { typeIndex.getValue(it.typeId).identity == "builtin.weight" }
            val kg = weight?.floatValue?.let { kilograms(it, typeIndex.getValue(weight.typeId).unit) }?.takeIf { it > 0 }
            for (sample in samples) {
                val type = typeIndex.getValue(sample.typeId)
                val raw = sample.floatValue ?: sample.intValue?.toDouble() ?: continue
                fun put(area: Area, amount: Double?, metric: String = area.metric, unit: String = area.unit) {
                    if (amount != null) add(Reading(area, Origins.OPEN_SCALE, sample.id.toString(), day, zone,
                        amount, metric, unit, instant, readAt = now))
                }
                val mass = kilograms(raw, type.unit)
                fun asMass() = mass ?: if (type.unit == "PERCENT") kg?.let { it * raw / 100 } else null
                when (type.identity) {
                    "builtin.weight" -> put(Area.WEIGHT, mass)
                    "builtin.body_fat" -> put(Area.FAT, if (type.unit == "PERCENT") raw else kg?.let { mass?.times(100)?.div(it) })
                    "builtin.water" -> put(Area.WATER, asMass())
                    "builtin.lbm" -> put(Area.LEAN, asMass())
                    "builtin.bone" -> put(Area.BONE, asMass())
                    "builtin.bmr" -> if (type.unit == "KCAL") put(Area.BMR, raw * Nutrients.KJ_PER_KCAL)
                    "builtin.caliper_1", "builtin.caliper_2", "builtin.caliper_3" ->
                        put(Area.CUSTOM, lengthInMm(raw, type.unit), "Caliper ${type.identity.last()}", "mm")
                    else -> if (type.inputType in setOf("FLOAT", "INT")) {
                        val label = type.name?.takeIf(String::isNotBlank)?.let { "$it · ${type.identity}" } ?: type.identity
                        put(Area.CUSTOM, raw, label, scaleUnits.getValue(type.unit))
                    }
                }
            }
        }
    }

    fun deleteEvent(id: Long) = copy(events = events.filterNot { it.id == id },
        values = values.filterNot { it.measurementId == id }).checked()

    fun correct(id: Long, value: Double): ScaleData {
        val original = values.single { it.id == id }
        require(original.floatValue != null && value.isFinite())
        return copy(values = values.map { if (it.id == id) it.copy(floatValue = value, inherited = false) else it }).checked()
    }

    fun encode(): ByteArray = Json.encodeToString(serializer(), checked()).encodeToByteArray()

    companion object {
        fun decode(bytes: ByteArray) = Json.decodeFromString(serializer(), bytes.decodeToString(throwOnInvalidSequence = true)).checked()
    }
}
