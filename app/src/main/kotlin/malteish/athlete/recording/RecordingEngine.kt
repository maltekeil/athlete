package malteish.athlete.recording

import android.content.Context
import malteish.athlete.data.ActivityType
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.TrainingPart
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.backup.RestoreSwitch
import malteish.athlete.data.HrSampleEntity
import malteish.athlete.data.LocationFixEntity
import malteish.athlete.data.RawStreamEntity
import malteish.athlete.data.SessionDao
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.sensor.FitnessMachine
import malteish.athlete.sensor.MachineReading
import malteish.athlete.sensor.HeartRateSensor
import malteish.athlete.sensor.SensorStream

const val DFA_RAMP_PROTOCOL = "dfa-v1"

/**
 * [planTarget]: the pinned target of a planned session (TargetVersion JSON) or of a weekly quota (QuotaTarget JSON); the
 * session is linked to it at the start.
 */
data class StartRequest(
    val sport: Sport, val outdoor: Boolean, val program: IntervalProgram? = null, val planTarget: String? = null,
    val unified: Boolean = false, val workoutId: String? = null, val pulse: Boolean = true,
    val pulseOnly: Boolean = false, val role: String = "main", val rowing: Boolean = false, val step: Int? = null,
    val routineId: String? = null,
    /** Reference of an activity the user named; [sport] is then OTHER. */
    val activity: String? = null,
)

enum class GpsState { NOT_USED, NO_PERMISSION, DISABLED, WAITING, OK, STALE }

/** What the live screen and the notification show. Times are on the engine's [MonotonicClock]. */
data class LiveState(
    val sessionId: String? = null,
    val part: TrainingPart? = null,
    val measuring: Boolean = true,
    val trainingPaused: Boolean = false,
    val state: SessionState? = null,
    val sport: Sport = Sport.RUNNING,
    /** The activity the user named, if it is one. */
    val activity: ActivityType? = null,
    val outdoor: Boolean = false,
    val startUtcMs: Long = 0,
    /** Active time in closed intervals; add now minus [activeSinceUtcMs] while recording. */
    val activeMsClosed: Long = 0,
    val activeSinceUtcMs: Long? = null,
    val heartRate: Int? = null,
    val averageBpm: Int? = null,
    val peakBpm: Int? = null,
    val heartRateUtcMs: Long? = null,
    val contact: Boolean? = null,
    val distanceM: Double = 0.0,
    val speedMps: Double? = null,
    val machineSample: MachineSample? = null,
    val distanceSampleUtcMs: Long? = null,
    val remainingMeters: Int? = null,
    val gps: GpsState = GpsState.NOT_USED,
    val gpsAccuracyM: Float? = null,
    val lastFixUtcMs: Long? = null,
    /** A value has waited longer than 5 s to be saved (spec 5.2: "Aufzeichnung unterbrochen"). */
    val persistLate: Boolean = false,
    /** Interval program of the session; the live screen derives step and remaining time from active time. */
    val program: IntervalProgram? = null,
    /** Index of the step last announced (equals the step count once the program is done); changes wake the notification. */
    val stepIndex: Int? = null,
    val lastPersistedUtcMs: Long? = null,
    val startError: String? = null,
    /** Set while the 60 s after a defined end of load run (recovery heart rate, spec 3.9); cleared on resume. */
    val recoveryStartUtcMs: Long? = null,
    /** The recorded local day stays the same on resume and across time-zone changes. */
    val localDate: String? = null,
    val dfaRamp: Boolean = false,
    val laps: List<LapMark> = emptyList(),
    val bridgedM: Double = 0.0,
    val pulseTrace: LiveTrace = LiveTrace(),
    val paceTrace: LiveTrace = LiveTrace(),
    val pressureState: PressureState? = null,
    val pressureTrace: LiveTrace = LiveTrace(),
) {
    fun activeMs(nowUtcMs: Long): Long = activeMsClosed + (activeSinceUtcMs?.let { (nowUtcMs - it).coerceAtLeast(0) } ?: 0)
}

/**
 * The one active recorder (spec 5.2). Lives in the app process; [RecordingService] keeps that process in the
 * foreground while a session runs. All session state is confined to one dispatcher; saving runs on IO through
 * a [JournalFlusher], so every received value is in the database or its raw file within 5 s.
 */
