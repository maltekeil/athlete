package malteish.athlete.strength

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import malteish.athlete.plan.MeasurementProfile

/** One counted set of one exercise with the workout it belongs to. */
data class DatedSet(val workoutId: String, val localDate: String, val startUtcMs: Long, val entryNote: String?, val set: EffectiveSet, val startKnown: Boolean = true)

/** All sets of [exerciseRef] (after corrections) over [workouts], oldest workout first. Withdrawn sets are left out. */
fun setsOf(exerciseRef: String, workouts: List<Workout>): List<DatedSet> =
    workouts.sortedWith(compareBy({ it.startUtcMs }, { it.id })).flatMap { w ->
        w.effectiveEntries().filter { it.exerciseRef == exerciseRef }.flatMap { e ->
            e.sets.filter { it.counts }.map { DatedSet(w.id, w.localDate, w.startUtcMs, e.entry.note, it, w.startKnown) }
        }
    }

/** Counted sets of each of [refs] that has any, oldest first. Reads [workouts] once, however many exercises are asked for. */
fun setsByExercise(workouts: List<Workout>, refs: Set<String>): Map<String, List<DatedSet>> =
    workouts.sortedWith(compareBy({ it.startUtcMs }, { it.id })).flatMap { w ->
        w.effectiveEntries().filter { it.exerciseRef in refs }.flatMap { e ->
            e.sets.filter { it.counts }.map { e.exerciseRef to DatedSet(w.id, w.localDate, w.startUtcMs, e.entry.note, it, w.startKnown) }
        }
    }.groupBy({ it.first }, { it.second })

/**
 * Whether any set (withdrawn ones included) is stored for [exerciseRef]. Include the original exercise and any
 * unrevoked exercise correction, since undoing a newer correction can bring those sets back under that exercise.
 */
fun hasStoredSets(exerciseRef: String, workouts: List<Workout>): Boolean =
    workouts.any { workout ->
        val corrections = StrengthCorrections(workout.corrections)
        workout.entries.any { entry ->
            entry.sets.isNotEmpty() && (entry.exerciseRef == exerciseRef || corrections.forTarget(entry.id).any {
                it.field == StrengthField.EXERCISE && it.revokedUtcMs == null && it.value == exerciseRef
            })
        }
    }

/** The values of the last comparable training of one exercise (spec 3.2, 6: shown next to each set row). */
data class LastTime(
    val workoutId: String,
    val localDate: String,
    val sets: List<EffectiveSet>,
    val note: String?,
    val selected: Boolean = false,
)

/**
 * The most recent workout other than [currentWorkoutId] that has counted sets of [exerciseRef] ("letztes
 * vergleichbares Training": same exercise reference, so the same variant and equipment). Its note is returned even
 * when it is the only thing left there. With [beforeUtcMs] only workouts that started earlier count, so a past workout
 * entered later is not pre-filled from one that came after it. Use [requireSets] to skip note-only entries.
 */
fun lastTime(exerciseRef: String, workouts: List<Workout>, currentWorkoutId: String?, beforeUtcMs: Long? = null, requireSets: Boolean = false): LastTime? =
    workouts.filter { it.id != currentWorkoutId && (beforeUtcMs == null || it.startUtcMs < beforeUtcMs) }.sortedWith(compareByDescending<Workout> { it.startUtcMs }.thenByDescending { it.id })
        .firstNotNullOfOrNull { w ->
            val entries = w.effectiveEntries().filter { it.exerciseRef == exerciseRef }
            val sets = entries.flatMap { e -> e.sets.filter { it.counts } }
            val note = entries.mapNotNull { it.entry.note?.takeIf(String::isNotBlank) }.joinToString("\n").ifEmpty { null }
            if (sets.isEmpty() && (requireSets || note == null)) null else LastTime(w.id, w.localDate, sets, note)
        }

/**
 * The first set can use history or a template. Subsequent sets keep today's load and reps for
 * this exercise, including an intentionally empty added load. Timed and distance goals may vary, but a time
 * held with another load the last time says nothing about today's.
 * [plan] is the exercise's profile if the template is a plan: then its values come before those of the last time.
 */
fun prefill(index: Int, last: LastTime?, template: TemplateItem?, thisWorkout: List<EffectiveSet>, plan: MeasurementProfile? = null): SetValues? {
    val previous = thisWorkout.lastOrNull { it.counts }?.values
    val earlier = last?.sets?.let { it.getOrNull(index) ?: it.lastOrNull() }?.values
    val planned = if (plan != null) template?.values?.completedBy(earlier, plan) else null
    val suggested = (planned ?: earlier ?: template?.values)?.takeIf { it.presentFields().isNotEmpty() } ?: return previous
    if (previous == null) return suggested
    val otherLoad = planned == null && earlier != null && (earlier.loadMilli ?: 0) != (previous.loadMilli ?: 0)
    return suggested.copy(
        loadMilli = previous.loadMilli, reps = previous.reps, durationS = if (otherLoad) previous.durationS else suggested.durationS,
    )
}

