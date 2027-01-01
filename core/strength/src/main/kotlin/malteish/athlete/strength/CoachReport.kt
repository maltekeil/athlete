package malteish.athlete.strength

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import malteish.athlete.plan.MeasurementProfile

/** Calendar bounds stay on the device. Only relative offsets and whitelisted set values leave it. */
class CoachPeriod(workouts: List<Workout>, private val from: LocalDate, private val untilInclusive: LocalDate) {
    private val sessions = workouts.asSequence()
        .filter { it.state == WorkoutState.FINISHED && LocalDate.parse(it.localDate) in from..untilInclusive }
        .sortedWith(compareBy({ it.localDate }, { it.startUtcMs }, { it.id }))
        .map { w ->
            val entries = w.effectiveEntries().map { e -> e.copy(sets = e.sets.filter { it.counts }) }.filter { it.sets.isNotEmpty() }
            ChronoUnit.DAYS.between(from, LocalDate.parse(w.localDate)) to entries
        }.filter { it.second.isNotEmpty() }.toList()

    val references = sessions.flatMap { it.second }.map { it.exerciseRef }.distinct()

    fun report(catalogue: Catalogue, selected: Set<String>, daily: Boolean, language: String): CoachReport {
        val de = language == "de"
        val names = linkedMapOf<String, String>()
        var alias = 0
        var session = 0
        val rows = mutableListOf<List<String?>>()
        val length = ChronoUnit.DAYS.between(from, untilInclusive)
        for ((offset, all) in sessions) {
            val entries = all.filter { it.exerciseRef in selected }
            if (entries.isEmpty()) continue
            session++
            // Re-number only the visible subset. Never reveal skipped positions or original group IDs.
            val groups = entries.mapNotNull { it.entry.supersetGroup }.groupingBy { it }.eachCount()
                .filterValues { it > 1 }.keys.withIndex().associate { it.value to it.index + 1 }
            entries.forEachIndexed { index, entry ->
                val exercise = catalogue[entry.exerciseRef]
                val name = names.getOrPut(entry.exerciseRef) {
                    if (exercise != null && exercise.ref in BuiltinCatalogue.refs) exercise.name(language)
                    else (if (de) "Eigene Übung " else "Custom exercise ") + (++alias)
                }
                entry.sets.forEachIndexed { number, set ->
                    val v = set.values
                    val convention = when {
                        exercise == null || v.loadMilli == null -> null
                        exercise.profile == MeasurementProfile.BODYWEIGHT_REPS -> if (de) "Zusatzlast" else "added load"
                        exercise.loadConvention == LoadConvention.PER_SIDE -> if (de) "je Seite" else "per side"
                        else -> if (de) "gesamt" else "total"
                    }
                    rows += listOf(
                        (offset / 7 + 1).toString(), (length / 7 + 1).toString(),
                        *(if (daily) arrayOf((offset + 1).toString(), (length + 1).toString()) else emptyArray<String>()),
                        session.toString(), (index + 1).toString(), name,
                        exercise?.primaryMuscles?.joinToString(" ") { it.id },
                        entry.entry.supersetGroup?.let { groups[it]?.toString() }, (number + 1).toString(),
                        v.loadMilli?.let(::formatMilli), v.loadMilli?.let { exercise?.profile?.let(::loadUnit) }, convention,
                        v.reps?.toString(), v.durationS?.toString(), v.distanceM?.toString(), set.rir?.let(::formatRir),
                        if (set.flags.warmup) "1" else "0", if (set.flags.drop) "1" else "0", if (set.flags.failure) "1" else "0",
                    )
                }
            }
        }
        val header = if (de) {
            listOf("Woche", "Wochen gesamt") + (if (daily) listOf("Tag", "Tage gesamt") else emptyList()) +
                listOf("Training", "Position", "Übung", "Hauptmuskeln", "Supersatz", "Satz", "Last", "Einheit",
                    "Lastangabe", "Wdh", "Dauer (s)", "Distanz (m)", "RIR", "Aufwärmen", "Drop-Teil", "Muskelversagen")
        } else {
            listOf("Week", "Total weeks") + (if (daily) listOf("Day", "Total days") else emptyList()) +
                listOf("Session", "Position", "Exercise", "Primary muscles", "Superset", "Set", "Load", "Unit",
                    "Load convention", "Reps", "Duration (s)", "Distance (m)", "RIR", "Warm-up", "Drop part", "Failure")
        }
        return CoachReport(names, session, header, rows)
    }
}

class CoachReport internal constructor(
    /** Local preview only. Keys must never be serialized. */
    val names: Map<String, String>,
    val sessionCount: Int,
    private val header: List<String>,
    private val rows: List<List<String?>>,
) {
    val setCount get() = rows.size

    fun toCsv(): String = buildString {
        require(rows.isNotEmpty())
        append(header.joinToString(",")).append("\r\n")
        rows.forEach { row ->
            check(row.size == header.size)
            append(row.joinToString(",") { csv(it) }).append("\r\n")
        }
    }
}

fun Exercise.hasUpperBodyFocus(): Boolean = primaryMuscles.any {
    it in setOf(Muscle.CHEST, Muscle.LATS, Muscle.UPPER_BACK, Muscle.FRONT_DELTS, Muscle.SIDE_DELTS,
        Muscle.REAR_DELTS, Muscle.ROTATOR_CUFF, Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS)
}
