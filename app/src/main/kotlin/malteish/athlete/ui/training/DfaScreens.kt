package malteish.athlete.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import malteish.athlete.R
import malteish.athlete.data.SessionEntity
import malteish.athlete.hrv.Dfa
import malteish.athlete.hrv.DfaResult
import malteish.athlete.recording.LiveState
import malteish.athlete.recording.SessionDetails
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.Sport
import malteish.athlete.sensor.SensorConnection
import malteish.athlete.sensor.SensorStream
import malteish.athlete.ui.AppViewModel
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.HrvEye
import malteish.athlete.ui.HrvValues
import malteish.athlete.ui.MachineEntry
import malteish.athlete.ui.MetricHelp
import malteish.athlete.ui.Muted
import malteish.athlete.ui.NavigationRow
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.Signal
import malteish.athlete.ui.SignalLabel
import malteish.athlete.ui.plan.PlanTextField
import malteish.athlete.ui.rememberMovementStart

@Composable
internal fun DfaTestEntry(navigator: Navigator, vm: DfaViewModel = viewModel()) {
    val hidden by vm.hidden.collectAsStateWithLifecycle(initialValue = false)
    val title = stringResource(R.string.dfa_title)
    if (hidden) {
        TextButton(onClick = { vm.hide(false) }) { Text(stringResource(R.string.tests_show, title)) }
        return
    }
    Text(title, style = MaterialTheme.typography.titleMedium)
    Disclosure(stringResource(R.string.dfa_new), summary = stringResource(R.string.dfa_schedule)) {
        DfaStart(navigator, vm)
    }
    Disclosure(stringResource(R.string.dfa_history), summary = stringResource(R.string.dfa_required)) {
        DfaHistory(vm)
    }
    Disclosure(stringResource(R.string.dfa_about)) {
        Muted(stringResource(R.string.dfa_intro))
        MetricHelp(GlossaryMetric.DFA)
        TextButton(onClick = { vm.hide(true) }) { Text(stringResource(R.string.tests_hide)) }
    }
}

@Composable
private fun DfaStart(navigator: Navigator, vm: DfaViewModel, app: AppViewModel = viewModel()) {
    val start = rememberMovementStart(app, navigator)
    val sensor by app.sensorStatus.collectAsStateWithLifecycle()
    val live by app.live.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    val streaming = sensor.connection == SensorConnection.STREAMING && SensorStream.HR in sensor.streams
    val hasRr by produceState(false, streaming, sensor.device) {
        value = false
        if (streaming) {
            vm.readings.filter { it.contact == false || it.rr1024.isNotEmpty() }.collectLatest {
                value = it.contact != false && it.rr1024.any { rr -> rr > 0 }
                delay(5000L)
                value = false
            }
        }
    }
    var sport by rememberSaveable { mutableStateOf(Sport.RUNNING) }
    var outdoor by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.dfa_schedule), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (type in listOf(Sport.RUNNING, Sport.CYCLING)) {
            ChoiceChip(sport == type, {
                if (sport != type && live.sessionId == null) app.machine.disconnect()
                sport = type
            }, { Text(stringResource(Format.sportLabel(type))) })
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceChip(!outdoor, { outdoor = false }, { Text(stringResource(R.string.movement_indoor)) })
        ChoiceChip(outdoor, { if (live.sessionId == null) app.machine.disconnect(); outdoor = true }, { Text(stringResource(R.string.movement_outdoor)) })
    }
    Muted(stringResource(if (sport == Sport.RUNNING) R.string.dfa_run else R.string.dfa_bike))
    Muted(stringResource(R.string.dfa_safety))
    val ready = streaming && hasRr && sensor.contact != false
    val busy = live.sessionId != null || morning.measurementId != null
    if (!busy && !outdoor && sport == Sport.RUNNING) MachineEntry(app.machine, quick = true)
    when {
        busy -> SignalLabel(Signal.WAITING, stringResource(R.string.dfa_busy))
        !ready -> {
            SignalLabel(Signal.WAITING, stringResource(R.string.dfa_wait), stringResource(R.string.dfa_no_rr))
            OutlinedButton(onClick = { navigator.push(Route.Sensor) }) { Text(stringResource(R.string.title_sensor)) }
        }
        else -> SignalLabel(Signal.READY, stringResource(R.string.dfa_connected))
    }
    live.startError?.let { Muted(stringResource(R.string.start_error, it)) }
    Button(onClick = { start.start(DfaRamp.start(sport, outdoor)) }, enabled = ready && !busy && !start.starting) {
        Text(stringResource(R.string.dfa_start))
    }
}

@Composable
internal fun DfaCue(live: LiveState, activeMs: Long) {
    if (!live.dfaRamp) return
    val elapsed = activeMs / 1000
    val label = when {
        elapsed < DfaRamp.WARMUP -> stringResource(R.string.dfa_warmup)
        elapsed >= DfaRamp.END -> stringResource(R.string.dfa_finish)
        else -> {
            val stage = ((elapsed - DfaRamp.WARMUP) / DfaRamp.SECONDS).toInt() + 1
            stringResource(if (stage == 1) R.string.dfa_first_stage else R.string.dfa_stage, stage, DfaRamp.STAGES)
        }
    }
    SignalLabel(Signal.READY, label)
}

