package malteish.athlete.ui

import java.time.LocalDate
import malteish.athlete.plan.Activity
import malteish.athlete.plan.MOVEMENTS
import malteish.athlete.plan.ROWING
import malteish.athlete.plan.counted
import malteish.athlete.plan.movement
import malteish.athlete.plan.performed
import malteish.athlete.plan.recentExercises
import malteish.athlete.recording.Movement
import malteish.athlete.recording.Sport
import malteish.athlete.recording.Volumes
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.ExerciseDay
import malteish.athlete.strength.progress
import malteish.athlete.strength.setsOf
import malteish.athlete.ui.strength.ProgressMetric
import malteish.athlete.ui.strength.metricsFor
import malteish.athlete.ui.strength.value

/** Weeks behind the small charts on Insights, the current one included. */
internal const val INSIGHT_WEEKS = 8

private fun firstWeek(today: LocalDate): LocalDate = Volumes.weekStart(today).minusWeeks(INSIGHT_WEEKS - 1L)

/** One exercise over the last weeks, one value per training. [days] is never empty and always has the [metric]. */
internal data class StrengthTrend(val exercise: Exercise, val metric: ProgressMetric, val days: List<ExerciseDay>)

/** The exercises done most recently. Load comes first; reps, time or distance stand in where trainings have no load. Holds with the body weight start with the time without added weight. */
internal fun strengthTrends(activities: List<Activity>, catalogue: Catalogue, today: LocalDate, limit: Int = 3): List<StrengthTrend> {
    val recent = activities.filter { it.localDate >= firstWeek(today) && it.performed }
    val types = activities.firstOrNull()?.types.orEmpty()
    val workouts = recent.mapNotNull { it.workout }
    return recentExercises(recent, Int.MAX_VALUE).asSequence().filter { it.movement == null && it.key !in types }.mapNotNull { use ->
        val exercise = catalogue[use.key] ?: return@mapNotNull null
        val metrics = metricsFor(exercise.profile) - ProgressMetric.WORKING_SETS
        // A training with nothing but warm-ups or failed attempts has no value to show.
        val days = progress(setsOf(use.key, workouts)).filter { day -> metrics.any { (day.value(it) ?: 0.0) != 0.0 } }
        val last = days.lastOrNull() ?: return@mapNotNull null
        val metric = metrics.firstOrNull { m -> days.all { it.value(m) != null } } ?: metrics.first { last.value(it) != null }
        StrengthTrend(exercise, metric, days.filter { it.value(metric) != null })
    }.take(limit).toList()
}

internal data class MovementWeek(val start: LocalDate, val ms: Long)

/** Active time of one movement ([MOVEMENTS]) per week, oldest first. */
internal data class MovementTrend(val key: String, val weeks: List<MovementWeek>)

/** Running, or the movement with the most time if there was no running. Null if nothing moved. */
internal fun movementTrend(activities: List<Activity>, today: LocalDate): MovementTrend? {
    val first = firstWeek(today)
    val recent = activities.filter { it.localDate >= first && it.counted }
    val key = Sport.RUNNING.name.takeIf { k -> recent.any { it.movementMs(k) > 0 } }
        ?: (MOVEMENTS + recent.firstOrNull()?.types?.keys.orEmpty()).maxBy { k -> recent.sumOf { it.movementMs(k) } }
    val byWeek = recent.groupBy { Volumes.weekStart(it.localDate) }
    val weeks = List(INSIGHT_WEEKS) { first.plusWeeks(it.toLong()) }.map { start ->
        MovementWeek(start, byWeek[start].orEmpty().sumOf { it.movementMs(key) })
    }
    return if (weeks.all { it.ms == 0L }) null else MovementTrend(key, weeks)
}

/** Interval steps decide what was moved, as in the weekly volumes (spec 3.7). Time after the last step is the recorded movement. */
private fun Activity.movementMs(key: String): Long = recordings.sumOf { r ->
    val active = r.activeMs ?: 0
    val program = r.program ?: return@sumOf if (r.movement == key) active else 0
    val steps = program.movementTotals(active).entries.sumOf { (movement, ms) -> if (r.keyOf(movement) == key) ms else 0 }
    steps + if (r.movement == key) program.elapsedAfter(active) else 0
}

/** Null for rest. Unnamed steps of rowing, skating or a named activity are that movement itself. */
private fun Activity.keyOf(step: Movement): String? = when (step) {
    Movement.RUN -> Sport.RUNNING.name
    Movement.WALK, Movement.HIKE -> Sport.WALKING.name
    Movement.BIKE -> Sport.CYCLING.name
    Movement.ROW -> ROWING
    Movement.OTHER -> if (sport == Sport.OTHER || sport == Sport.INLINE_SKATING) movement else Sport.OTHER.name
    Movement.REST -> null
}

/** Everything the overview shows, worked out in one go away from the main thread. */
internal class Overview(activities: List<Activity>, catalogue: Catalogue, today: LocalDate) {
    /** Newest first. */
    val done = activities.filter { it.performed }.sortedByDescending { it.startUtcMs }
    val exercises = strengthTrends(done, catalogue, today)
    val movement = movementTrend(done, today)
}
