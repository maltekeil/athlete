package malteish.athlete.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import malteish.athlete.data.SessionDao
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.SettingDao
import malteish.athlete.data.SettingEntity
import malteish.athlete.hrv.Dfa
import malteish.athlete.hrv.DfaResult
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
import malteish.athlete.recording.decodeRr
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

    internal suspend fun recording(s: SessionEntity): DfaRecording {
        val events = dao.events(s.id)
        val active = SessionSummaries.timeline(s, events, s.startUtcMs).active
        return DfaRecording(s, active, DfaRamp.guided(events))
    }

    internal suspend fun analyse(recording: DfaRecording, from: Long, to: Long): DfaResult = withContext(Dispatchers.Default) {
        require(from >= 0L && to <= recording.elapsed && to - from in Dfa.WINDOW_MS..Dfa.MAX_RANGE_MS)
        val id = recording.session.id
        val start = recording.start + from
        val end = recording.start + to
        val rows = dao.dfaSamples(id, start, end)
        val input = RrInput(
            rows.map { RrNotification(it.utcMs, decodeRr(it.rr1024), it.contact) },
            recording.active.map { Span(it.startMs, it.endMs) },
        )
        Dfa.analyse(input, start, end)
    }
}
