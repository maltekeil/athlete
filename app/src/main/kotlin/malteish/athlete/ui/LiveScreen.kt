package malteish.athlete.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import malteish.athlete.ui.strength.ToggleRow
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
 * With intervals the current step and its remaining time come first. Settings and sensor details are behind "⋯".
 * Back leaves the session running; only a session outside a training is confirmed before it stops.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(
    app: AppViewModel, onClose: () -> Unit, onFinished: (String?) -> Unit,
    onTraining: (String) -> Unit, onSensor: () -> Unit, onSetupZones: (Sport, String) -> Unit, training: TrainingViewModel = viewModel(),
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

    fun stopTrainingPart(owner: String) {
        if (stopping) return
        stopping = true
        scope.launch {
            try {
                unified.stop(owner, finish = false) { onTraining(owner) }.join()
            } finally {
                stopping = false
            }
        }
    }

    // Leaving the live view never ends the movement. Within a training it leads to the list with the other exercises.
    fun close() = live.part?.let { onTraining(it.workoutId) } ?: onClose()
    var options by rememberSaveable { mutableStateOf(false) }
    var keepOnFor by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(onBack = ::close)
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
            KeepScreenOn(keepOnFor == sessionId)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::close) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
                Text(
                    stringResource(if (live.part?.rowing == true) R.string.unified_row else Format.sportLabel(live.sport)), Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(onClick = { options = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.ux_other_options)) }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (paused) SignalLabel(Signal.WAITING, stringResource(R.string.live_paused))
                if (live.persistLate) PersistenceWarning(live)
                val program = live.program
                if (program != null) {
                    ProgramBlock(program, activeMs)
                    ProgramStrip(program, activeMs)
                    MetricPair(
                        Format.duration(activeMs), stringResource(R.string.live_time),
                        Format.duration((program.totalMs - activeMs).coerceAtLeast(0)), stringResource(R.string.live_total_left),
                    )
                } else LiveMetric(Format.duration(activeMs), stringResource(R.string.live_time), icon = R.drawable.ic_stopwatch, prominent = true)
                if (live.recoveryStartUtcMs != null) malteish.athlete.ui.training.RecoveryBlock(live, now, app)
                if (live.measuring && hr != null) LiveMetric(
                    hr.toString(), stringResource(R.string.live_hr), icon = R.drawable.ic_heart, prominent = program == null,
                    color = MaterialTheme.colorScheme.primary,
                )
                else if (live.measuring) SensorHint(sensor, onSensor)
                if (live.averageBpm != null || live.peakBpm != null) {
                    MetricPair(
                        live.averageBpm?.toString() ?: "–", stringResource(R.string.ux_live_average),
                        live.peakBpm?.toString() ?: "–", stringResource(R.string.ux_live_peak),
                        leftIcon = R.drawable.ic_average, rightIcon = R.drawable.ic_peak,
                    )
                }
                // Without a strap there is no zone to be in.
                if (live.measuring && (hr != null || live.averageBpm != null)) zoneSets?.let { sets ->
                    val date = remember(live.localDate, live.startUtcMs) { liveStartDate(live) }
                    LiveZone(sessionId, live.sport, date, sets, hr) { onSetupZones(live.sport, date.toString()) }
                }
                if (!live.outdoor) MachineEntry(app.machine, live)
                if (live.outdoor) {
                    MetricPair(
                        Format.distanceKm(live.distanceM, locale), stringResource(R.string.live_distance),
                        Format.pace(paceSecondsPerKm(live.speedMps)), stringResource(R.string.live_pace),
                    )
                    val avg = live.distanceM.takeIf { it > 50 }?.let { activeMs / it }
                    if (avg != null) Text(
                        stringResource(R.string.live_avg_pace, Format.pace(avg)),
                        Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge.tabular(),
                        textAlign = TextAlign.Center,
                    )
                }
                if (paused || now - live.startUtcMs - activeMs >= 1000L) {
                    LiveMetric(Format.duration(now - live.startUtcMs), stringResource(R.string.metric_elapsed), icon = R.drawable.ic_clock)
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
                    // Ending a movement leads back to the training, so there is nothing to confirm.
                    onClick = { live.part?.let { stopTrainingPart(it.workoutId) } ?: run { confirmStop = true } },
                    enabled = !stopping,
                    modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                ) { Text(stringResource(R.string.action_stop), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }

    live.sessionId?.takeIf { options }?.let { sessionId ->
        ModalBottomSheet(onDismissRequest = { options = false }) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToggleRow(stringResource(R.string.morning_keep_screen_on), keepOnFor == sessionId) { keepOnFor = if (it) sessionId else null }
                live.part?.let { part ->
                    if (!live.trainingPaused) {
                        ToggleRow(stringResource(R.string.movement_strap), part.pulse) { unified.movementPulse(part.workoutId, it) }
                        OutlinedButton(onClick = { options = false; unified.pause(part.workoutId) }) { Text(stringResource(R.string.unified_pause)) }
                    }
                }
                StatusRow(live, sensor, now)
                if (live.state != SessionState.PAUSED && live.recoveryStartUtcMs == null) malteish.athlete.ui.training.RecoveryBlock(live, now, app)
            }
        }
    }
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(stringResource(R.string.stop_title)) },
            text = { Text(stringResource(R.string.stop_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    stopping = true
                    scope.launch {
                        val saved = app.stop()
                        stopping = false
                        if (saved != null) onFinished(saved)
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
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (step == null) {
            Text(stringResource(R.string.live_program_done), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Muted(stringResource(R.string.live_program_done_hint))
        } else {
            Text(
                stringResource(Announcer.movementLabel(step.movement)), style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, textAlign = TextAlign.Center,
            )
            LiveMetric(Format.duration(pos.remainingMs + 999), stringResource(R.string.ux_remaining), prominent = true)
            val next = pos.next
            Text(
                if (next == null) stringResource(R.string.live_step_last)
                else stringResource(R.string.live_step_next, stringResource(Announcer.movementLabel(next.movement)), Format.duration(next.durationMs)),
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
            )
            Muted(
                if (step.rounds > 0) stringResource(R.string.live_step_round, step.round, step.rounds)
                else stringResource(R.string.live_step_counter, step.index + 1, pos.stepCount),
                Modifier.padding(top = 4.dp),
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

/** Only while this session is visible. */
@Composable
private fun KeepScreenOn(on: Boolean) {
    if (!on) return
    val view = LocalView.current
    LifecycleStartEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onStopOrDispose { view.keepScreenOn = previous }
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
