package malteish.athlete.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import malteish.athlete.R
import malteish.athlete.recording.Announcer
import malteish.athlete.recording.GpsState
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.LiveState
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.Sport
import malteish.athlete.recording.paceSecondsPerKm
import malteish.athlete.sensor.SensorConnection
import malteish.athlete.sensor.SensorStatus
import malteish.athlete.sensor.SensorStream
import malteish.athlete.ui.training.TrainingViewModel

/**
 * Endurance live screen (spec 3.1, 6): time, heart rate, distance and pace outdoors, sensor and GPS state.
 * Back leaves the session running; stopping is confirmed separately.
 */
@Composable
fun LiveScreen(
    app: AppViewModel, onClose: () -> Unit, onFinished: (String?) -> Unit,
    onTraining: (String) -> Unit, onSetupZones: (Sport, String) -> Unit, training: TrainingViewModel = viewModel(),
    unified: malteish.athlete.ui.strength.UnifiedViewModel = viewModel(),
) {
    val live by app.live.collectAsStateWithLifecycle()
    val sensor by app.sensorStatus.collectAsStateWithLifecycle()
    val zoneSets by training.zoneSets.collectAsStateWithLifecycle()
    val now by ticker(app)
    val scope = rememberCoroutineScope()
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    var waitedMs by remember { mutableLongStateOf(0L) }

    fun stopTrainingPart(owner: String, finish: Boolean) {
        if (stopping) return
        stopping = true
        scope.launch {
            try {
                unified.stop(owner, finish) { onTraining(owner) }.join()
            } finally {
                stopping = false
            }
        }
    }

    BackHandler(onBack = onClose)
    LaunchedEffect(live.sessionId) {
        waitedMs = 0
        while (live.sessionId == null) {
            delay(500)
            waitedMs += 500
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalTheme.current.palette.liveBackground)
            .safeDrawingPadding(),
    ) {
        val sessionId = live.sessionId
        if (sessionId == null) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when {
                    live.startError != null -> Text(stringResource(R.string.start_error, live.startError!!), color = MaterialTheme.colorScheme.error)
                    stopping -> Text(stringResource(R.string.live_saving))
                    waitedMs < 10_000 -> Text(stringResource(R.string.live_starting))
                    else -> Text(stringResource(R.string.live_none))
                }
                OutlinedButton(onClick = onClose) { Text(stringResource(R.string.action_back)) }
            }
            return@Box
        }

        val paused = live.state == SessionState.PAUSED
        val activeMs = live.activeMs(now)
        // A reading can arrive between ticks. Check its age against the recording clock at display time.
        val hr = liveHeartRate(live, sensor, app::nowUtcMs)
        val locale = LocalConfiguration.current.locales[0]
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_back)) }
                Text(
                    stringResource(if (live.part?.rowing == true) R.string.unified_row else Format.sportLabel(live.sport)), Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RecordingStatus(sessionId, paused)
                if (live.persistLate) PersistenceWarning(live)
                live.part?.let { part ->
                    if (!live.trainingPaused) malteish.athlete.ui.strength.PulseSwitch(part.pulse) { unified.movementPulse(part.workoutId, it) }
                    if (!part.pulse && live.measuring) Muted(stringResource(R.string.unified_pulse_other))
                }
                if (live.measuring) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    LiveMetric(
                        hr?.toString() ?: "–", stringResource(R.string.live_hr),
                        icon = R.drawable.ic_heart, prominent = true,
                        color = if (hr == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    )
                    if (hr == null) {
                        val label = if (sensor.signal == Signal.READY) R.string.ux_waiting else sensor.statusText()
                        SignalLabel(if (sensor.signal == Signal.READY) Signal.WAITING else sensor.signal, stringResource(label))
                    }
                }
                if (live.averageBpm != null || live.peakBpm != null) {
                    MetricPair(
                        live.averageBpm?.toString() ?: "–", stringResource(R.string.ux_live_average),
                        live.peakBpm?.toString() ?: "–", stringResource(R.string.ux_live_peak),
                        leftIcon = R.drawable.ic_average, rightIcon = R.drawable.ic_peak,
                    )
                }
                if (live.measuring) zoneSets?.let { sets ->
                    val date = remember(live.localDate, live.startUtcMs) { liveStartDate(live) }
                    LiveZone(sessionId, live.sport, date, sets, hr) { onSetupZones(live.sport, date.toString()) }
                }
                live.program?.let { program -> ProgramStrip(program, activeMs) }
                LiveMetric(Format.duration(activeMs), stringResource(R.string.live_time), icon = R.drawable.ic_stopwatch, prominent = true)
                live.program?.let { ProgramBlock(it, activeMs) }
                if (live.recoveryStartUtcMs != null) malteish.athlete.ui.training.RecoveryBlock(live, now, app)
                if (!live.outdoor) MachineEntry(app.machine, live)
                if (live.outdoor) {
                    MetricPair(
                        Format.distanceKm(live.distanceM, locale), stringResource(R.string.live_distance),
                        Format.pace(paceSecondsPerKm(live.speedMps)), stringResource(R.string.live_pace),
                    )
                    val avg = live.distanceM.takeIf { it > 50 }?.let { activeMs / it }
                    Text(
                        stringResource(R.string.live_avg_pace, Format.pace(avg)),
                        Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge.tabular(),
                        textAlign = TextAlign.Center,
                    )
                }
                if (paused || now - live.startUtcMs - activeMs >= 1000L) {
                    LiveMetric(Format.duration(now - live.startUtcMs), stringResource(R.string.metric_elapsed), icon = R.drawable.ic_clock)
                }
                Disclosure(stringResource(R.string.ux_live_controls), icon = R.drawable.ic_sliders) {
                    StatusRow(live, sensor, now)
                    live.part?.let { part ->
                        if (!live.trainingPaused) OutlinedButton(onClick = { unified.pause(part.workoutId) }) {
                            Text(stringResource(R.string.unified_pause))
                        }
                    }
                    if (!paused && live.recoveryStartUtcMs == null) malteish.athlete.ui.training.RecoveryBlock(live, now, app)
                }
            }
            live.part?.let { part ->
                OutlinedButton(
                    onClick = { stopTrainingPart(part.workoutId, finish = false) },
                    modifier = Modifier.fillMaxWidth(), enabled = !stopping,
                ) { Text(stringResource(R.string.unified_end_continue)) }
                TextButton(onClick = { onTraining(part.workoutId) }, enabled = !stopping, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.unified_pair))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        if (live.trainingPaused) live.part?.let { unified.resume(it.workoutId) }
                        else if (paused) app.resume() else app.pause()
                    },
                    enabled = !stopping,
                    modifier = Modifier.weight(1.35f).heightIn(min = 64.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (paused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        contentColor = MaterialTheme.colorScheme.background,
                    ),
                ) { Text(stringResource(if (live.trainingPaused) R.string.unified_resume else if (paused) R.string.action_resume else R.string.action_pause), style = MaterialTheme.typography.titleMedium) }
                OutlinedButton(
                    onClick = { confirmStop = true }, enabled = !stopping,
                    modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                ) { Text(stringResource(R.string.action_stop), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(stringResource(if (live.part == null) R.string.stop_title else R.string.unified_training_stop)) },
            text = { Text(stringResource(if (live.part == null) R.string.stop_text else R.string.unified_stop_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    val owner = live.part?.workoutId
                    if (owner != null) stopTrainingPart(owner, finish = true)
                    else {
                        stopping = true
                        scope.launch {
                            val saved = app.stop()
                            stopping = false
                            if (saved != null) onFinished(saved)
                        }
                    }
                }) { Text(stringResource(R.string.action_stop_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmStop = false }, colors = ButtonDefaults.textButtonColors()) {
                    Text(stringResource(R.string.action_keep_recording))
                }
            },
        )
    }
}

