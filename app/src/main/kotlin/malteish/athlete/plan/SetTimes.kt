package malteish.athlete.plan

import androidx.room3.withWriteTransaction
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.PENDING_SET
import malteish.athlete.data.TrainingSpan
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.Uuid7
import malteish.athlete.strength.StrengthField

/** Rows to store and to delete so that the timeline matches a set that was confirmed or taken back. */
data class SpanEdit(val save: List<TrainingSpan> = emptyList(), val remove: List<String> = emptyList())

/**
 * Exercise times without a start or stop button: the time since the previous boundary belongs to the exercise whose
 * set is confirmed. Boundaries are the start of the training, the end of a recorded movement, the end of a pause and
 * every confirmed set. One waiting span ([PENDING_SET]) runs from the last boundary; the set gives it its exercise.
 */
object SetTimes {
    /** [boundary] is only needed when nothing is waiting, e.g. after the process ended during a movement. */
    fun confirm(spans: List<TrainingSpan>, owner: String, entry: String, boundary: Long, now: Long, id: () -> String): SpanEdit {
        val open = spans.filter { it.endMs == null }
        // Time inside a pause belongs to no exercise, also when a forgotten set is entered meanwhile.
        if (open.any { it.entryId == null }) return SpanEdit()
        val waiting = open.firstOrNull { it.entryId == PENDING_SET }
        // Trainings started by an older version name the exercise up front. Those spans keep it and simply end here.
        val named = open.filter { it.entryId != PENDING_SET }
        val pulse = open.any { it.pulse } || (open.isEmpty() && lastPulse(spans) == true)
        val done = when {
            waiting != null -> waiting.copy(entryId = entry, endMs = maxOf(waiting.startMs, now))
            named.isEmpty() -> TrainingSpan(id(), owner, entry, minOf(boundary, now), now, pulse)
            else -> null
        }
        return SpanEdit(
            named.map { it.copy(endMs = maxOf(it.startMs, now)) } + listOfNotNull(done) +
                TrainingSpan(id(), owner, PENDING_SET, now, pulse = pulse),
        )
    }

    /**
     * Taking back the latest set gives its time back to whichever exercise is confirmed next. After a pause or a
     * movement the next exercise starts anew, so the time then belongs to none.
     */
    fun withdraw(spans: List<TrainingSpan>, entry: String, confirmedMs: Long): SpanEdit {
        val last = spans.lastOrNull { it.entryId == entry && it.endMs == confirmedMs } ?: return SpanEdit()
        val waiting = spans.lastOrNull { it.endMs == null && it.entryId == PENDING_SET }
        if (waiting?.startMs == confirmedMs) {
            return SpanEdit(listOf(last.copy(entryId = PENDING_SET, endMs = null, pulse = waiting.pulse)), listOf(waiting.id))
        }
        val later = spans.any { !it.entryId.isNullOrEmpty() && (it.endMs ?: Long.MAX_VALUE) > confirmedMs }
        return if (later) SpanEdit() else SpanEdit(remove = listOf(last.id))
    }

    /** Puts the time back with a restored set, unless a later boundary has already claimed it. */
    fun restore(spans: List<TrainingSpan>, entry: String, confirmedMs: Long, id: () -> String): SpanEdit {
        val waiting = spans.lastOrNull { it.endMs == null && it.entryId == PENDING_SET } ?: return SpanEdit()
        if (waiting.startMs >= confirmedMs) return SpanEdit()
        return SpanEdit(listOf(
            waiting.copy(entryId = entry, endMs = confirmedMs),
            TrainingSpan(id(), waiting.workoutId, PENDING_SET, confirmedMs, pulse = waiting.pulse),
        ))
    }

    fun boundary(start: Long, spans: List<TrainingSpan>, movementEnds: List<Long>): Long =
        (spans.mapNotNull { it.endMs } + movementEnds + start).max()

    fun lastPulse(spans: List<TrainingSpan>): Boolean? = spans.lastOrNull { it.entryId != null }?.pulse
}

/** Opens the waiting span at [at] unless the training is paused or a movement is still being recorded. */
suspend fun AppDatabase.awaitSet(owner: String, at: Long) {
    val timeline = unifiedDao()
    if (timeline.open(owner).isNotEmpty() || movementRunning(owner)) return
    val pulse = SetTimes.lastPulse(timeline.history(owner))
        ?: timeline.snapshot(owner)?.let { row -> Routine.decode(row.content).exercises.any { it.exercise != null && it.pulse } }
        ?: false
    timeline.saveSpans(listOf(TrainingSpan(Uuid7.generate(at), owner, PENDING_SET, at, pulse = pulse)))
}

/** Called in the transaction that stores the set, so a set and its time can never disagree. */
suspend fun AppDatabase.timeSet(owner: String, entry: String, now: Long) {
    if (movementRunning(owner)) return
    val workout = strengthDao().workout(owner)?.takeIf { it.state == "active" } ?: return
    val spans = unifiedDao().history(owner)
    val ends = unifiedDao().partsOf(owner).filter { !it.pulseOnly }.mapNotNull { sessionDao().session(it.sessionId)?.endUtcMs }
    apply(SetTimes.confirm(spans, owner, entry, SetTimes.boundary(workout.startUtcMs, spans, ends), now) { Uuid7.generate(now) })
}

/** Called in the transaction that takes a set back ([withdrawn]) or puts it back. A finished training keeps its times. */
suspend fun AppDatabase.timeWithdrawal(owner: String, setId: String, withdrawn: Boolean) {
    val set = strengthDao().set(setId)?.takeIf { !it.addedLater } ?: return
    if (strengthDao().workout(owner)?.state != "active") return
    val spans = unifiedDao().history(owner)
    apply(
        if (withdrawn) SetTimes.withdraw(spans, set.entryId, set.confirmedUtcMs)
        else SetTimes.restore(spans, set.entryId, set.confirmedUtcMs) { Uuid7.generate(set.confirmedUtcMs) },
    )
}

/** Revokes a correction. If that takes a set back or puts it back, its time follows as with the direct action. */
suspend fun AppDatabase.revokeCorrection(id: String, now: Long) = withWriteTransaction {
    val row = strengthDao().correction(id) ?: return@withWriteTransaction
    suspend fun withdrawn() = strengthDao().activeCorrection(row.targetId, StrengthField.WITHDRAWN.id)?.value == "true"
    val before = withdrawn()
    strengthDao().revokeCorrection(id, now)
    val after = withdrawn()
    if (before != after) timeWithdrawal(row.workoutId, row.targetId, after)
}

suspend fun AppDatabase.apply(edit: SpanEdit) {
    edit.remove.forEach { unifiedDao().removeSpan(it) }
    if (edit.save.isNotEmpty()) unifiedDao().saveSpans(edit.save)
}

private suspend fun AppDatabase.movementRunning(owner: String): Boolean = unifiedDao().partsOf(owner).any {
    !it.pulseOnly && sessionDao().session(it.sessionId)?.state != SessionState.FINISHED.name
}
