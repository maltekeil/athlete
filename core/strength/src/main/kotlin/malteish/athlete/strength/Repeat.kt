package malteish.athlete.strength

/** The exercises done, in order and corrected. Skipped exercises cannot leave lone supersets. */
fun Workout.repeatEntries(): List<EffectiveEntry> {
    if (state != WorkoutState.FINISHED) return emptyList()
    val performed = effectiveEntries().mapNotNull { e ->
        val sets = e.sets.filter { it.counts }
        if (sets.isEmpty()) null else e.copy(sets = sets)
    }
    val groups = normaliseSupersets(performed.map { it.entry.supersetGroup })
    return performed.mapIndexed { i, e -> e.copy(entry = e.entry.copy(supersetGroup = groups[i])) }
}

/** Only an outline. No confirmations, ratings, notes or plan links are recorded for today. */
fun Workout.entriesForRepeat(newId: () -> String): List<WorkoutEntry> =
    repeatEntries().map { e ->
        WorkoutEntry(newId(), e.exerciseRef, e.entry.supersetGroup, sourceEntryId = e.entry.id)
    }

/** Match by entry, so two blocks of the same exercise stay separate even after removing a preceding block. */
fun EffectiveEntry.comparison(workouts: List<Workout>, current: Workout): LastTime? {
    val sourceId = entry.sourceEntryId
    if (sourceId != null && exerciseRef == entry.exerciseRef) {
        val source = workouts.firstOrNull { w ->
            w.id != current.id && w.state == WorkoutState.FINISHED && w.entries.any { it.id == sourceId }
        }
        val original = source?.effectiveEntries()?.firstOrNull { it.entry.id == sourceId && it.exerciseRef == exerciseRef }
        if (source != null && original != null) {
            return LastTime(source.id, source.localDate, original.sets.filter { it.counts }, original.entry.note, selected = true)
        }
    }
    return lastTime(exerciseRef, workouts, current.id, current.startUtcMs)
}

/** Exhaustion and RIR describe what happened and must be entered anew. */
fun LastTime?.suggestedFlags(index: Int): SetFlags =
    this?.takeIf { it.selected }?.sets?.getOrNull(index)?.flags?.copy(failure = false) ?: SetFlags()

/** Use the latest performed workout even when the comparison points to an older repeated workout. */
fun latestPerformed(exerciseRef: String, workouts: List<Workout>, current: Workout): LastTime? =
    lastTime(exerciseRef, workouts.filter { it.state == WorkoutState.FINISHED }, current.id, current.startUtcMs, requireSets = true)
