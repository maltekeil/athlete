package malteish.athlete.data

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import malteish.athlete.training.RunMeasure
import malteish.athlete.training.TrainingLimit

internal const val LIMITS_KEY = "running.limits.v1"
internal const val COMPARISON_KEY = "running.comparison.v1"
internal fun coverageKey(date: LocalDate) = "running.coverage.v1.$date"
internal fun trainingExtrasKey(id: String, strength: Boolean) = "training.extras.v1.${if (strength) "strength" else "endurance"}.$id"
private const val TRAINING_ORDER_PREFIX = "training.order.v1."
internal const val TRAINING_ORDERS_SQL = "SELECT * FROM setting WHERE `key` GLOB '$TRAINING_ORDER_PREFIX*' ORDER BY `key`"
internal fun trainingOrderKey(id: String) = TRAINING_ORDER_PREFIX + id

/** A missing or unreadable preference always falls back to the recorded sequence. */
internal fun decodeTrainingOrder(value: String?): List<String> =
    if (value == null) emptyList() else runCatching { Json.decodeFromString<List<String>>(value) }.getOrDefault(emptyList())

internal fun List<SettingEntity>.trainingOrders() = associate { it.key.removePrefix(TRAINING_ORDER_PREFIX) to decodeTrainingOrder(it.value) }

internal suspend fun SettingDao.saveTrainingOrder(id: String, keys: List<String>) {
    if (keys.isEmpty()) remove(trainingOrderKey(id))
    else put(SettingEntity(trainingOrderKey(id), Json.encodeToString(keys)))
}

/** A manually entered speed without an explicit distance or GPS. A machine can still supply the distance. */
data class SpeedEntry(val id: String, val machine: String?)

internal fun encodeLimits(limits: List<TrainingLimit>): String = JsonArray(limits.map { limit ->
    buildJsonObject {
        put("id", limit.id)
        put("measure", limit.measure.name)
        put("maximum", limit.maximum)
        put("start", limit.start.toString())
        put("end", limit.end.toString())
        put("source", limit.source)
    }
}).toString()

internal fun decodeLimits(value: String?): List<TrainingLimit> {
    if (value == null) return emptyList()
    return Json.parseToJsonElement(value).jsonArray.map { element ->
        val row = element.jsonObject
        fun field(key: String) = row.getValue(key).jsonPrimitive.content
        TrainingLimit(
            field("id"), RunMeasure.valueOf(field("measure")), row.getValue("maximum").jsonPrimitive.long,
            LocalDate.parse(field("start")), LocalDate.parse(field("end")), field("source"),
        )
    }.also { limits -> require(limits.distinctBy { it.id }.size == limits.size) }
}

/** Blank means absent. Entering a zero is a deliberate observation. */
internal data class TrainingExtras(val jumps: Int? = null, val descentM: Int? = null, val surface: String? = null) {
    init {
        require(jumps == null || jumps >= 0)
        require(descentM == null || descentM >= 0)
        require(surface == null || surface.isNotBlank())
    }

    fun encode(): String? {
        if (jumps == null && descentM == null && surface == null) return null
        return buildJsonObject {
            jumps?.let { put("jumps", it) }
            descentM?.let { put("descentM", it) }
            surface?.let { put("surface", it) }
        }.toString()
    }

    companion object {
        fun decode(value: String?): TrainingExtras {
            if (value == null) return TrainingExtras()
            val row = Json.parseToJsonElement(value).jsonObject
            return TrainingExtras(
                row["jumps"]?.jsonPrimitive?.int, row["descentM"]?.jsonPrimitive?.int, row["surface"]?.jsonPrimitive?.content,
            )
        }
    }
}
