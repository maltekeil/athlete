package malteish.athlete.plan

import java.time.LocalDate
import malteish.athlete.data.OWN_PREFIX
import malteish.athlete.recording.Sport
import malteish.athlete.recording.Volumes
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.effectiveEntries

const val ROWING = "ROWING"

/** The recording sport of a movement key; own activities and rowing are recorded as another sport. */
fun movementSport(key: String): Sport = if (key == ROWING || key.startsWith(OWN_PREFIX)) Sport.OTHER else Sport.valueOf(key)

/** The activity the user named behind a movement key, or null for a built-in one. */
fun ownActivity(key: String): String? = key.takeIf { it.startsWith(OWN_PREFIX) }

/** Movements that can be chosen next to the exercises of the catalogue; [ROWING] is recorded as another sport. */
val MOVEMENTS: List<String> = listOf(Sport.RUNNING.name, Sport.WALKING.name, Sport.CYCLING.name, Sport.INLINE_SKATING.name, ROWING, Sport.OTHER.name)

fun movementKey(sport: Sport, rowing: Boolean, activity: String? = null): String = activity ?: if (rowing) ROWING else sport.name

val Activity.movement: String? get() = sport?.let { movementKey(it, part?.rowing == true, activity) }

/** One line of the training list. */
sealed interface TrainingRow {
    data class Sets(val entry: String) : TrainingRow
    data class Moved(val session: String) : TrainingRow

    /** A movement the routine asks for that has not been recorded yet. */
    data class Planned(val step: Int) : TrainingRow

    /** One stable identity for dragging and storage, even if an entry and a recording share an ID. */
    val key: String get() = when (this) {
        is Sets -> "entry:$entry"
        is Moved -> "move:$session"
        is Planned -> "step:$step"
    }
}

/** A recorded movement, or the one running now. */
data class Move(val session: String, val startMs: Long, val step: Int? = null)

internal fun Activity.toMove() = Move(id, startUtcMs, part?.step)

/**
 * Until the first manual move, a recording follows the exercises that already had a set when it began,
 * a planned movement the exercises the routine puts before it. Reordering never changes those times.
 */
fun trainingRows(
    entries: List<WorkoutEntry>, moves: List<Move>,
    plan: List<RoutineExercise> = emptyList(), prescriptions: Map<String, Int> = emptyMap(),
    order: List<String> = emptyList(),
): List<TrainingRow> {
    val after = HashMap<Int, MutableList<TrainingRow>>()
    fun place(row: TrainingRow, precedes: (WorkoutEntry) -> Boolean) {
        after.getOrPut(entries.indexOfLast(precedes)) { mutableListOf() } += row
    }
    for (move in moves.sortedBy { it.startMs }) place(TrainingRow.Moved(move.session)) { entry ->
        entry.sets.any { !it.addedLater && it.confirmedUtcMs <= move.startMs }
    }
    var sets = 0
    plan.forEachIndexed { step, item ->
        val before = sets
        if (item.exercise != null) sets++
        else if (moves.none { it.step == step }) place(TrainingRow.Planned(step)) { (prescriptions[it.id] ?: Int.MAX_VALUE) < before }
    }
    val rows = after[-1].orEmpty() + entries.flatMapIndexed { i, entry -> listOf(TrainingRow.Sets(entry.id)) + after[i].orEmpty() }
    if (order.isEmpty()) return rows

    val byKey = rows.associateByTo(mutableMapOf()) { it.key }
    // Starting a planned movement replaces its placeholder in the same position.
    for (move in moves) move.step?.let { byKey.putIfAbsent(TrainingRow.Planned(it).key, TrainingRow.Moved(move.session)) }
    val result = order.mapNotNull(byKey::get).distinct().toMutableList()
    // Removed cards fall away. Insert each new card after its automatic predecessors, preserving all manual choices.
    val known = result.toSet()
    val preceding = mutableSetOf<TrainingRow>()
    for (row in rows) {
        if (row !in known) result.add(result.indexOfLast { it in preceding } + 1, row)
        preceding += row
    }
    return result
}

fun Activity.rows(): List<TrainingRow> =
    trainingRows(workout?.entries.orEmpty(), recordings.map { it.toMove() }, order = rowOrder)

/** True for a training that recorded something, not one that was opened and closed again. */
val Activity.performed: Boolean
    get() = finished && (recordings.isNotEmpty() ||
        workout?.let { it.manual && (!it.startKnown || it.endUtcMs == null) } == true ||
        workout?.effectiveEntries().orEmpty().any { e -> e.sets.any { it.counts } })

/** [performed] and a training: an ice bath stays in the lists but in no count. */
val Activity.counted: Boolean get() = performed && training

/** The training offered for another round on Start, movements included. */
fun lastTraining(activities: List<Activity>): Activity? = activities.filter { it.counted }.maxByOrNull { it.startUtcMs }

/** An exercise (catalogue reference) or movement ([MOVEMENTS]) with what was done the last time. */
data class RecentUse(val key: String, val date: LocalDate, val values: SetValues? = null, val movement: Activity? = null)

/** Newest first, each once. Within a training the exercise done last comes first. */
fun recentExercises(activities: List<Activity>, limit: Int = 8): List<RecentUse> =
    activities.filter { it.finished }.sortedByDescending { it.startUtcMs }.flatMap { a ->
        val sets = a.workout?.effectiveEntries().orEmpty().mapNotNull { e ->
            e.sets.lastOrNull { it.counts }?.let { it.set.confirmedUtcMs to RecentUse(e.exerciseRef, a.localDate, values = it.values) }
        }
        val moves = a.recordings.mapNotNull { m -> m.movement?.let { m.startUtcMs to RecentUse(it, a.localDate, movement = m) } }
        (sets + moves).sortedByDescending { it.first }.map { it.second }
    }.distinctBy { it.key }.take(limit)

/** The previous recording of the same movement. */
fun previousMovement(activities: List<Activity>, movement: Activity): Activity? =
    activities.flatMap { it.recordings }.filter { it.finished && it.movement == movement.movement && it.startUtcMs < movement.startUtcMs }
        .maxByOrNull { it.startUtcMs }

/** Exercise time as every list counts it; from start to end for a training without single times. */
val Activity.exerciseMs: Long get() = loadDurationMs ?: elapsedMs ?: 0L

data class TrainingWeek(val days: List<LocalDate>, val trainings: List<Activity>) {
    val trained: Set<LocalDate> get() = trainings.map { it.localDate }.toSet()
    val count: Int get() = trainings.size
    val totalMs: Long get() = trainings.sumOf { it.exerciseMs }
    fun on(day: LocalDate): List<Activity> = trainings.filter { it.localDate == day }
}

/** Monday to Sunday around [today], with nothing to reach or to lose. */
fun trainingWeek(activities: List<Activity>, today: LocalDate): TrainingWeek {
    val monday = Volumes.weekStart(today)
    val days = List(7) { monday.plusDays(it.toLong()) }
    return TrainingWeek(days, activities.filter { it.localDate in days && it.counted })
}
