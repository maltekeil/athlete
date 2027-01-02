package malteish.athlete.plan

import malteish.athlete.data.RoutineRow
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.fromTemplate
import malteish.athlete.strength.isAddedLoad
import malteish.athlete.strength.loadUnit

/*
 * Looking back on templates: their versions, what changed between them, and what was done against what they asked for.
 * A training is always held against the copy it was started with. Nothing is rated, and nothing is guessed for a
 * training that has no such copy.
 */

/** One version of a template. [number] counts from 1 for the oldest one known. */
data class TemplateVersion(val id: String, val number: Int, val routine: Routine, val fromMs: Long?, val untilMs: Long?)

/** What a training was started with. [version] is null if the version was not stored at that time. */
data class PinnedTarget(val routine: Routine, val version: TemplateVersion?, val template: String?)

class TemplateHistory(rows: List<RoutineRow>) {
    private val templates = rows.filter { it.workoutId == null }.associateBy { it.id }
    private val before = templates.values.filter { it.nextId != null }.associateBy { it.nextId }
    private val pinned = rows.filter { it.workoutId != null }.associateBy { it.workoutId }

    /** All versions of the template that [id] belongs to, oldest first. Empty if it is unknown. */
    fun versions(id: String): List<TemplateVersion> {
        val newest = generateSequence(templates[id]) { templates[it.nextId] }.take(templates.size + 1).lastOrNull() ?: return emptyList()
        return generateSequence(newest) { before[it.id] }.take(templates.size + 1).toList().asReversed()
            .mapIndexed { index, row -> TemplateVersion(row.id, index + 1, Routine.decode(row.content), row.fromMs, row.untilMs) }
    }

    /** Templates no longer in use, by their last version. */
    val ended: List<TemplateVersion> by lazy {
        templates.values.filter { it.untilMs != null && it.nextId !in templates }.mapNotNull { versions(it.id).lastOrNull() }
    }

    /** True if there is something to look back on: an earlier version or a training. */
    fun hasPast(id: String): Boolean = id in before || pinned.values.any { it.versionId == id }

    /** Null without a plan, also for a repeated training: its copy only says what was done the time before. */
    fun target(activity: Activity): PinnedTarget? {
        val row = pinned[activity.workout?.id ?: return null] ?: return null
        if (row.versionId == null && activity.workout.entries.none { it.fromTemplate }) return null
        val versions = row.versionId?.let(::versions).orEmpty()
        return PinnedTarget(Routine.decode(row.content), versions.firstOrNull { it.id == row.versionId }, versions.firstOrNull()?.id)
    }

    fun trainings(version: String, activities: List<Activity>): List<Activity> =
        activities.filter { it.performed && pinned[it.workout?.id]?.versionId == version }.sortedByDescending { it.startUtcMs }
}

/**
 * What [target] asked for in all [trainings] together against what was done in them. Several trainings add up their
 * sets and movement times; reps, load and the like stay per set.
 */
fun planComparison(target: Routine, trainings: List<Activity>, catalogue: Catalogue): SessionComparison {
    val times = trainings.size
    // Without added weight the field stays empty on both sides, which is a load of zero next to a planned one.
    val added = target.exercises.filter { it.loadMilli != null && it.exercise?.let(catalogue::get)?.profile?.let(::isAddedLoad) == true }
        .mapNotNull { it.exercise }.toSet()
    val specs = target.exercises.mapIndexedNotNull { index, item ->
        val ref = item.exercise ?: return@mapIndexedNotNull null
        val unit = catalogue[ref]?.profile?.let(::loadUnit)
        val loadMilli = item.loadMilli ?: 0L.takeIf { ref in added }
        SetSpec("$index", ref, requireNotNull(item.sets) * times, item.reps, item.durationS, item.distanceM,
            loadMilli?.let { load -> unit?.let { Load(load / 1000.0, it) } })
    }
    val done = trainings.map { training ->
        training.actualStrength(catalogue)?.sets.orEmpty().map { set ->
            if (set.load == null && set.exercise in added) set.copy(load = 0.0) else set
        }
    }
    val strength = Compare.strength(Session("", "", SessionKind.STRENGTH, localDate = "", sets = specs), ActualStrength(done.flatten()))
    val moved = trainings.map { training -> training.recordings.groupBy { it.movement } }
    val plannedMoves = target.exercises.filter { it.sport != null }.groupBy { it.sport!! }
    val moves = (plannedMoves.keys + moved.flatMap { it.keys }.filterNotNull()).distinct()
    val measured = strength.lines.map { line ->
        val attempts = line.quantity == "reps" && catalogue[line.subject]?.profile == MeasurementProfile.ATTEMPTS_TIME
        if (attempts) line.copy(quantity = "attempts") else line
    }
    val lines = measured + moves.map { key ->
        val planned = plannedMoves[key]?.map { it.plannedSeconds() }?.takeIf { null !in it }?.sumOf { it!! * times }
        ComparisonLine(key, "seconds", "s", planned?.toDouble(), moved.sumOf { day -> day[key].orEmpty().sumOf { (it.activeMs ?: 0) / 1000 } }.toDouble())
    }
    val extra = strength.extraExercises + moves.filter { it !in plannedMoves }
    if (times < 2) return SessionComparison(lines, extra)
    val days = lines.map { it.subject }.distinct().associateWith { subject ->
        ComparisonLine(subject, "trainings", "trainings", times.toDouble().takeIf { subject !in extra },
            trainings.indices.count { i -> done[i].any { it.exercise == subject } || subject in moved[i] }.toDouble())
    }
    return SessionComparison(lines.groupBy { it.subject }.flatMap { (subject, rows) -> listOf(days.getValue(subject)) + rows }, extra)
}

/** What changed for one exercise or movement; [before] is null if it is new, [after] if it was left out. */
data class PlanChange(val before: RoutineExercise?, val after: RoutineExercise?)

/** The items of [new] that differ from [old]. One that occurs several times is matched in its order. */
fun planChanges(old: Routine, new: Routine): List<PlanChange> {
    val before = old.numbered()
    val after = new.numbered()
    return (after.keys + before.keys).distinct().map { PlanChange(before[it], after[it]) }.filter { it.before != it.after }
}

/** True if the items both versions have come in another order. */
fun reordered(old: Routine, new: Routine): Boolean {
    val before = old.numbered().keys
    val after = new.numbered().keys
    return before.filter { it in after } != after.filter { it in before }
}

/** Null for an open end: no programme, or one with distances, whose time depends on the pace. */
private fun RoutineExercise.plannedSeconds(): Long? =
    program?.let(IntervalProgram::decode)?.takeIf { !it.hasDistance }?.let { it.totalMs / 1000 }

private fun Routine.numbered(): Map<Pair<String, Int>, RoutineExercise> {
    val seen = mutableMapOf<String, Int>()
    return exercises.associateBy { item ->
        val key = item.exercise ?: item.sport.orEmpty()
        key to (seen.merge(key, 1, Int::plus) ?: 1)
    }
}
