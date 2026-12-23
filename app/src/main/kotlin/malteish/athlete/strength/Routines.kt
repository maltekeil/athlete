package malteish.athlete.strength

import malteish.athlete.data.TrainingLog
import malteish.athlete.plan.Activity
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.plan.TrainingRow
import malteish.athlete.plan.movement
import malteish.athlete.plan.rows
import malteish.athlete.recording.IntervalProgram

fun RoutineExercise.values() = SetValues(loadMilli, reps, durationS, distanceM)

fun Routine.asTemplate() = Template(
    id = "routine", name = name, createdUtcMs = 0,
    items = exercises.mapNotNull { item ->
        item.exercise?.let { TemplateItem(it, item.group, item.sets!!, item.values(), item.note) }
    },
)

fun Routine.checkCatalogue(catalogue: Catalogue) {
    validate()
    for (item in exercises) {
        val ref = item.exercise
        if (ref != null) {
            val profile = requireNotNull(catalogue[ref]) { ref }.profile
            require(allowedFields(profile).containsAll(item.values().presentFields()))
            require((item.loadMilli ?: 0) >= 0 || allowsNegativeLoad(profile))
        } else item.program?.let { IntervalProgram.decode(it) }
    }
}

fun TemplateItem.prescription(pulse: Boolean = false) = RoutineExercise(
    exercise = exerciseRef, sets = sets, pulse = pulse, group = supersetGroup, note = note,
    loadMilli = values.loadMilli, reps = values.reps, durationS = values.durationS, distanceM = values.distanceM,
)

/**
 * Use corrected values and the order of the training list, without exercises that were not done. Never turn
 * confirmations, measurements or identifiers into targets.
 */
fun Activity.asRoutine(name: String, log: TrainingLog): Routine {
    val source = requireNotNull(workout)
    val done = source.effectiveEntries().filter { e -> e.sets.any { it.counts } }.map { it.entry.id }.toSet()
    val items = source.entries.zip(templateFrom(source, "", "", 0).items).filter { it.first.id in done }.associate { (entry, item) ->
        val pulse = log.spans.lastOrNull { it.workoutId == id && it.entryId == entry.id }?.pulse == true
        entry.id to item.prescription(pulse)
    }
    val moves = movements.associate { it.id to it.asStep() }
    return Routine(name, rows().mapNotNull { row ->
        when (row) {
            is TrainingRow.Sets -> items[row.entry]
            is TrainingRow.Moved -> moves[row.session]
            is TrainingRow.Planned -> null
        }
    })
}

fun Activity.asStep() = RoutineExercise(
    sport = requireNotNull(movement), pulse = part?.pulse ?: true, outdoor = outdoor == true, role = part?.role ?: "main",
    program = program?.encode(),
)
