package malteish.athlete.history

import java.security.MessageDigest
import java.time.ZoneId
import java.time.LocalDateTime
import kotlinx.serialization.json.*
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.strength.*

internal val sports = mapOf("Radfahren" to "cycling", "Laufen" to "running", "Gehen" to "walking", "Inlinern" to "inline_skating")
internal data class CsvTarget(val name: String, val ref: String, val profile: MeasurementProfile? = null, val side: Boolean = false)
internal data class CsvChanges(val names: Set<String>, val notes: Map<String, String>, val previous: Map<String, String?>)

private fun identity(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHexString().take(40)

internal fun Exercise.target() = CsvTarget(name("de"), ref, profile, loadConvention == LoadConvention.PER_SIDE)
internal fun CsvKey.create(profile: MeasurementProfile? = null, side: Boolean = false) =
    CsvTarget(name, if (strength) "local:csv-${identity(name)}" else "other", profile, side)

internal data class CsvDraft(
    val records: List<CsvRecord>, val catalogue: Catalogue, val names: Set<String>, val previous: Map<String, String?>,
    val zone: String = ZoneId.systemDefault().id,
    val choices: Map<CsvKey, CsvTarget> = emptyMap(),
    val exceptions: Map<Int, CsvTarget> = emptyMap(),
    val groups: Map<Int, String> = emptyMap(),
    val notes: Map<String, String> = emptyMap(),
    val outdoor: Set<Int> = emptySet(),
) {
    val rows = records.filterIsInstance<CsvRow>()

    fun target(row: CsvRow) = exceptions[row.line] ?: choices[row.key]
    fun group(row: CsvRow) = groups[row.line] ?: row.time.orEmpty()
    fun changes() = CsvChanges(rows.mapNotNull { target(it)?.takeIf { t -> t.ref == "other" }?.name }.toSet() - names,
        notes.filter { (day, note) -> note != previous[day] }, previous)

    fun document(locations: MutableMap<String, String> = mutableMapOf()): String? {
        for (day in previous.keys) {
            val note = notes[day]
            if (note.isNullOrBlank() || note.codePointCount(0, note.length) > 10000) throw HistoryError("$day · Tageskommentar")
        }
        // Day notes are stored directly. JSON v1 requires at least one entry.
        if (rows.isEmpty()) return null
        if (zone !in ZoneId.getAvailableZoneIds()) throw HistoryError(zone)
        val rules = ZoneId.of(zone).rules
        for (row in rows) {
            if (row.time != null && rules.getValidOffsets(LocalDateTime.parse("${row.day}T${row.time}")).size != 1) {
                throw HistoryError("CSV ${row.line} · Uhrzeit [${row.time}] · $zone")
            }
        }
        val definitions = mutableMapOf<String, CsvTarget>()
        fun entry(row: CsvRow) = buildJsonObject {
            val target = target(row) ?: throw HistoryError("CSV ${row.line} · ${row.key.name}")
            val profile = requireNotNull(target.profile)
            if (catalogue[target.ref] == null) {
                if (definitions.getOrPut(target.ref) { target } != target) throw HistoryError(target.name)
            }
            put("exercise", target.ref)
            row.note?.let { put("note", it) }
            putJsonArray("sets") {
                row.sets.forEachIndexed { index, set ->
                    problem(set, profile)?.let { throw HistoryError("CSV ${row.line} · ${target.name} #${index + 1} · $it") }
                    addJsonObject {
                        set.loadMilli?.let {
                            if (loadUnit(profile) != "kg") throw HistoryError("CSV ${row.line} · Gewicht_kg_${index + 1}")
                            putJsonObject("load") {
                                put("value", java.math.BigDecimal.valueOf(it, 3))
                                put("unit", "kg")
                            }
                        }
                        set.reps?.let { put("reps", it) }
                        set.durationS?.let { put("durationSeconds", it) }
                        set.distanceM?.let { put("distanceMeters", it) }
                    }
                }
            }
        }
        val sessions = buildJsonArray {
            val occurrences = mutableMapOf<String, Int>()
            for ((day, daily) in rows.groupBy { it.day }) {
                val strength = daily.filter { it.key.strength }.groupBy(::group)
                if (strength.size > 1 && "" in strength) throw HistoryError("$day · Kraft / Uhrzeit")
                for ((label, exercises) in strength) addJsonObject {
                    val times = exercises.mapNotNull { it.time }.distinct()
                    if (times.size > 1) throw HistoryError("$day · Uhrzeit $times")
                    val id = "csv-s-${identity("$day/$label")}"
                    locations[id] = "$day · Kraft · CSV ${exercises.first().line}"
                    put("id", id)
                    put("sport", "strength")
                    put("date", day)
                    times.singleOrNull()?.let { put("startTime", it) }
                    put("exercises", JsonArray(exercises.map(::entry)))
                }
                for (row in daily.filterNot { it.key.strength }) addJsonObject {
                    val target = target(row) ?: throw HistoryError("CSV ${row.line} · ${row.key.name}")
                    val key = identity("$day/${row.time}/${row.key.name}")
                    val n = occurrences.getOrDefault(key, 0) + 1
                    occurrences[key] = n
                    val id = "csv-e-$key-$n"
                    locations[id] = "$day · ${row.key.name} · CSV ${row.line}"
                    put("id", id)
                    put("sport", target.ref)
                    if (row.line in outdoor) put("outdoor", true)
                    if (target.ref == "other") put("sportName", target.name)
                    put("date", day)
                    row.time?.let { put("startTime", it) }
                    row.seconds?.let { put("durationSeconds", it) }
                    row.metres?.let { put("distanceMeters", it) }
                    row.note?.let { put("note", it) }
                }
            }
        }
        return buildJsonObject {
            put("format", "athlete-history")
            put("schemaVersion", 1)
            put("timeZone", zone)
            put("sessions", sessions)
            putJsonArray("exercises") {
                for (target in definitions.values) addJsonObject {
                    put("ref", target.ref)
                    put("name", target.name)
                    put("profile", profileId(requireNotNull(target.profile)))
                    put("loadConvention", if (target.side) "per_side" else "total")
                }
            }
        }.toString()
    }
}

internal fun CsvDraft.suggest(): CsvDraft {
    val matches = mutableMapOf<CsvKey, CsvTarget>()
    for (key in rows.map { it.key }.distinct()) {
        val target = if (key.strength) catalogue.active("de").singleOrNull { exercise ->
            exercise.names.values.any { it.equals(key.name, true) }
        }?.target() else {
            val sport = sports.entries.singleOrNull { it.key.equals(key.name, true) || it.value.equals(key.name, true) }
            when {
                sport != null -> CsvTarget(sport.key, sport.value)
                key.name.equals("Inliner", true) -> CsvTarget("Inlinern", "inline_skating")
                else -> names.singleOrNull { it.equals(key.name, true) }?.let { CsvTarget(it, "other") }
            }
        }
        if (target != null) matches[key] = target
    }
    val comments = records.groupBy { it.day }.mapNotNull { (day, daily) ->
        (daily.mapNotNull { it.journal } + listOfNotNull(previous[day])).distinct().singleOrNull()?.let { day to it }
    }.toMap()
    val labels = rows.filter { it.key.strength }.groupBy { it.day }.values.flatMap { daily ->
        val time = daily.mapNotNull { it.time }.distinct().singleOrNull() ?: return@flatMap emptyList()
        daily.map { it.line to time }
    }.toMap()
    return copy(choices = matches, notes = comments, groups = labels)
}