/**
 * Current and next step with the time left in the step (spec 6, "Ausdauer live"). Derived from active time, so it
 * stands still during a pause. Words carry the meaning, not colour.
 */
@Composable
private fun ProgramBlock(program: IntervalProgram, activeMs: Long) {
    val pos = program.positionAt(activeMs)
    val step = pos.current
    SectionCard(null) {
        if (step == null) {
            Text(stringResource(R.string.live_program_done), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Muted(stringResource(R.string.live_program_done_hint))
        } else {
            val counter = stringResource(R.string.live_step_counter, step.index + 1, pos.stepCount)
            val round = if (step.rounds > 0) stringResource(R.string.live_step_round, step.round, step.rounds) else null
            Text(listOfNotNull(counter, round).joinToString(" · "), style = MaterialTheme.typography.labelLarge)
            Text(
                stringResource(Announcer.movementLabel(step.movement)), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                stringResource(R.string.ux_remaining) + " · " + Format.duration(pos.remainingMs + 999),
                style = MaterialTheme.typography.headlineSmall.tabular(),
            )
            val next = pos.next
            Muted(
                if (next == null) stringResource(R.string.live_step_last)
                else stringResource(R.string.live_step_next, stringResource(Announcer.movementLabel(next.movement)), Format.duration(next.durationMs)),
            )
        }
    }
}

/** Drops stale, disconnected and contact-loss readings instead of displaying the last known pulse. */
internal fun liveHeartRate(live: LiveState, sensor: SensorStatus, nowUtcMs: () -> Long): Int? {
    val timestamp = live.heartRateUtcMs ?: return null
    if (sensor.connection != SensorConnection.STREAMING || SensorStream.HR !in sensor.streams ||
        nowUtcMs() - timestamp !in 0L until 5_000L || live.contact == false || sensor.contact == false
    ) return null
    return live.heartRate?.takeIf { it > 0 }
}

/** Only this visible session may hold the display on. A training pause leaves the switch usable. */
@Composable
private fun RecordingStatus(sessionId: String, paused: Boolean) {
    var keepOnFor by rememberSaveable { mutableStateOf<String?>(null) }
    val keepOn = keepOnFor == sessionId
    if (keepOn) {
        val view = LocalView.current
        LifecycleStartEffect(view) {
            val previous = view.keepScreenOn
            view.keepScreenOn = true
            onStopOrDispose { view.keepScreenOn = previous }
        }
    }

    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.align(Alignment.CenterVertically).padding(end = 12.dp)) {
            SignalLabel(
                if (paused) Signal.WAITING else Signal.READY,
                stringResource(if (paused) R.string.live_paused else R.string.live_recording),
            )
        }
        Row(
            Modifier.heightIn(min = 48.dp).toggleable(keepOn, role = Role.Switch) { keepOnFor = if (it) sessionId else null },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.morning_keep_screen_on), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
            Switch(checked = keepOn, onCheckedChange = null)
        }
    }
}

