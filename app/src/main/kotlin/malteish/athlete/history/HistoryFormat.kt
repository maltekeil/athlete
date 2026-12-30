package malteish.athlete.history

import java.math.BigDecimal
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.json.*
import malteish.athlete.data.ActivityType
import malteish.athlete.data.HistoryRow
import malteish.athlete.data.ManualRows
import malteish.athlete.data.ManualSession
import malteish.athlete.data.activityNames
import malteish.athlete.data.manualRows
import malteish.athlete.data.newActivityType
import malteish.athlete.recording.Sport
import malteish.athlete.recording.Uuid7
import malteish.athlete.strength.*

internal data class HistoryItem(val row: HistoryRow, val endurance: ManualRows? = null, val strength: Workout? = null, val journal: Boolean = false)

internal class HistoryError(val location: String, val conflict: Boolean = false) : IllegalArgumentException(location)

private val key = Regex("[a-z0-9][a-z0-9._-]{0,63}")
private val number = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
private val zones = ZoneId.getAvailableZoneIds()

/** JsonObject normally keeps only the last occurrence of a key. Count members before decoding to reject that loss. */
private fun parseDocument(text: String): JsonObject {
    var quoted = false
    var escaped = false
    var members = 0
    var depth = 0
    for (char in text) {
        when {
            escaped -> escaped = false
            quoted && char == '\\' -> escaped = true
            char == '"' -> quoted = !quoted
            quoted && char < ' ' -> throw HistoryError("$")
            quoted -> continue
            char == ':' -> members++
            char == '[' || char == '{' -> if (++depth > 12) throw HistoryError("$")
            char == ']' || char == '}' -> depth--
        }
    }
    fun count(value: JsonElement): Int = when (value) {
        is JsonObject -> value.size + value.values.sumOf(::count)
        is JsonArray -> value.sumOf(::count)
        else -> 0
    }
    val root = try {
        Json.parseToJsonElement(text) as? JsonObject ?: throw HistoryError("$")
    } catch (_: IllegalArgumentException) {
        throw HistoryError("$")
    }
    if (count(root) != members) throw HistoryError("$")
    return root
}

private class Fields(element: JsonElement, val path: String, vararg allowed: String) {
    val obj = element as? JsonObject ?: throw HistoryError(path)

    init {
        obj.keys.firstOrNull { it !in allowed }?.let { fail(it.take(64)) }
    }

    fun fail(field: String): Nothing = throw HistoryError("$path.$field")
    fun string(field: String, max: Int = 10000): String {
        val value = obj[field] as? JsonPrimitive ?: fail(field)
        if (!value.isString || value.content.isBlank() || value.content.codePointCount(0, value.content.length) > max) fail(field)
        return value.content
    }

    fun optional(field: String, max: Int = 10000) = obj[field]?.let { string(field, max) }
    fun array(field: String): JsonArray = obj[field] as? JsonArray ?: fail(field)
    fun flag(field: String): Boolean = when (obj[field]) {
        null, JsonPrimitive(false) -> false
        JsonPrimitive(true) -> true
        else -> fail(field)
    }

    fun decimal(field: String): BigDecimal {
        val value = obj[field] as? JsonPrimitive ?: fail(field)
        if (value.isString || value.content.length > 64 || !number.matches(value.content)) fail(field)
        return value.content.toBigDecimalOrNull()?.takeIf { it.scale() in -100..100 } ?: fail(field)
    }

    fun integer(field: String, range: IntRange): Int? = obj[field]?.let {
        val value = decimal(field).stripTrailingZeros()
        if (value.scale() > 0 || value < range.first.toBigDecimal() || value > range.last.toBigDecimal()) fail(field)
        value.toInt()
    }

    fun date(field: String): LocalDate {
        val value = string(field, 10)
        val day = runCatching { LocalDate.parse(value) }.getOrNull() ?: fail(field)
        if (day.year < 1 || day.toString() != value) fail(field)
        return day
    }

    fun zone(): ZoneId = ZoneId.of(string("timeZone").takeIf { it in zones } ?: fail("timeZone"))
}

private fun canonical(value: JsonElement): JsonElement = when (value) {
    is JsonObject -> JsonObject(value.toSortedMap().mapValues { canonical(it.value) })
    is JsonArray -> JsonArray(value.map(::canonical))
    is JsonPrimitive -> if (value.isString || value.booleanOrNull != null) value else {
        val decimal = value.content.toBigDecimal().stripTrailingZeros()
        JsonPrimitive(if (decimal.scale() < 0) decimal.setScale(0) else decimal)
    }
}