@Singleton
class RecordingEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dao: SessionDao,
    private val database: AppDatabase,
    private val sensor: HeartRateSensor,
    val machine: FitnessMachine,
    private val gps: GpsLocationSource,
    private val rawStore: RawStreamStore,
    private val summaries: SessionSummaries,
    private val announcer: Announcer,
    private val morning: MorningGate,
    private val weeks: malteish.athlete.plan.StoredWeekUpdater,
) {
    private val dispatcher = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher + CoroutineExceptionHandler { _, e -> Log.e(TAG, "recorder", e) })

    /** Anchored once per process; every start and continuation records the anchor as an event (spec 5.3). */
    val clock = MonotonicClock(System.currentTimeMillis(), SystemClock.elapsedRealtimeNanos()) { SystemClock.elapsedRealtimeNanos() }

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live.asStateFlow()
    internal val strengthPulse = MutableStateFlow<StrengthPulseChoice?>(null)

    private var active: Active? = null
    private var recovery: Deferred<Unit>? = null

    private sealed interface Item {
        val seq: Long

        class Event(val row: SessionEventEntity) : Item { override val seq get() = row.seq }
        class Hr(val row: HrSampleEntity) : Item { override val seq get() = row.seq }
        class Location(val row: LocationFixEntity) : Item { override val seq get() = row.seq }
        class Raw(val channel: String, val settings: Map<String, String>, val frame: RawFrame) : Item { override val seq get() = frame.seq }
    }

    private inner class Active(
        val id: String,
        val sport: Sport,
        val outdoor: Boolean,
        var state: SessionState,
        val events: MutableList<TimedEvent>,
        var seq: Long,
        val track: TrackBuilder,
        val program: IntervalProgram?,
        marks: List<DistanceMark> = emptyList(),
    ) {
        val distanceSteps = program?.takeIf { it.hasDistance }?.let { DistanceSteps(it, marks) }
        var part: TrainingPart? = null
        var activity: ActivityType? = null
        var dfaRamp = false
        var measuring = true
        var trainingPaused = false
        var stoppingAt: Long? = null
        val journal = WriteAheadJournal<Item>()
        val flusher = JournalFlusher(journal, { SystemClock.elapsedRealtimeNanos() }, ::onHealth) { persist(id, it) }
        val pulse = ActivePulse()
        var machineTracker = MachineTracker()
        var activeFromNs = clock.nowElapsedNanos()
        val jobs = mutableListOf<Job>()
        var flusherJob: Job? = null
        var sensorStreaming = false
        var gpsState = if (outdoor) GpsState.WAITING else GpsState.NOT_USED
        var laps = emptyList<LapMark>()

        fun breakSegment() {
            track.breakSegment()
            machineTracker.breakSegment()
            activeFromNs = clock.nowElapsedNanos()
            _live.update {
                it.copy(
                    pulseTrace = it.pulseTrace.breakLine(), paceTrace = it.paceTrace.breakLine(),
                    pressureTrace = it.pressureTrace.breakLine(),
                )
            }
        }

        fun nextSeq() = ++seq

        fun event(type: EventType, detail: String? = null, utcMs: Long = clock.nowUtcMs()) {
            val elapsed = clock.nowElapsedNanos()
            val seq = nextSeq()
            events += TimedEvent(type, utcMs, seq)
            journal.append(Item.Event(SessionEventEntity(id, seq, type.name, utcMs, elapsed, detail)), elapsed)
        }

        fun onHealth(health: FlushHealth) {
            scope.launch {
                if (active !== this@Active) return@launch
                when (health) {
                    is FlushHealth.Late -> {
                        event(EventType.PERSIST_LATE, health.lastError?.let { it::class.simpleName + ": " + it.message })
                        announcer.persistLate()
                    }
                    FlushHealth.Ok -> event(EventType.PERSIST_RECOVERED)
                }
                _live.update { it.copy(persistLate = health is FlushHealth.Late) }
            }
        }
    }

    /** Marks sessions left recording by a dead process as interrupted. Called once at process start. */
    fun startRecovery() {
        if (recovery == null) recovery = scope.async(Dispatchers.IO) { recoverOrphans() }
    }

    private suspend fun awaitRecovery() {
        startRecovery()
        runCatching { recovery?.await() }
    }

    private suspend fun recoverOrphans() {
        val liveStates = SessionState.entries.filter(SessionStateMachine::isLive).map { it.name }
        for (s in dao.sessionsInStates(liveStates)) {
            if (s.id == active?.id) continue
            val seq = maxOf(s.lastSeq, rawStore.maxSeq(s.id)) + 1
            val t = s.lastPersistedUtcMs ?: s.startUtcMs
            dao.insertEvents(listOf(SessionEventEntity(s.id, seq, EventType.INTERRUPTED.name, t, -1, "state=${s.state}")))
            dao.markPersisted(s.id, seq, t)
            dao.setState(s.id, SessionState.INTERRUPTED.name, null)
            database.unifiedDao().part(s.id)?.let { part ->
                // The waiting span survives, so the next set still gets its time, but pulse is never switched on again.
                database.unifiedDao().endPauses(part.workoutId, t)
                database.unifiedDao().setOpenPulse(part.workoutId, false)
                if (part.pulseOnly) finishInterrupted(s.id)
            }
        }
    }

    // Both entry points suspend while persisting. Serialize them until the session is active in memory.
    private suspend fun <T> withSessionStart(block: suspend () -> T): T = withContext(dispatcher) {
        RestoreSwitch.recordingStart.withLock { block() }
    }

    /** Starts a new session. Called by [RecordingService] after it is in the foreground. */
    suspend fun start(request: StartRequest): String? = withSessionStart {
        awaitRecovery()
        active?.let {
            if (it.part?.pulseOnly == true && !request.pulseOnly && request.workoutId == it.part?.workoutId) {
                if (stop() == null) return@withSessionStart null
            } else return@withSessionStart it.id
        }
        if (morning.running) {
            reportStartError(context.getString(R.string.morning_busy_training))
            return@withSessionStart null
        }
        if (RestoreSwitch.pending(context.filesDir)) {
            reportStartError(context.getString(R.string.restore_pending_blocks_recording))
            return@withSessionStart null
        }
        val currentWorkout = database.strengthDao().activeWorkout()
        if (currentWorkout?.id != request.workoutId) {
            reportStartError(context.getString(R.string.unified_busy))
            return@withSessionStart null
        }
        val now = clock.nowUtcMs()
        val zone = ZoneId.systemDefault()
        val id = Uuid7.generate(now)
        val device = sensor.status.value.device
        // Started from the plan: the pinned target is attached right away (spec 3.4), in the same transaction as the
        // session. A target that cannot be read never stops a recording; the session then starts without a link.
        // A training with several parts carries the target itself: it counts once, when the whole training is finished.
        val owner = request.workoutId ?: Uuid7.generate(now)
        val link = request.planTarget?.let { json ->
            try {
                if (request.unified) malteish.athlete.plan.PlanStore.linkRowFromJson(Uuid7.generate(now), owner, "strength", json, now)
                else malteish.athlete.plan.PlanStore.linkRowFromJson(Uuid7.generate(now), id, "endurance", json, now)
            } catch (e: Exception) {
                Log.e(TAG, "plan link", e)
                null
            }
        }
        val session = SessionEntity(
            id = id,
            sport = request.sport.name,
            outdoor = request.outdoor,
            state = SessionState.RECORDING.name,
            startUtcMs = now,
            endUtcMs = null,
            timeZone = zone.id,
            localDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString(),
            lastSeq = 0,
            lastPersistedUtcMs = null,
            sensorId = device?.id,
            sensorName = device?.name,
            program = request.program?.encode(),
            activity = request.activity,
        )
        // The transaction writes both rows or neither; should the link row fail, the recording still starts unlinked.
        // A dated session another workout took meanwhile is no failure: nothing is started, and the user is told.
        val part = if (request.unified) {
            val row = TrainingPart(id, owner, request.pulseOnly, request.pulse, request.role, request.rowing, request.step)
            val result = database.startPart(session, row, isNew = request.workoutId == null, link, request.routineId) {
                !request.pulseOnly || wantsStrengthPulse(owner, database.unifiedDao().open(owner), strengthPulse.value)
            }
            if (result != PartStart.STARTED) {
                val message = if (result == PartStart.SESSION_TAKEN) R.string.plan_session_taken else R.string.unified_busy
                if (!request.pulseOnly) reportStartError(context.getString(message))
                return@withSessionStart null
            }
            row
        } else null
        if (part == null && link == null) {
            dao.insertSession(session)
        } else if (part == null && link != null) {
            val written = try {
                dao.insertSessionWithLink(session, link)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "plan link", e)
                dao.insertSession(session)
                true
            }
            if (!written) {
                reportStartError(context.getString(R.string.plan_session_taken))
                return@withSessionStart null
            }
        }
        val a = Active(id, request.sport, request.outdoor, SessionState.RECORDING, mutableListOf(), 0, TrackBuilder(request.sport), request.program)
        a.part = part
        a.activity = activityType(request.activity)
        a.measuring = request.pulse || (part != null && database.unifiedDao().open(part.workoutId).any { it.pulse })
        a.dfaRamp = request.role == DFA_RAMP_PROTOCOL
        a.event(EventType.START, if (a.dfaRamp) DFA_RAMP_PROTOCOL else null, utcMs = now)
        a.event(EventType.CLOCK_ANCHOR, anchorDetail(), utcMs = now)
        begin(a, session)
        id
    }

    /** Continues an interrupted session; the time in between stays a gap (spec 5.2). */
    suspend fun continueSession(id: String): Boolean = withSessionStart {
        awaitRecovery()
        if (active != null) return@withSessionStart false
        if (morning.running) {
            reportStartError(context.getString(R.string.morning_busy_training))
            return@withSessionStart false
        }
        // Continuing writes into the database the staged restore will replace, just like a new session.
        if (RestoreSwitch.pending(context.filesDir)) {
            reportStartError(context.getString(R.string.restore_pending_blocks_recording))
            return@withSessionStart false
        }
        val s = dao.session(id) ?: return@withSessionStart false
        val state = SessionState.valueOf(s.state)
        val next = SessionStateMachine.next(state, SessionCommand.CONTINUE) ?: return@withSessionStart false
        val storedEvents = dao.events(id)
        val events = storedEvents.mapNotNull { it.toTimed() }
        val sport = Sport.valueOf(s.sport)
        val track = TrackBuilder.fromStored(sport, dao.locationFixes(id).map { it.toFix() }, activeSpans(events))
        track.breakSegment()
        val seq = maxOf(s.lastSeq, rawStore.maxSeq(id))
        val program = s.program?.let { runCatching { IntervalProgram.decode(it) }.getOrNull() }
        val a = Active(id, sport, s.outdoor, next, events.toMutableList(), seq, track, program, storedEvents.distanceMarks())
        a.dfaRamp = storedEvents.any { it.type == EventType.START.name && it.detail == DFA_RAMP_PROTOCOL }
        a.part = database.unifiedDao().part(id)
        a.activity = activityType(s.activity)
        a.measuring = a.part?.pulse ?: true
        val lastSample = if (!s.outdoor && a.part?.pulseOnly != true) storedEvents.lastMachineSample() else null
        a.machineTracker = MachineTracker(lastSample)
        val recorded = activeIntervals(events)
        a.laps = storedEvents.lapMarks(recorded, Long.MAX_VALUE)
        dao.hrSamples(id).forEach { a.pulse.add(it.toPoint(), recorded) }
        val now = clock.nowUtcMs()
        a.event(EventType.CONTINUE, utcMs = now)
        a.event(EventType.CLOCK_ANCHOR, anchorDetail(), utcMs = now)
        dao.setState(id, next.name, null)
        begin(a, s, lastSample)
        true
    }

    /** Finishes an interrupted session at its last saved time. */
    suspend fun finishInterrupted(id: String) = withContext(dispatcher) {
        val s = dao.session(id) ?: return@withContext
        if (SessionStateMachine.next(SessionState.valueOf(s.state), SessionCommand.STOP) == null || s.id == active?.id) return@withContext
        val end = s.lastPersistedUtcMs ?: s.startUtcMs
        val seq = maxOf(s.lastSeq, rawStore.maxSeq(id)) + 1
        dao.insertEvents(listOf(SessionEventEntity(id, seq, EventType.STOP.name, end, -1, "finished after interruption")))
        dao.markPersisted(id, seq, end)
        finished(id, end)
        summaries.store(id)
    }

    /**
     * Marks the session finished. A recording dated in a plan week that was stored meanwhile (it ran past midnight on
     * the week's last day) updates that week in the same transaction (spec 3.4).
     */
    private suspend fun finished(id: String, end: Long) = weeks.finishSession(id, end)

    private fun anchorDetail(): String {
        val (utc, elapsed) = clock.anchor
        return "utcMs=$utc;elapsedNs=$elapsed"
    }

    private suspend fun activityType(ref: String?): ActivityType? = ref?.let { database.activityTypeDao().get(it) }

    private fun begin(a: Active, session: SessionEntity, lastSample: MachineSample? = null) {
        active = a
        a.flusherJob = scope.launch(Dispatchers.IO) { a.flusher.run() }
        setSensor(a, a.measuring)
        val indoorMovement = !a.outdoor && a.part?.pulseOnly != true
        machine.setRecording(indoorMovement)
        if (indoorMovement) a.jobs += scope.launch {
            machine.readings.collect { onMachine(a, it) }
        }
        a.jobs += scope.launch { sensor.heartRate.collect { onHr(a, it) } }
        a.jobs += scope.launch { sensor.raw.collect { onRaw(a, it) } }
        a.jobs += scope.launch {
            sensor.status.collect { st ->
                val streaming = a.measuring && SensorStream.HR in st.streams
                if (streaming && !a.sensorStreaming) a.event(EventType.SENSOR_STREAMING, st.batteryPercent?.let { "battery=$it" })
                if (!streaming && a.sensorStreaming) {
                    a.event(EventType.SENSOR_LOST, st.lastDisconnectReason)
                    announcer.sensorLost()
                    _live.update { it.copy(heartRate = null, pulseTrace = it.pulseTrace.breakLine()) }
                }
                a.sensorStreaming = streaming
            }
        }
        // Without a strap and without GPS nothing arrives, so nothing would be saved and a dead process would
        // lose the time since the last event. The heartbeat keeps the last-saved time within 5 s of now.
        // It pauses while saving is late, so it never claims data as saved that is still waiting.
        a.jobs += scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(HEARTBEAT_MS)
                if (!_live.value.persistLate) runCatching { dao.markPersisted(a.id, 0, clock.nowUtcMs()) }
            }
        }
        if (a.outdoor) {
            // The phone's barometer is independent of permission for satellite positions.
            a.jobs += scope.launch {
                phonePressure(context)
                    .catch { emit(BarometerEvent.Status(PressureState.FAILED)) }
                    .collect { onPressure(a, it) }
            }
            if (gps.hasPermission()) {
                a.jobs += scope.launch {
                    try {
                        gps.events().collect { onGps(a, it) }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        Log.e(TAG, "GPS", e)
                        a.event(EventType.GPS_LOST, e.toString())
                        a.gpsState = GpsState.DISABLED
                        _live.update { it.copy(gps = GpsState.DISABLED) }
                    }
                }
                a.jobs += scope.launch { gpsWatchdog(a) }
            } else {
                a.gpsState = GpsState.NO_PERMISSION
            }
        }
        _live.value = LiveState(
            sessionId = a.id, part = a.part, measuring = a.measuring,
            averageBpm = a.pulse.average,
            peakBpm = a.pulse.peak,
            sport = a.sport,
            activity = a.activity,
            outdoor = a.outdoor,
            startUtcMs = session.startUtcMs,
            localDate = session.localDate,
            dfaRamp = a.dfaRamp,
            distanceM = lastSample?.distanceM ?: a.track.distanceM,
            laps = a.laps,
            bridgedM = a.track.bridgedDistanceM,
            machineSample = lastSample,
            gps = a.gpsState,
            program = a.distanceSteps?.program ?: a.program,
        )
        publishTimes(a)
        announcer.prepare()
        if (a.program != null) a.jobs += scope.launch { runProgram(a, a.program) }
    }

    /** Active time of the session now: closed intervals plus the open one while recording. */
    private fun activeMsNow(a: Active): Long =
        activeIntervals(a.events, openEndMs = if (a.state == SessionState.RECORDING) clock.nowUtcMs() else null).totalMs()

    /**
     * Drives the interval program on active time (spec 3.1). Runs in the recorder, which the foreground service
     * and its wake lock keep alive with the display off. Step changes are events in the journal, so they are
     * saved within 5 s like every other value; after a continued session the program picks up at the step where
     * active time stopped, because the time in between was not active.
     */
    private suspend fun runProgram(a: Active, program: IntervalProgram) {
        val tracker = CueTracker(a.distanceSteps?.program ?: program)
        var started = false
        while (scope.isActive && active === a) {
            if (a.state == SessionState.RECORDING || started) {
                val activeMs = activeMsNow(a)
                val progress = a.distanceSteps
                if (progress != null) {
                    if (a.state == SessionState.RECORDING && a.stoppingAt == null) updateDistance(a, progress, activeMs)
                    tracker.observed(progress.program)
                }
                val cues = if (!started) tracker.start(activeMs).also { started = true } else tracker.update(activeMs)
                for (cue in cues) {
                    when (cue) {
                        is Cue.StepStarted -> a.event(EventType.STEP, stepDetail(cue.step, "start"))
                        is Cue.Resumed -> cue.position.current?.let { a.event(EventType.STEP, stepDetail(it, "resumed")) }
                        Cue.Finished -> a.event(EventType.PROGRAM_DONE)
                        is Cue.EndingSoon -> Unit
                    }
                    announcer.onCue(cue, progress?.remainingMeters)
                }
                if (cues.isNotEmpty()) _live.update { it.copy(stepIndex = tracker.announcedIndex) }
                val next = tracker.msUntilNextCue(activeMs) ?: break
                delay(if (a.state == SessionState.RECORDING) next.coerceIn(20, PROGRAM_TICK_MS) else PROGRAM_TICK_MS)
            } else {
                // A continued session that is not recording yet; wait for it.
                delay(PROGRAM_TICK_MS)
            }
        }
    }

    private fun stepDetail(step: TimedStep, how: String) =
        "index=${step.index};movement=${step.movement.code}" +
            (step.distanceMeters?.let { ";distanceM=$it" } ?: ";durationS=${step.durationMs / 1000}") +
            (step.targetZone?.let { ";zone=$it" } ?: "") +
            (step.paceSecondsPerKm?.let { ";paceSPerKm=$it" } ?: "") +
            (if (step.rounds > 0) ";round=${step.round}/${step.rounds}" else "") + ";$how"

    private fun publishTimes(a: Active) {
        val now = clock.nowUtcMs()
        val intervals = activeIntervals(a.events)
        val openStart = if (a.state == SessionState.RECORDING) {
            a.events.lastOrNull { it.type == EventType.START || it.type == EventType.RESUME || it.type == EventType.CONTINUE }?.utcMs
        } else {
            null
        }
        _live.update {
            it.copy(
                state = a.state,
                activeMsClosed = intervals.totalMs(),
                activeSinceUtcMs = openStart?.coerceAtMost(now),
            )
        }
    }

    private fun setSensor(a: Active, enabled: Boolean) {
        val recordRaw = a.part?.let { !it.pulseOnly && it.pulse } ?: true
        sensor.setRecording(enabled && recordRaw)
        sensor.setMeasuring(enabled && !recordRaw)
    }

    /** One subscription for the union of the active requests. Never duplicate a notification per set. */
    suspend fun refreshPulse(workoutId: String, movementPulse: Boolean? = null) = withContext(dispatcher) {
        val a = active ?: return@withContext
        val part = a.part?.takeIf { it.workoutId == workoutId } ?: return@withContext
        val timeline = database.unifiedDao()
        if (!part.pulseOnly && movementPulse != null) {
            timeline.setPulse(a.id, movementPulse)
            a.part = part.copy(pulse = movementPulse)
        }
        val open = timeline.open(workoutId)
        val wanted = if (part.pulseOnly) wantsStrengthPulse(workoutId, open, strengthPulse.value)
            else open.none { it.entryId == null } && (a.part?.pulse == true || open.any { it.pulse })
        if (a !== active || a.stoppingAt != null) return@withContext
        if (!wanted && part.pulseOnly) {
            stop()
            return@withContext
        }
        a.measuring = wanted
        if (!wanted) a.sensorStreaming = false
        setSensor(a, wanted)
        _live.update { it.copy(part = a.part, measuring = wanted, heartRate = it.heartRate.takeIf { wanted }) }
    }

    private fun onHr(a: Active, r: malteish.athlete.sensor.HrReading) {
        if (!a.measuring || active !== a) return
        val utc = clock.toUtcMs(r.receivedElapsedNs)
        val sample = HrSampleEntity(a.id, a.nextSeq(), utc, r.receivedElapsedNs, r.bpm, encodeRr(r.rr1024), r.contact)
        a.journal.append(Item.Hr(sample), r.receivedElapsedNs)
        a.pulse.add(sample.toPoint(), activeIntervals(a.events, openEndMs = Long.MAX_VALUE))
        val valid = a.state == SessionState.RECORDING && r.receivedElapsedNs >= a.activeFromNs && r.contact != false && r.bpm > 0
        _live.update {
            it.copy(
                heartRate = r.bpm, heartRateUtcMs = utc, contact = r.contact,
                pulseTrace = it.pulseTrace.add(utc, if (valid) r.bpm.toDouble() else null),
                averageBpm = a.pulse.average, peakBpm = a.pulse.peak,
            )
        }
    }

    private fun onRaw(a: Active, b: malteish.athlete.sensor.RawBatch) {
        if (!a.measuring || a.part?.pulseOnly == true || a.part?.pulse == false || active !== a) return
        val frame = RawFrame(a.nextSeq(), b.receivedElapsedNs, clock.toUtcMs(b.receivedElapsedNs), b.sensorTimestampsNs, b.values)
        a.journal.append(Item.Raw(b.stream.name.lowercase(), b.settings, frame), b.receivedElapsedNs)
    }

    private fun onMachine(a: Active, reading: MachineReading) {
        if (active !== a || a.state != SessionState.RECORDING || reading.elapsedNs < a.activeFromNs) return
        val ns = reading.elapsedNs
        val sample = a.machineTracker.add(reading.sample, ns / 1_000_000L, reading.connectionId)
        // Journal these like the other measurements. Keep the active-time event list small.
        val row = SessionEventEntity(a.id, a.nextSeq(), EventType.MACHINE_SAMPLE.name, clock.toUtcMs(ns), ns, sample.encode())
        a.journal.append(Item.Event(row), ns)
        _live.update {
            it.copy(
                machineSample = sample, distanceM = sample.distanceM ?: it.distanceM,
                distanceSampleUtcMs = if (reading.sample.distanceM != null || reading.sample.speedMps != null) {
                    row.utcMs
                } else it.distanceSampleUtcMs,
                paceTrace = it.paceTrace.add(row.utcMs, paceSecondsPerKm(sample.speedMps)),
            )
        }
    }

    private fun onPressure(a: Active, event: BarometerEvent) {
        if (active !== a || a.stoppingAt != null) return
        when (event) {
            is BarometerEvent.Status -> {
                a.event(EventType.PRESSURE_STATUS, event.state.name)
                _live.update { it.copy(pressureState = event.state) }
            }
            is BarometerEvent.Reading -> {
                val ns = event.elapsedNs
                val received = clock.nowElapsedNanos()
                if (a.state != SessionState.RECORDING || ns !in a.activeFromNs..received) return
                val utc = clock.toUtcMs(ns)
                val row = SessionEventEntity(a.id, a.nextSeq(), EventType.PRESSURE_SAMPLE.name, utc, ns, event.hPa.toString())
                // As for machine samples, keep the frequent rows out of Active.events.
                a.journal.append(Item.Event(row), received)
                val value = event.hPa.toDouble()
                val state = pressureState(value)
                _live.update {
                    it.copy(
                        pressureState = state,
                        pressureTrace = it.pressureTrace.add(utc, value.takeIf { state == PressureState.OK }),
                    )
                }
            }
        }
    }

    private fun onGps(a: Active, e: GpsEvent) {
        if (a.trainingPaused) return
        when (e) {
            is GpsEvent.ProviderEnabled -> {
                if (!e.enabled) {
                    if (a.gpsState != GpsState.DISABLED) a.event(EventType.GPS_LOST, "provider disabled")
                    a.gpsState = GpsState.DISABLED
                } else if (a.gpsState == GpsState.DISABLED) {
                    a.gpsState = GpsState.WAITING
                }
                _live.update { it.copy(gps = a.gpsState) }
            }
            is GpsEvent.Fix -> {
                val l = e.location
                val received = clock.nowElapsedNanos()
                val utc = clock.toUtcMs(l.elapsedRealtimeNanos)
                val row = LocationFixEntity(
                    sessionId = a.id,
                    seq = a.nextSeq(),
                    utcMs = utc,
                    elapsedNs = l.elapsedRealtimeNanos,
                    fixTimeUtcMs = l.time,
                    latitude = l.latitude,
                    longitude = l.longitude,
                    altitudeM = if (l.hasAltitude()) l.altitude else null,
                    mslAltitudeM = if (l.hasMslAltitude()) l.mslAltitudeMeters else null,
                    horizontalAccuracyM = if (l.hasAccuracy()) l.accuracy else null,
                    verticalAccuracyM = if (l.hasVerticalAccuracy()) l.verticalAccuracyMeters else null,
                    speedMps = if (l.hasSpeed()) l.speed else null,
                    speedAccuracyMps = if (l.hasSpeedAccuracy()) l.speedAccuracyMetersPerSecond else null,
                    bearingDeg = if (l.hasBearing()) l.bearing else null,
                    provider = l.provider ?: "gps",
                )
                a.journal.append(Item.Location(row), received)
                // Activity follows the fix's own time and sequence, not the state at delivery: a fix taken during a
                // pause but delivered after the resume stays paused, exactly as when the track is rebuilt later.
                a.track.add(row.toFix(), activeSpans(a.events, openEndMs = Long.MAX_VALUE))
                if (a.gpsState != GpsState.OK) a.event(EventType.GPS_FIX, row.horizontalAccuracyM?.let { "accuracyM=$it" })
                a.gpsState = GpsState.OK
                val speed = a.track.currentSpeedMps(utc)
                _live.update {
                    it.copy(
                        gps = GpsState.OK,
                        gpsAccuracyM = row.horizontalAccuracyM,
                        lastFixUtcMs = utc,
                        distanceSampleUtcMs = a.track.lastAccepted?.utcMs,
                        distanceM = a.track.distanceM,
                        speedMps = speed,
                        bridgedM = a.track.bridgedDistanceM,
                        paceTrace = if (a.track.lastAccepted?.seq == row.seq) it.paceTrace.add(utc, paceSecondsPerKm(speed))
                            else it.paceTrace,
                    )
                }
            }
        }
    }

    private suspend fun gpsWatchdog(a: Active) {
        while (scope.isActive) {
            delay(1_000)
            val now = clock.nowUtcMs()
            val last = _live.value.lastFixUtcMs
            if (a.gpsState == GpsState.OK && last != null && now - last > GPS_STALE_MS) {
                a.gpsState = GpsState.STALE
                a.event(EventType.GPS_LOST, "no fix for ${GPS_STALE_MS / 1000} s")
                _live.update { it.copy(gps = GpsState.STALE, speedMps = null) }
            } else if (a.gpsState == GpsState.OK) {
                _live.update { it.copy(speedMps = a.track.currentSpeedMps(now)) }
            }
        }
    }

    suspend fun trainingPause(owner: String, paused: Boolean) = withContext(dispatcher) {
        val a = active ?: return@withContext
        if (a.part?.workoutId != owner || a.part?.pulseOnly == true || a.stoppingAt != null) return@withContext
        if (a.trainingPaused == paused) return@withContext
        a.trainingPaused = paused
        val target = if (paused) SessionState.PAUSED else SessionState.RECORDING
        if (a.state != target) {
            a.state = target
            a.event(if (paused) EventType.PAUSE else EventType.RESUME, "training")
            a.breakSegment()
            publishTimes(a)
            dao.setState(a.id, target.name, null)
        }
        _live.update { it.copy(trainingPaused = paused, speedMps = null, recoveryStartUtcMs = null) }
    }

    private fun updateDistance(a: Active, progress: DistanceSteps, activeMs: Long, manualIndex: Int? = null) {
        val measured = if (a.outdoor) a.track.measuredM else _live.value.distanceM
        for (mark in progress.tick(activeMs, measured, manualIndex)) {
            a.event(EventType.STEP, mark.encode())
        }
        _live.update { it.copy(program = progress.program, remainingMeters = progress.remainingMeters) }
    }

    /** The requested index prevents double taps from accidentally skipping two intervals. */
    fun nextDistanceStep(id: String, index: Int) {
        scope.launch {
            val a = active ?: return@launch
            val progress = a.distanceSteps ?: return@launch
            if (a.id != id || a.trainingPaused || a.state != SessionState.RECORDING || a.stoppingAt != null) return@launch
            val activeMs = activeMsNow(a)
            if (progress.program.positionAt(activeMs).current?.index == index) updateDistance(a, progress, activeMs, index)
        }
    }

    fun pause() = command(SessionCommand.PAUSE, EventType.PAUSE)
    fun resume() = command(SessionCommand.RESUME, EventType.RESUME)

    fun markLap(sessionId: String) {
        scope.launch {
            val a = active ?: return@launch
            if (a.id != sessionId || a.program != null || a.part?.pulseOnly == true ||
                a.trainingPaused || a.state != SessionState.RECORDING || a.stoppingAt != null
            ) return@launch
            val now = clock.nowUtcMs()
            val elapsed = activeIntervals(a.events, openEndMs = now).totalMs()
            if (elapsed - (a.laps.lastOrNull()?.activeMs ?: 0L) < 1_000L) return@launch
            val distance = if (a.outdoor) a.track.measuredM else _live.value.distanceM
            a.event(EventType.LAP, distance.toString(), now)
            a.laps = a.laps + LapMark(now, elapsed, distance)
            _live.update { it.copy(laps = a.laps) }
            Haptics.vibrate(context, longArrayOf(0, 60))
        }
    }

    private fun command(command: SessionCommand, type: EventType) {
        scope.launch {
            val a = active ?: return@launch
            if (a.trainingPaused || a.part?.pulseOnly == true) return@launch
            val next = SessionStateMachine.next(a.state, command) ?: return@launch
            a.state = next
            a.event(type)
            a.breakSegment()
            _live.update { it.copy(speedMps = null, recoveryStartUtcMs = null) }
            publishTimes(a)
            runCatching { dao.setState(a.id, next.name, null) }
        }
    }

    /**
     * Defines the end of load for the recovery heart rate (spec 3.9): stores a RECOVERY_START event with [posture] and
     * [mode] and pauses at the same moment, so the following 60 s are not active time. The strap keeps recording;
     * after 60 s the app requests one vibration with alarm usage because this is a user-started timer.
     * See docs/methods/recovery-hr.md. Only while recording.
     */
    fun markLoadEnd(posture: malteish.athlete.training.RecoveryPosture, mode: malteish.athlete.training.RecoveryMode) {
        scope.launch {
            val a = active ?: return@launch
            if (a.state != SessionState.RECORDING) return@launch
            val next = SessionStateMachine.next(a.state, SessionCommand.PAUSE) ?: return@launch
            val t = clock.nowUtcMs()
            a.event(EventType.RECOVERY_START, malteish.athlete.training.RecoveryMark(t, posture, mode).encode(), utcMs = t)
            a.state = next
            a.event(EventType.PAUSE, utcMs = t)
            a.breakSegment()
            _live.update { it.copy(speedMps = null, recoveryStartUtcMs = t) }
            publishTimes(a)
            launch {
                val deadline = t + malteish.athlete.training.RecoveryParams.AFTER_MS
                delay((deadline - clock.nowUtcMs()).coerceAtLeast(0))
                if (active === a && a.state == SessionState.PAUSED && _live.value.recoveryStartUtcMs == t) {
                    Haptics.once(context, VibrationAttributes.USAGE_ALARM)
                    withContext(Dispatchers.IO) { a.flusher.flushAll() }
                }
            }
            launch(Dispatchers.IO) { a.flusher.flushAll() }
            runCatching { dao.setState(a.id, next.name, null) }
        }
    }

    /**
     * Stops and finishes the session. Sensors and GPS are stopped first, then everything pending is saved.
     * Returns the session id, or null if nothing was running.
     */
    private val closing = kotlinx.coroutines.sync.Mutex()

    suspend fun stop(finishOwner: Boolean = false): String? = closing.withLock {
        withContext(dispatcher + kotlinx.coroutines.NonCancellable) {
            val a = active ?: return@withContext null
            val end = a.stoppingAt ?: run {
                if (SessionStateMachine.next(a.state, SessionCommand.STOP) == null) return@withContext null
                a.jobs.forEach { it.cancel() }
                setSensor(a, false)
                machine.setRecording(false)
                a.state = SessionState.FINISHED
                clock.nowUtcMs().also { a.stoppingAt = it; a.event(EventType.STOP, utcMs = it) }
            }
            try {
                var saved = false
                repeat(3) { if (!saved) saved = a.flusher.flushAll().also { if (!it) delay(500) } }
                check(saved)
                a.flusherJob?.cancelAndJoin()
                withContext(Dispatchers.IO) {
                    rawStore.close(a.id)
                    weeks.finishSession(a.id, end, finishOwner)
                    runCatching { summaries.store(a.id) }.onFailure { Log.w(TAG, "Summary can be rebuilt", it) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not finish recording", e)
                _live.update { it.copy(persistLate = true) }
                return@withContext null
            }
            active = null
            _live.value = LiveState()
            announcer.release()
            a.id
        }
    }

    /** Called by the service when it could not enter the foreground, so no session is started. */
    fun reportStartError(message: String) {
        _live.update { it.copy(startError = message) }
    }

    fun clearStartError() {
        _live.update { it.copy(startError = null) }
    }

    private suspend fun persist(sessionId: String, items: List<Item>) {
        val raws = items.filterIsInstance<Item.Raw>().groupBy { it.channel }
        val rawRows = mutableListOf<RawStreamEntity>()
        for ((channel, list) in raws) {
            rawRows += rawStore.append(sessionId, channel, list.first().settings, list.map { it.frame })
        }
        dao.persistBatch(
            sessionId = sessionId,
            events = items.filterIsInstance<Item.Event>().map { it.row },
            hr = items.filterIsInstance<Item.Hr>().map { it.row },
            fixes = items.filterIsInstance<Item.Location>().map { it.row },
            rawStreams = rawRows,
            lastSeq = items.maxOf { it.seq },
            persistedUtcMs = clock.nowUtcMs(),
        )
        _live.update { if (it.sessionId == sessionId) it.copy(lastPersistedUtcMs = clock.nowUtcMs()) else it }
    }

    private companion object {
        const val GPS_STALE_MS = 5_000L
        const val HEARTBEAT_MS = 4_000L
        const val PROGRAM_TICK_MS = 500L
        const val TAG = "RecordingEngine"
    }
}

/** Vibration for events the user must notice with the display off (spec 5.1, 5.2). */
object Haptics {
    fun once(context: Context, usage: Int = VibrationAttributes.USAGE_UNKNOWN) =
        vibrate(context, longArrayOf(0, 400), usage)

    fun alert(context: Context) = vibrate(context, longArrayOf(0, 300, 150, 300, 150, 300))

    fun vibrate(context: Context, pattern: LongArray, usage: Int = VibrationAttributes.USAGE_UNKNOWN) {
        runCatching {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                ?.vibrate(VibrationEffect.createWaveform(pattern, -1), VibrationAttributes.createForUsage(usage))
        }
    }
}

/** Session totals on the recorder dispatcher, using the same sample and time filters as hrStats. */
internal class ActivePulse {
    private var sum = 0L
    private var count = 0L
    val average: Int? get() = if (count == 0L) null else ((sum + count / 2) / count).toInt()
    var peak: Int? = null
        private set

    fun add(point: HrPoint, intervals: List<Interval>) {
        if (!point.valid || !intervals.covers(point.utcMs)) return
        sum += point.bpm
        count++
        peak = maxOf(peak ?: point.bpm, point.bpm)
    }
}