@Composable
private fun MetricPair(
    left: String, leftLabel: String, right: String, rightLabel: String,
    @DrawableRes leftIcon: Int? = null, @DrawableRes rightIcon: Int? = null,
) {
    if (LocalDensity.current.fontScale > 1.3f) {
        LiveMetric(left, leftLabel, icon = leftIcon)
        LiveMetric(right, rightLabel, icon = rightIcon)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LiveMetric(left, leftLabel, Modifier.weight(1f), icon = leftIcon)
            LiveMetric(right, rightLabel, Modifier.weight(1f), icon = rightIcon)
        }
    }
}

@Composable
private fun LiveMetric(
    value: String, label: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null,
    prominent: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (prominent) 12.dp else 6.dp, Alignment.CenterHorizontally),
        ) {
            if (icon != null) Icon(
                painterResource(icon), contentDescription = null, modifier = Modifier.size(if (prominent) 42.dp else 26.dp),
                tint = if (prominent) color else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BasicText(
                text = value,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.displayLarge.tabular().copy(
                    color = color, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = if (prominent) 100.sp else 52.sp, stepSize = 1.sp),
            )
        }
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PersistenceWarning(live: LiveState) {
    Text(
        stringResource(R.string.persist_late, live.lastPersistedUtcMs?.let { Format.time(it) } ?: "–"),
        color = MaterialTheme.colorScheme.error,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    )
}

/** Sensor, GPS and saving state in words, never by colour alone (spec 6). */
@Composable
private fun StatusRow(live: LiveState, sensor: SensorStatus, now: Long) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SensorIndicator(sensor)
        if (live.outdoor) {
            val gps = when (live.gps) {
                GpsState.NOT_USED -> null
                GpsState.NO_PERMISSION -> stringResource(R.string.gps_state_no_permission)
                GpsState.DISABLED -> stringResource(R.string.gps_state_disabled)
                GpsState.WAITING -> stringResource(R.string.gps_state_waiting)
                GpsState.OK -> stringResource(R.string.gps_state_ok, live.gpsAccuracyM?.let { "%.0f".format(it) } ?: "?")
                GpsState.STALE -> stringResource(R.string.gps_state_stale, ((now - (live.lastFixUtcMs ?: now)) / 1000).toString())
            }
            gps?.let {
                val signal = when (live.gps) {
                    GpsState.OK -> Signal.READY
                    GpsState.WAITING, GpsState.NOT_USED -> Signal.WAITING
                    else -> Signal.ATTENTION
                }
                Text(it, style = MaterialTheme.typography.bodyMedium, color = signal.color())
            }
        } else {
            Text(stringResource(R.string.env_indoor_no_gps), style = MaterialTheme.typography.bodyMedium)
        }

    }
}

@Composable
fun sensorSummary(s: SensorStatus): String {
    val name = s.device?.name
    val battery = s.batteryPercent?.let { stringResource(R.string.sensor_battery, it) }
    val base = when (s.connection) {
        SensorConnection.NOT_SET_UP -> stringResource(R.string.sensor_not_set_up)
        SensorConnection.NO_PERMISSION -> stringResource(R.string.sensor_no_permission)
        SensorConnection.BLUETOOTH_OFF -> stringResource(R.string.sensor_bt_off)
        SensorConnection.IDLE -> stringResource(R.string.sensor_idle, name ?: "")
        SensorConnection.CONNECTING -> stringResource(R.string.sensor_connecting, name ?: "")
        SensorConnection.CONNECTED -> stringResource(R.string.sensor_connected, name ?: "")
        SensorConnection.STREAMING -> stringResource(R.string.sensor_streaming, name ?: "")
        SensorConnection.RECONNECTING -> stringResource(R.string.sensor_reconnecting, name ?: "")
    }
    val streams = s.streams.takeIf { it.isNotEmpty() }?.joinToString("+") { it.name }
    return listOfNotNull(base, battery, streams).joinToString(" · ")
}