private fun Fields.entry(catalogue: Catalogue, now: Long): WorkoutEntry {
    val ref = string("exercise")
    val profile = catalogue[ref]?.profile ?: fail("exercise")
    val sets = array("sets").ifEmpty { fail("sets") }.mapIndexed { index, element ->
        val set = Fields(element, "$path.sets[$index]", "load", "reps", "durationSeconds", "distanceMeters", "rir", "warmup", "drop", "failure")
        val load = set.obj["load"]?.let {
            val fields = Fields(it, "${set.path}.load", "value", "unit")
            val unit = fields.string("unit")
            if ((if (unit == "lb") "kg" else unit) != loadUnit(profile)) fields.fail("unit")
            val amount = fields.decimal("value")
            if (amount.stripTrailingZeros().scale() > 3 || amount.abs() > 5000000.toBigDecimal() ||
                amount.signum() < 0 && !allowsNegativeLoad(profile)) fields.fail("value")
            if (unit == "lb") poundsToGrams(amount) else amount.movePointRight(3).longValueExact()
        }
        val values = SetValues(load, set.integer("reps", 0..1000), set.integer("durationSeconds", 0..86400), set.integer("distanceMeters", 0..1000000))
        problem(values, profile)?.let { set.fail(it.substringAfter(':')) }
        val rir = set.obj["rir"]?.let {
            val value = set.decimal("rir")
            if ((value * 2.toBigDecimal()).stripTrailingZeros().scale() > 0) set.fail("rir")
            normaliseRir(value.toDouble()) ?: set.fail("rir")
        }
        val flags = SetFlags(set.flag("warmup"), set.flag("drop"), set.flag("failure"))
        LoggedSet(Uuid7.generate(now), values, rir, flags, now, addedLater = true)
    }
    return WorkoutEntry(Uuid7.generate(now), ref, integer("superset", 1..Int.MAX_VALUE), optional("note"), sets)
}

internal data class HistoryDocument(val items: List<HistoryItem>, val definitions: List<Exercise>, val activities: List<ActivityType>)