/** What a plan leaves open is taken from [earlier], except added weight: a plan without it means none. */
private fun SetValues.completedBy(earlier: SetValues?, profile: MeasurementProfile) = SetValues(
    loadMilli = loadMilli ?: earlier?.loadMilli.takeIf { !isAddedLoad(profile) },
    reps = reps ?: earlier?.reps, durationS = durationS ?: earlier?.durationS, distanceM = distanceM ?: earlier?.distanceM,
)

/** A weight that was moved: no warm-up and no failed attempt. Sets measured by time or distance have no reps. */
private val EffectiveSet.lifted: Boolean get() = counts && !flags.warmup && values.reps != 0

/** A personal best with the set that set it. */
data class Best(val value: Long, val set: DatedSet)

/**
 * Personal bests of one exercise (spec 3.2, Kennzahlen), measured values only, nothing extrapolated. Warm-up sets
 * do not count.
 */
data class PersonalBests(
    /** Highest load per repetition count (1, 2, 3 …). Only reps ≥ 1 with a load. */
    val loadByReps: Map<Int, Best>,
    /** Most repetitions per load (in thousandths). */
    val repsByLoad: Map<Long, Best>,
    val maxLoad: Best?,
    val maxReps: Best?,
    val maxDuration: Best?,
    val maxDistance: Best?,
    /** Longest time per load (in thousandths); 0 is the body weight alone. */
    val durationByLoad: Map<Long, Best> = emptyMap(),
)

fun personalBests(sets: List<DatedSet>): PersonalBests {
    val counted = sets.filter { it.set.counts && !it.set.flags.warmup }
    fun better(a: Best?, value: Long?, set: DatedSet): Best? = when {
        value == null -> a
        a == null || value > a.value -> Best(value, set)
        else -> a
    }
    val loadByReps = sortedMapOf<Int, Best>()
    val repsByLoad = sortedMapOf<Long, Best>()
    val durationByLoad = sortedMapOf<Long, Best>()
    var maxLoad: Best? = null
    var maxReps: Best? = null
    var maxDuration: Best? = null
    var maxDistance: Best? = null
    for (s in counted) {
        val v = s.set.values
        if (s.set.lifted) maxLoad = better(maxLoad, v.loadMilli, s)
        maxReps = better(maxReps, v.reps?.toLong(), s)
        maxDuration = better(maxDuration, v.durationS?.toLong(), s)
        maxDistance = better(maxDistance, v.distanceM?.toLong(), s)
        val load = v.loadMilli ?: 0
        better(durationByLoad[load], v.durationS?.toLong(), s)?.let { durationByLoad[load] = it }
        if (v.loadMilli != null && v.reps != null && v.reps >= 1) {
            better(loadByReps[v.reps], v.loadMilli, s)?.let { loadByReps[v.reps] = it }
            better(repsByLoad[v.loadMilli], v.reps.toLong(), s)?.let { repsByLoad[v.loadMilli] = it }
        }
    }
    return PersonalBests(loadByReps, repsByLoad, maxLoad, maxReps, maxDuration, maxDistance, durationByLoad)
}

/** Per workout of one exercise: the figures the progress chart shows (spec 3.8, Kraftverlauf je Übung). */
data class ExerciseDay(
    val workoutId: String,
    val localDate: String,
    val startUtcMs: Long,
    val workingSets: Int,
    val topLoadMilli: Long?,
    val totalReps: Int?,
    val maxDurationS: Int?,
    val maxDistanceM: Int?,
    val startKnown: Boolean = true,
    /** Longest time without added weight or assistance. */
    val maxUnloadedDurationS: Int? = null,
)

fun progress(sets: List<DatedSet>): List<ExerciseDay> = sets.groupBy { it.workoutId }.values.map { day ->
    val counted = day.filter { !it.set.flags.warmup }
    val first = day.first()
    ExerciseDay(
        workoutId = first.workoutId,
        localDate = first.localDate,
        startUtcMs = first.startUtcMs,
        startKnown = first.startKnown,
        workingSets = day.count { it.set.isWorkingSet },
        topLoadMilli = counted.filter { it.set.lifted }.mapNotNull { it.set.values.loadMilli }.maxOrNull(),
        totalReps = counted.mapNotNull { it.set.values.reps }.takeIf { it.isNotEmpty() }?.sum(),
        maxDurationS = counted.mapNotNull { it.set.values.durationS }.maxOrNull(),
        maxDistanceM = counted.mapNotNull { it.set.values.distanceM }.maxOrNull(),
        maxUnloadedDurationS = counted.filter { (it.set.values.loadMilli ?: 0) == 0L }.mapNotNull { it.set.values.durationS }.maxOrNull(),
    )
}.sortedBy { it.startUtcMs }

