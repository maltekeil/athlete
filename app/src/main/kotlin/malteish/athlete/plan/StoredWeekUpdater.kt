package malteish.athlete.plan

import androidx.room3.withWriteTransaction
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.PlanWeekEntity
import malteish.athlete.data.SessionCorrectionEntity
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.StrengthRows
import malteish.athlete.data.StrengthEntryEntity
import malteish.athlete.data.StrengthWorkoutEntity
import malteish.athlete.data.TrainingSpan
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.Uuid7
import malteish.athlete.strength.WorkoutState

/**
 * The one path by which a stored (finished) plan week changes after it was stored (core:plan Quotas.kt, spec 3.4): every
 * action of the user on workouts or days runs through [change], and the stored weeks are updated for exactly the
 * workouts and days the action is about ([QuotaBook.settle], [StoredWeeks.pause]) in the same database transaction.
 * Nothing else in any stored week moves.
 *
 * Writers: finishing a recording or strength workout, entering one by hand, importing workouts, deleting a workout
 * (all below), pause markers (DayRepository, only when a day's pause state changes), and in [PlanStore] assigning,
 * detaching and "do not count". A workout's date never changes once stored, so there is no re-dating.
 */
@Singleton
class StoredWeekUpdater @Inject constructor(private val database: AppDatabase) {
    /** What an action is about: the workouts it adds, changes or deletes, and the days whose pause state it changes. */
    class Touched internal constructor() {
        internal val activities = LinkedHashSet<ActivityRef>()
        internal val pauseDays = HashSet<LocalDate>()

        /** The pause state of [date] changed (set or removed). */
        fun day(date: LocalDate) {
            pauseDays += date
        }

        fun days(list: Collection<LocalDate>) {
            pauseDays += list
        }

        /** The action is about workout [kind]/[id]. */
        fun activity(kind: String, id: String) {
            activities += ActivityRef(kind, id)
        }
    }

    var now: () -> Long = System::currentTimeMillis

    // ---------------------------------------------------------------- the writers (each in one transaction)

    /** A recording is finished (also after an interruption). */
    suspend fun finishSession(id: String, endUtcMs: Long, finishOwner: Boolean = false) = change {
        val part = database.unifiedDao().part(id)
        val owner = part?.workoutId
        database.sessionDao().setState(id, SessionState.FINISHED.name, endUtcMs)
        if (owner == null) activity(ACTIVITY_ENDURANCE, id)
        else if (finishOwner) closeTraining(owner, endUtcMs)
        else if (!part.pulseOnly && database.strengthDao().activeWorkout()?.id == owner) database.awaitSet(owner, endUtcMs)
    }

    /** An endurance session entered by hand. */
    suspend fun insertManualSession(session: SessionEntity, events: List<SessionEventEntity>, corrections: List<SessionCorrectionEntity>) = change {
        database.sessionDao().insertManual(session, events, corrections)
        activity(ACTIVITY_ENDURANCE, session.id)
    }

    /** An endurance session is deleted with its plan links; its count leaves the stored week, nothing else moves. */
    suspend fun deleteSession(id: String) = change {
        check(database.unifiedDao().part(id) == null)
        database.sessionDao().deleteSession(id)
        activity(ACTIVITY_ENDURANCE, id)
    }

    /** A strength workout entered by hand. */
    suspend fun insertManualWorkout(workout: StrengthWorkoutEntity, first: StrengthEntryEntity? = null) = change {
        require(first == null || first.workoutId == workout.id)
        database.strengthDao().insertWorkout(workout)
        if (first != null) database.strengthDao().appendEntry(first)
        activity(ACTIVITY_STRENGTH, workout.id)
    }

    /** A strength workout is finished. */
    suspend fun finishWorkout(id: String, endUtcMs: Long) = change { closeTraining(id, endUtcMs) }

    private suspend fun Touched.closeTraining(id: String, endUtcMs: Long) {
        if (database.strengthDao().activeWorkout()?.id != id) return
        check(!database.unifiedDao().pending(id))
        database.unifiedDao().close(id, endUtcMs)
        database.strengthDao().setWorkoutState(id, WorkoutState.FINISHED.id, endUtcMs)
        activity(ACTIVITY_STRENGTH, id)
    }