/** [types] are the activities already stored; one of the same name is used as it is, whatever the file says about it. */
internal fun readHistory(text: String, existing: Catalogue, now: Long, types: List<ActivityType> = emptyList()): HistoryDocument {
    val root = Fields(parseDocument(text), "$", "format", "schemaVersion", "timeZone", "sessions", "journal", "exercises", "activities")
    if (root.string("format") != "athlete-history") root.fail("format")
    if (root.integer("schemaVersion", 1..1) == null) root.fail("schemaVersion")
    val defaultZone = root.zone()
    val references = mutableSetOf<String>()
    val definitions = root.obj["exercises"]?.let { root.array("exercises") }.orEmpty().mapIndexed { index, value ->
        with(Fields(value, "$.exercises[$index]", "ref", "name", "profile", "loadConvention", "category", "primaryMuscles", "secondaryMuscles", "variantOf")) {
            fun muscles(field: String): List<Muscle> = if (field !in obj) emptyList() else array(field).flatMap { value ->
                val id = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: fail(field)
                Muscle.read(id).ifEmpty { fail(field) }
            }.distinct()
            val ref = string("ref")
            if (!ref.startsWith("local:") || !key.matches(ref.removePrefix("local:")) || !references.add(ref)) fail("ref")
            Exercise(
                ref, mapOf(Exercise.ANY_LANGUAGE to string("name", 200)),
                profileById(string("profile")) ?: fail("profile"),
                LoadConvention.byId(optional("loadConvention") ?: "total") ?: fail("loadConvention"),
                primaryMuscles = muscles("primaryMuscles"), secondaryMuscles = muscles("secondaryMuscles"),
                variantOf = optional("variantOf")?.also { if (it == ref) fail("variantOf") },
                category = ExerciseCategory.byId(optional("category") ?: "strength") ?: fail("category"),
                custom = true, createdUtcMs = now,
            )
        }
    }
    val catalogue = Catalogue(existing.all + definitions)
    definitions.forEachIndexed { index, exercise ->
        exercise.variantOf?.let { if (catalogue[it] == null) throw HistoryError("$.exercises[$index].variantOf") }
    }
    val byName = types.associateByTo(linkedMapOf()) { it.name.lowercase() }
    fun activity(name: String, training: Boolean = true) = byName.getOrPut(name.trim().lowercase()) {
        newActivityType(name, training, catalogue.all.activityNames(), byName.values.map { it.ref }.toSet(), now)
    }
    val listed = mutableSetOf<String>()
    root.obj["activities"]?.let { root.array("activities") }.orEmpty().forEachIndexed { index, value ->
        with(Fields(value, "$.activities[$index]", "name", "countsAsTraining")) {
            val name = string("name", 200)
            if (!listed.add(name.trim().lowercase())) fail("name")
            activity(name, "countsAsTraining" !in obj || flag("countsAsTraining"))
        }
    }
    val seen = mutableSetOf<String>()
    val digest = MessageDigest.getInstance("SHA-256")
    fun Fields.row(zone: ZoneId?, end: LocalDate = date("date")): HistoryRow {
        val id = string("id", 64)
        if (!key.matches(id) || !seen.add(id)) fail("id")
        val start = date("date")
        if (end < start) fail("endDate")
        val content = canonical(if (zone == null) obj else JsonObject(obj + ("timeZone" to JsonPrimitive(zone.id)))).toString()
        return HistoryRow(id, digest.digest(content.toByteArray()).toHexString(), start.toString(), end.toString(), content)
    }
    val sessions = root.array("sessions").mapIndexed { index, element ->
        val fields = Fields(element, "$.sessions[$index]", "id", "date", "sport", "sportName", "timeZone", "startTime",
            "durationSeconds", "distanceMeters", "outdoor", "rpe", "note", "exercises")
        with(fields) {
            val sport = string("sport")
            if (sport !in listOf("strength", "walking", "cycling", "running", "inline_skating", "other")) fail("sport")
            val name = optional("sportName", 200)
            if (sport == "other" && name == null) fail("sportName")
            val zone = if ("timeZone" in obj) zone() else defaultZone
            val date = date("date")
            val start = optional("startTime")?.let {
                if (!Regex("[0-9]{2}:[0-9]{2}:[0-9]{2}").matches(it)) fail("startTime")
                val time = runCatching { LocalTime.parse(it) }.getOrNull() ?: fail("startTime")
                if (zone.rules.getValidOffsets(date.atTime(time)).size != 1) fail("startTime")
                time
            }
            val duration = integer("durationSeconds", 1..86400)
            val distance = obj["distanceMeters"]?.let {
                val metres = decimal("distanceMeters")
                if (sport == "strength" || metres.signum() < 0 || metres > 1000000.toBigDecimal()) fail("distanceMeters")
                metres.stripTrailingZeros().toPlainString()
            }
            val outdoor = flag("outdoor")
            val rpe = integer("rpe", 0..10)?.toString()
            val note = optional("note")
            val entries = obj["exercises"]?.let {
                if (sport != "strength") fail("exercises")
                array("exercises").ifEmpty { fail("exercises") }.mapIndexed { position, exercise ->
                    Fields(exercise, "$path.exercises[$position]", "exercise", "sets", "note", "superset").entry(catalogue, now)
                }
            }.orEmpty()
            val row = row(zone)
            // A start without an end is no measured time and would be lost, so such an entry stays as written.
            if (sport != "strength" && duration == null && start != null) return@mapIndexed HistoryItem(row)
            val kind = when (sport) {
                "walking" -> Sport.WALKING
                "cycling" -> Sport.CYCLING
                "running" -> Sport.RUNNING
                "inline_skating" -> Sport.INLINE_SKATING
                else -> Sport.OTHER
            }
            // Strength has no indoor/outdoor field.
            val label = listOfNotNull(
                name.takeIf { sport != "other" },
                "outdoor=$outdoor".takeIf { sport == "strength" && "outdoor" in obj },
                note,
            ).joinToString("\n").ifEmpty { null }
            if (sport == "strength") {
                // Keep the day as the sort key. No clock time or zero-minute duration is reported for missing data.
                val anchor = (start?.let { date.atTime(it).atZone(zone) } ?: date.atStartOfDay(zone)).toInstant().toEpochMilli()
                val end = duration?.let { anchor + it * 1000L }
                if ((end ?: anchor) > now + ManualSession.FUTURE_TOLERANCE_MS) fail("date")
                val id = Uuid7.generate(now)
                val rating = rpe?.let { StrengthCorrection(Uuid7.generate(now), id, StrengthField.RPE, it, now) }
                val workout = Workout(id, WorkoutState.FINISHED, anchor, end, zone.id, date.toString(),
                    note = label, manual = true, startKnown = start != null, entries = entries, corrections = listOfNotNull(rating))
                HistoryItem(row.copy(content = null, workoutId = id), strength = workout)
            } else {
                val manual = ManualSession(kind, outdoor, date, start, duration?.let { it * 1000L }, zone, distance, rpe, label,
                    activity = if (sport == "other") activity(requireNotNull(name)).ref else null)
                if (manual.problem(now) != null) fail(if (start == null) "date" else "startTime")
                val rows = manualRows(manual, now)
                HistoryItem(row.copy(content = null, sessionId = rows.session.id), endurance = rows)
            }
        }
    }
    val journal = root.obj["journal"]?.let { root.array("journal") }.orEmpty().mapIndexed { index, element ->
        with(Fields(element, "$.journal[$index]", "id", "date", "endDate", "note")) {
            string("note")
            HistoryItem(row(null, date(if ("endDate" in obj) "endDate" else "date")), journal = true)
        }
    }
    if (seen.isEmpty()) root.fail("sessions")
    return HistoryDocument(sessions + journal, definitions, byName.values - types.toSet())
}