/** Working sets of one muscle group in one week: direct (primary) and indirect (secondary) side by side. */
data class MuscleWeek(val muscle: Muscle, val direct: Int, val indirect: Int)

/**
 * Working sets per muscle group and week (spec 3.2): every counted set except warm-ups; a set with drop parts counts
 * once. Weeks start on Monday of the workout's local date. A plain count without target band; it says nothing about
 * how hard the sets were.
 */
fun weeklyWorkingSets(workouts: List<Workout>, catalogue: Catalogue): Map<LocalDate, List<MuscleWeek>> {
    val counts = sortedMapOf<LocalDate, MutableMap<Muscle, IntArray>>(compareByDescending { it })
    for (w in workouts) {
        val week = runCatching { LocalDate.parse(w.localDate) }.getOrNull()?.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) ?: continue
        for (e in w.effectiveEntries()) {
            val exercise = catalogue[e.exerciseRef] ?: continue
            val n = e.sets.count { it.isWorkingSet }
            if (n == 0) continue
            val m = counts.getOrPut(week) { mutableMapOf() }
            exercise.primaryMuscles.forEach { m.getOrPut(it) { IntArray(2) }[0] += n }
            exercise.secondaryMuscles.forEach { m.getOrPut(it) { IntArray(2) }[1] += n }
        }
    }
    return counts.mapValues { (_, m) -> Muscle.entries.mapNotNull { mu -> m[mu]?.let { MuscleWeek(mu, it[0], it[1]) } } }
}

/**
 * The rest timer (spec 3.2): time since the last counted set of the workout was confirmed, across exercises, so
 * switching within a superset keeps it (spec 6). It is not called a rest between sets, because the start of a set
 * is not recorded. Null before the first set.
 */
fun sinceLastSetMs(workout: Workout, nowUtcMs: Long): Long? =
    workout.effectiveEntries().flatMap { it.sets }.filter { it.counts && !it.set.addedLater }.maxOfOrNull { it.set.confirmedUtcMs }
        ?.let { (nowUtcMs - it).coerceAtLeast(0) }

sealed interface LiftRecord {
    val loadMilli: Long
    data class MaxWeight(override val loadMilli: Long) : LiftRecord
    data class SetCount(override val loadMilli: Long, val reps: Int, val count: Int) : LiftRecord
}

/**
 * [history] contains this exercise immediately before the live confirmation, including the current workout.
 * A higher load wins outright. Otherwise compare the number of working sets meeting BOTH thresholds with
 * the best single earlier workout. A heavier set or one with more reps also meets a lower threshold.
 */
fun liveRecord(history: List<DatedSet>, workoutId: String, values: SetValues, flags: SetFlags): LiftRecord? {
    val load = values.loadMilli ?: return null
    if (load <= 0 || flags.warmup || flags.drop || values.reps == 0) return null
    val previous = history.asSequence()
        .filter { it.set.lifted && !it.set.flags.drop }
        .mapNotNull { it.set.values.loadMilli }
        .maxOrNull() ?: return null // First valid lift establishes the baseline.
    if (load > previous) return LiftRecord.MaxWeight(load)
    val reps = values.reps ?: return null
    val counts = history.asSequence()
        .filter { it.set.isWorkingSet && (it.set.values.loadMilli ?: 0) >= load && (it.set.values.reps ?: 0) >= reps }
        .groupingBy { it.workoutId }.eachCount()
    val current = (counts[workoutId] ?: 0) + 1
    val best = counts.filterKeys { it != workoutId }.values.maxOrNull() ?: 0
    return if (current > best) LiftRecord.SetCount(load, reps, current) else null
}

/** A card's rest timer and undo refer to the same live set, even after switching cards or reopening. */
val EffectiveEntry.lastLiveSet: EffectiveSet?
    get() = sets.asReversed().asSequence().filter { it.counts && !it.set.addedLater }.maxByOrNull { it.set.confirmedUtcMs }

fun EffectiveEntry.restMs(nowUtcMs: Long): Long? =
    lastLiveSet?.let { (nowUtcMs - it.set.confirmedUtcMs).coerceAtLeast(0) }
