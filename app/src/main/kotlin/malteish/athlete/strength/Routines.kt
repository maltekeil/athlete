package malteish.athlete.strength

import malteish.athlete.data.TrainingLog
import malteish.athlete.plan.Activity
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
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

/** Use corrected values and the actual order. Never turn confirmations, measurements or identifiers into targets. */
fun Activity.asRoutine(name: String, log: TrainingLog): Routine {
    val source = requireNotNull(workout)
    val entries = templateFrom(source, "", "", 0).items.mapIndexed { index, item ->
        val entry = source.entries[index]
        val spans = log.spans.filter { it.workoutId == id && it.entryId == entry.id }
        (spans.firstOrNull()?.startMs ?: Long.MAX_VALUE) to item.prescription(spans.lastOrNull()?.pulse == true)
    }
    val sections = movements.map {
        it.startUtcMs to RoutineExercise(
            sport = if (it.part?.rowing == true) "ROWING" else it.sport!!.name,
            pulse = it.part?.pulse ?: true, outdoor = it.outdoor == true, role = it.part?.role ?: "main",
            program = it.program?.encode(),
        )
    }
    return Routine(name, (entries + sections).sortedBy { it.first }.map { it.second })
}