    /**
     * Continues a finished training. The time since its end counts as a break; a stored plan week no longer counts it
     * until it is finished again. False if another training is active or this one was entered by hand.
     */
    suspend fun resumeWorkout(id: String, nowUtcMs: Long): Boolean = change {
        val workout = database.strengthDao().workout(id)
        val end = workout?.endUtcMs
        if (end == null || workout.manual || workout.state != WorkoutState.FINISHED.id || database.strengthDao().activeWorkout() != null) {
            return@change false
        }
        // A new tail must never silently reactivate the part hidden by a duration correction.
        if (database.unifiedDao().hasTimeEdit(id)) return@change false
        val now = maxOf(end, nowUtcMs)
        database.strengthDao().setWorkoutState(id, WorkoutState.ACTIVE.id, null)
        database.unifiedDao().saveSpans(listOf(TrainingSpan(Uuid7.generate(now), id, null, end, now)))
        database.awaitSet(id, now)
        activity(ACTIVITY_STRENGTH, id)
        true
    }

    /** A strength workout is deleted with its plan links; its count leaves the stored week, nothing else moves. */
    suspend fun deleteWorkout(id: String) = change {
        val timeline = database.unifiedDao()
        val parts = timeline.partsOf(id)
        check(parts.none { part -> database.sessionDao().session(part.sessionId)?.state in listOf("RECORDING", "PAUSED") })
        timeline.removeSpans(id)
        timeline.removeSnapshot(id)
        timeline.removeParts(id)
        parts.forEach { database.sessionDao().deleteSession(it.sessionId) }
        database.strengthDao().deleteWorkout(id)
        activity(ACTIVITY_STRENGTH, id)
        parts.map { it.sessionId }
    }

    /** Workouts (and templates, exercises) from a strength import, each placed like a workout recorded late. */
    suspend fun importStrength(rows: StrengthRows) = change {
        database.strengthDao().insertAll(rows)
        for (w in rows.workouts) activity(ACTIVITY_STRENGTH, w.id)
    }

    /** Runs [block] and updates the stored weeks for what it touched, all in one write transaction. */
    suspend fun <T> change(block: suspend Touched.() -> T): T = database.withWriteTransaction {
        val touched = Touched()
        val result = touched.block()
        val t = now()
        settleLocked(t, touched.activities)
        pauseLocked(touched.pauseDays)
        result
    }

    /** The stored weeks that can be read; a row that cannot be read is never written over (PlanStore.repository). */
    private suspend fun readable(): Pair<List<ClosedWeek>, Set<Pair<String, String>>> {
        val stored = database.planDao().weeks().mapNotNull { r -> runCatching { closedWeekFromJson(r.content) }.getOrNull() }
        return stored to stored.map { it.planId to it.start }.toSet()
    }

    /** Updates the stored weeks for the workouts [refs] (core:plan QuotaBook.settle); the caller is inside a write transaction. */
    internal suspend fun settleLocked(t: Long, refs: Collection<ActivityRef>) {
        if (refs.isEmpty()) return
        val (stored, keys) = readable()
        if (stored.isEmpty()) return
        val data = loadPlanData(database, t)
        val changed = withContext(Dispatchers.Default) { data.quotas.settle(refs) }.filter { (it.planId to it.start) in keys }
        if (changed.isNotEmpty()) database.planDao().upsertWeeks(changed.map { it.toRow() })
    }

    /** Takes the paused days of the stored weeks containing [dates] from the markers; the caller is inside a write transaction. */
    private suspend fun pauseLocked(dates: Set<LocalDate>) {
        if (dates.isEmpty()) return
        val (stored, _) = readable()
        val paused = database.dayDao().pausedDates().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
        val changed = StoredWeeks.pause(stored, dates, paused)
        if (changed.isNotEmpty()) database.planDao().upsertWeeks(changed.map { it.toRow() })
    }
}

fun ClosedWeek.toRow(): PlanWeekEntity = PlanWeekEntity(planId, start, end, toJson(), closedUtcMs)