@Composable
private fun DfaHistory(vm: DfaViewModel) {
    val sessions by vm.sessions.collectAsStateWithLifecycle(initialValue = null)
    val list = sessions
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var limit by rememberSaveable { mutableIntStateOf(5) }
    val session = list?.firstOrNull { it.id == selected }
    when {
        list == null -> Muted(stringResource(R.string.dfa_loading))
        list.isEmpty() -> Muted(stringResource(R.string.dfa_no_rr))
        session == null -> {
            Muted(stringResource(R.string.dfa_history_hint))
            list.take(limit).forEach { s ->
                NavigationRow(sessionTitle(s), Format.duration((s.endUtcMs ?: s.startUtcMs) - s.startUtcMs)) {
                    selected = s.id
                }
            }
            if (limit < list.size) {
                TextButton(onClick = { limit += 10 }) { Text(stringResource(R.string.dfa_more)) }
            }
        }
        else -> key(session) {
            Text(sessionTitle(session), style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { selected = null }) { Text(stringResource(R.string.dfa_change)) }
            DfaLoad({ vm.recording(session) }) { DfaRange(it, vm) }
        }
    }
}

@Composable
private fun sessionTitle(s: SessionEntity): String {
    val date = Format.dateTime(s.startUtcMs, ZoneId.of(s.timeZone))
    return stringResource(Format.sportLabel(Sport.valueOf(s.sport))) + " · " + date
}

@Composable
internal fun DfaSection(d: SessionDetails) {
    if (d.state != SessionState.FINISHED || d.session.manual) return
    val guided = DfaRamp.guided(d.events)
    Disclosure(
        stringResource(R.string.dfa_title),
        summary = stringResource(if (d.rrCount == 0) R.string.dfa_required else R.string.dfa_history),
        initiallyExpanded = guided,
    ) {
        if (d.rrCount == 0) {
            Muted(stringResource(R.string.dfa_no_rr))
        } else {
            DfaRange(DfaRecording(d.session, d.active, guided), viewModel())
        }
    }
}

internal fun dfaTime(text: String): Long? {
    val parts = text.trim().split(':')
    if (parts.size !in 1..3 || parts.any { it.isEmpty() || it.length > 6 || !it.all(Char::isDigit) }) return null
    val numbers = parts.map { it.toLongOrNull() ?: return null }
    if (numbers.drop(1).any { it >= 60L }) return null
    return if (numbers.size == 1) numbers.first() * 60_000L else numbers.fold(0L) { v, n -> v * 60 + n } * 1000L
}

@Composable
private fun DfaRange(r: DfaRecording, vm: DfaViewModel) = key(r.session.id, r.elapsed) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.dfa_section, Format.duration(r.elapsed)), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        HrvEye()
    }
    HrvValues {
        if (r.elapsed < Dfa.WINDOW_MS || r.guided && r.defaultTo - r.defaultFrom < Dfa.WINDOW_MS) {
            Muted(stringResource(if (r.guided) R.string.dfa_incomplete else R.string.dfa_too_short))
            return@HrvValues
        }
        val initialFrom = Format.duration(r.defaultFrom)
        val initialTo = Format.duration(r.defaultTo)
        var fromText by rememberSaveable { mutableStateOf(initialFrom) }
        var toText by rememberSaveable { mutableStateOf(initialTo) }
        var show by rememberSaveable { mutableStateOf(r.guided) }
        var ramp by rememberSaveable { mutableStateOf(r.guided) }
        fun changed() { show = false; ramp = false }
        Muted(stringResource(if (r.guided) R.string.dfa_preset else R.string.dfa_choose))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                PlanTextField(stringResource(R.string.dfa_from), fromText, { fromText = it; changed() })
            }
            Column(Modifier.weight(1f)) {
                PlanTextField(stringResource(R.string.dfa_to), toText, { toText = it; changed() })
            }
        }
        val from = dfaTime(fromText)
        val to = dfaTime(toText)
        if (from == null || to == null || to > r.elapsed || to - from !in Dfa.WINDOW_MS..Dfa.MAX_RANGE_MS) {
            Muted(stringResource(R.string.dfa_bad_time))
            return@HrvValues
        }
        val continuous = r.active.any { it.startMs <= r.start + from && it.endMs >= r.start + to }
        if (continuous) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(value = ramp, role = Role.Checkbox) { ramp = it },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(checked = ramp, onCheckedChange = null)
                Text(stringResource(R.string.dfa_confirm), modifier = Modifier.weight(1f))
            }
        } else {
            Muted(stringResource(R.string.dfa_pause))
        }
        if (!show) {
            Button(onClick = { show = true }) { Text(stringResource(R.string.dfa_calculate)) }
        } else {
            key(r, from, to) {
                DfaLoad({ vm.analyse(r, from, to) }) { result: DfaResult ->
                    DfaOutput(result, r, from, to, ramp && continuous)
                }
            }
        }
    }
}

@Composable
private fun <T : Any> DfaLoad(block: suspend () -> T, content: @Composable (T) -> Unit) {
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    key(attempt) {
        val state by produceState<Result<T>?>(null) {
            value = try {
                Result.success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        val result = state
        when {
            result == null -> Muted(stringResource(R.string.dfa_loading))
            result.isFailure -> {
                Muted(stringResource(R.string.dfa_error))
                TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.dfa_retry)) }
            }
            else -> content(result.getOrThrow())
        }
    }
}
