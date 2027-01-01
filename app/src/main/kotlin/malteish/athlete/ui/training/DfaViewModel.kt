package malteish.athlete.ui.training

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import malteish.athlete.data.HrSampleEntity
import malteish.athlete.data.SessionDao
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.SettingDao
import malteish.athlete.data.SettingEntity
import malteish.athlete.hrv.Dfa
import malteish.athlete.hrv.DfaResult
import malteish.athlete.hrv.DfaWindow
import malteish.athlete.hrv.LiveDfa
import malteish.athlete.hrv.RrInput
import malteish.athlete.hrv.RrNotification
import malteish.athlete.hrv.Span
import malteish.athlete.recording.DFA_RAMP_PROTOCOL
import malteish.athlete.recording.EventType
import malteish.athlete.recording.Interval
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Movement
import malteish.athlete.recording.ProgramNode
import malteish.athlete.recording.SessionSummaries
import malteish.athlete.recording.Sport
import malteish.athlete.recording.StartRequest
import malteish.athlete.recording.activeIntervals
import malteish.athlete.recording.decodeRr
import malteish.athlete.recording.toTimed
import malteish.athlete.sensor.HeartRateSensor

internal object DfaRamp {
    const val WARMUP = 600
    const val STAGES = 8
    const val SECONDS = 120
    const val END = WARMUP + STAGES * SECONDS

    fun start(sport: Sport, outdoor: Boolean): StartRequest {
        val movement = when (sport) {
            Sport.RUNNING -> Movement.RUN
            Sport.CYCLING -> Movement.BIKE
            else -> error("Unsupported ramp")
        }
        val program = IntervalProgram(
            listOf(
                ProgramNode.Step(movement, WARMUP),
                ProgramNode.Repeat(STAGES, listOf(ProgramNode.Step(movement, SECONDS))),
            ),
        )
        return StartRequest(sport, outdoor, program, pulse = true, role = DFA_RAMP_PROTOCOL)
    }

    fun guided(events: List<SessionEventEntity>): Boolean =
        events.any { it.type == EventType.START.name && it.detail == DFA_RAMP_PROTOCOL }

    // Recorded time includes pauses, the interval clock does not.
    fun elapsedAt(active: List<Interval>, start: Long, targetSeconds: Int): Long? {
        var left = targetSeconds * 1000L
        for (span in active) {
            val duration = span.endMs - span.startMs
            if (left <= duration) return span.startMs - start + left
            left -= duration
        }
        return null
    }
}

internal data class DfaRecording(val session: SessionEntity, val active: List<Interval>, val guided: Boolean) {
    val start = session.startUtcMs
    val elapsed = (session.endUtcMs ?: start) - start
    /** Scheduled boundaries on the chart clock. Manual ramps have no known stage times. */
    fun stageMarkers(from: Long, to: Long): List<Long> {
        if (!guided) return emptyList()
        return (0..DfaRamp.STAGES).mapNotNull { stage ->
            val seconds = DfaRamp.WARMUP + stage * DfaRamp.SECONDS
            val offset = DfaRamp.elapsedAt(active, start, seconds) ?: return@mapNotNull null
            if (offset > from && offset < minOf(to, elapsed)) start + offset else null
        }
    }

    val defaultFrom = if (guided) DfaRamp.elapsedAt(active, start, DfaRamp.WARMUP) ?: elapsed else 0L
    val defaultTo = minOf(
        elapsed,
        defaultFrom + Dfa.MAX_RANGE_MS,
        if (guided) DfaRamp.elapsedAt(active, start, DfaRamp.END) ?: elapsed else elapsed,
    )
}

@HiltViewModel
class DfaViewModel @Inject constructor(
    private val dao: SessionDao,
    sensor: HeartRateSensor,
    private val settings: SettingDao,
) : ViewModel() {
    private val key = "test.dfa.hidden"
    val hidden = settings.observe(key).map { it == "true" }
    val sessions = dao.observeRrSessions()
    val readings = sensor.heartRate

    fun hide(value: Boolean) = viewModelScope.launch { settings.put(SettingEntity(key, value.toString())) }

    private val liveLock = Mutex()
    private var liveCurve: Pair<String, LiveDfa>? = null

    /**
     * The curve of the running recording, read from what is already stored. So it is complete when the page is opened
     * late or the recording was continued, and costs nothing while nobody looks.
     */
    internal fun live(id: String, startMs: Long): Flow<List<DfaWindow>> = flow {
        while (true) {
            emit(liveLock.withLock {
                val curve = liveCurve?.takeIf { it.first == id }?.second ?: LiveDfa(startMs).also { liveCurve = id to it }
                try {
                    extend(id, curve)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A failed read must not end a recording. The next round tries again.
                    Log.e("DfaViewModel", "live", e)
                }
                curve.windows
            })
            delay(Dfa.STEP_MS)
        }
    }.flowOn(Dispatchers.Default)

    private suspend fun extend(id: String, curve: LiveDfa) {
        val rows = dao.dfaSamples(id, curve.neededFromMs, Long.MAX_VALUE)
        val received = rows.lastOrNull()?.utcMs ?: return
        val active = activeIntervals(dao.stateEvents(id).mapNotNull { it.toTimed() }, openEndMs = Long.MAX_VALUE)
        val job = currentCoroutineContext()
        curve.update(rrInput(rows, active), received) { job.ensureActive() }
    }

    internal suspend fun recording(s: SessionEntity): DfaRecording {
        val events = dao.events(s.id)
        val active = SessionSummaries.timeline(s, events, s.startUtcMs).active
        return DfaRecording(s, active, DfaRamp.guided(events))
    }

    internal suspend fun analyse(recording: DfaRecording, from: Long, to: Long): DfaResult =
        analyseRamp(dao, recording, from, to)
}

private fun rrInput(rows: List<HrSampleEntity>, active: List<Interval>) = RrInput(
    rows.map { RrNotification(it.utcMs, decodeRr(it.rr1024), it.contact) },
    active.map { Span(it.startMs, it.endMs) },
)

internal suspend fun analyseRamp(dao: SessionDao, recording: DfaRecording, from: Long, to: Long): DfaResult = withContext(Dispatchers.Default) {
    require(from >= 0L && to <= recording.elapsed && to - from in Dfa.WINDOW_MS..Dfa.MAX_RANGE_MS)
    val id = recording.session.id
    val start = recording.start + from
    val end = recording.start + to
    val rows = dao.dfaSamples(id, start, end)
    Dfa.analyse(rrInput(rows, recording.active), start, end)
}
