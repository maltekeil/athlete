package malteish.athlete.ui

import java.time.LocalDate
import malteish.athlete.data.MorningListRow
import malteish.athlete.plan.Activity
import malteish.athlete.plan.KIND_ENDURANCE
import malteish.athlete.plan.movement
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Template
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.training.DayEntry
import malteish.athlete.ui.strength.SavedRoutine

internal enum class HistorySource { TRAINING, MOVEMENT, EXERCISE, DAY, MORNING }

internal data class HistoryHit(
    val key: String,
    val source: HistorySource,
    val date: LocalDate,
    val startMs: Long?,
    val zone: String?,
    val name: String?,
    val snippet: String?,
    val route: Route?,
)

private val spaces = Regex("\\s+")

internal fun searchTerms(query: String): List<String> = query.trim().split(spaces).filter(String::isNotBlank).distinct()

/** Search only current entries. Never index correction logs, sample values, template instructions or previous notes. */
internal fun searchHistory(
    terms: List<String>,
    activities: List<Activity>,
    catalogue: Catalogue,
    language: String,
    movementNames: Map<String, String>,
    days: List<DayEntry>,
    mornings: List<MorningListRow>,
    includeMorning: Boolean,
    templates: List<Template> = emptyList(),
    routines: List<SavedRoutine> = emptyList(),
): List<HistoryHit> {
    if (terms.isEmpty()) return emptyList()
    val hits = mutableListOf<HistoryHit>()
    fun match(
        key: String, source: HistorySource, date: LocalDate, start: Long?, zone: String?,
        name: String?, note: String?, route: Route?,
    ) {
        // Match all words in the same entry. A name match alone never discloses an unrelated note.
        if (!terms.all { name.orEmpty().contains(it, ignoreCase = true) || note.orEmpty().contains(it, ignoreCase = true) }) return
        val snippet = note?.let { text ->
            val first = terms.map { text.indexOf(it, ignoreCase = true) }.filter { it >= 0 }.minOrNull() ?: return@let null
            val left = (first - 40).coerceAtLeast(0)
            val right = (first + maxOf(90, terms.maxOf { it.length })).coerceAtMost(text.length)
            val from = if (text[left].isLowSurrogate() && left > 0) left - 1 else left
            val to = if (right < text.length && text[right].isLowSurrogate()) right + 1 else right
            (if (from > 0) "…" else "") + text.substring(from, to).trim().replace(spaces, " ") + if (to < text.length) "…" else ""
        }
        hits += HistoryHit(key, source, date, start, zone, name, snippet, route)
    }
    // The title shown in FinishedTraining (sourceName), indexed once for the history.
    val templateNames = templates.associate { it.id to it.name }
    val saved = routines.filter { it.owner == null }.mapTo(hashSetOf()) { it.routine.name }
    val routineNames = routines.filter { it.owner != null && it.routine.name in saved }.associate { it.owner to it.routine.name }
    for (a in activities) {
        // A standalone session is its own recording. Its note must appear only once.
        if (a.kind != KIND_ENDURANCE) {
            val route = Route.Workout(a.id)
            val title = routineNames[a.id] ?: a.workout?.templateId?.let(templateNames::get)
            match("training:${a.id}", HistorySource.TRAINING, a.localDate, a.startUtcMs.takeIf { a.workout?.startKnown != false }, a.timeZone, title, a.note, route)
            for (entry in a.workout?.effectiveEntries().orEmpty()) {
                // A note can stand on its own. Withdrawn sets alone are not evidence of an exercise.
                if (entry.entry.note.isNullOrBlank() && entry.sets.none { it.counts }) continue
                val name = catalogue[entry.exerciseRef]?.name(language) ?: entry.exerciseRef
                match("exercise:${a.id}:${entry.entry.id}", HistorySource.EXERCISE, a.localDate, a.startUtcMs.takeIf { a.workout?.startKnown != false }, a.timeZone, name, entry.entry.note, route)
            }
        }
        for (m in a.recordings) {
            match(
                "movement:${m.id}", HistorySource.MOVEMENT, a.localDate, m.startUtcMs, m.timeZone,
                m.movement?.let(movementNames::get), m.note, Route.Detail(m.id),
            )
        }
    }
    for (day in days) match("day:${day.date}", HistorySource.DAY, day.date, null, null, null, day.note, null)
    // The validity of an HRV reading has no bearing on the user's own note about that morning.
    if (includeMorning) for (m in mornings) {
        val date = runCatching { LocalDate.parse(m.localDate) }.getOrNull() ?: continue
        match("morning:${m.id}", HistorySource.MORNING, date, m.startUtcMs, m.timeZone, null, m.note, Route.MorningResult(m.id))
    }
    return hits.sortedWith(compareByDescending<HistoryHit> { it.date }.thenByDescending { it.startMs })
}
