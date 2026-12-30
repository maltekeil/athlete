package malteish.athlete.ui

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import malteish.athlete.R
import malteish.athlete.plan.ROWING
import malteish.athlete.plan.movementSport
import malteish.athlete.plan.ownActivity
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Sport
import malteish.athlete.recording.StartRequest
import malteish.athlete.ui.strength.BigButton
import malteish.athlete.ui.strength.StrengthViewModel
import malteish.athlete.ui.strength.ToggleRow
import malteish.athlete.ui.strength.UnifiedViewModel

/**
 * Setup of one movement, opened from the exercise picker or from a routine step. It comes up as it was used the last
 * time, so starting is one tap; everything else is below the start button.
 */
@Composable
fun EnduranceStartScreen(
    app: AppViewModel, navigator: Navigator, movement: String? = null, guided: Route.GuidedMovement? = null,
    strength: StrengthViewModel = viewModel(), training: UnifiedViewModel = viewModel(),
) {
    val data by strength.data.collectAsStateWithLifecycle()
    val owner = strength.active(data)?.id
    val routines by training.routines.collectAsStateWithLifecycle()
    val item = guided?.let { g -> routines.firstOrNull { it.owner == g.id }?.routine?.exercises?.getOrNull(g.step) }
    val key = item?.sport ?: movement
    if (data == null || key == null) { Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp)); return }
    if (guided != null && guided.id != owner) { Muted(stringResource(R.string.unified_busy), Modifier.padding(16.dp)); return }
    val rowing = key == ROWING
    val sport = movementSport(key)
    val live by app.live.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    val sensor by app.sensorStatus.collectAsStateWithLifecycle()
    val voice by app.voice.collectAsStateWithLifecycle()
    val start = rememberMovementStart(app, navigator)
    var setupText by rememberSaveable { mutableStateOf<String?>(null) }
    var choiceText by rememberSaveable { mutableStateOf<String?>(null) }
    var remembered by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (setupText == null) {
            val stored = app.loadIntervalSetup().takeIf { it.program() != null } ?: IntervalSetup()
            if (setupText == null) setupText = stored.encode()
        }
        if (choiceText == null) {
            val stored = if (item == null) app.loadMovementSetup(key) else null
            remembered = stored != null
            choiceText = (stored ?: MovementSetup(outdoor = item?.outdoor ?: !rowing, pulse = item?.pulse ?: true)).encode()
        }
    }
    val choice = choiceText?.let(MovementSetup::decode) ?: return
    fun choose(changed: MovementSetup) {
        choiceText = changed.encode()
        remembered = false
    }
    LaunchedEffect(choice.intervals) { if (choice.intervals) app.checkVoice() }
    val setup = IntervalSetup.decode(setupText)
    val planned = remember(item?.program) { item?.program?.let { IntervalProgram.decode(it) } }
    val program = if (choice.intervals && setupText != null) setup.program() else null
    val outdoor = choice.outdoor && !rowing
    val name = movementTitle(key)

    fun onStart() {
        if (choice.intervals && program == null) return
        if (item == null) app.saveMovementSetup(key, choice)
        if (choice.intervals) app.saveIntervalSetup(setup)
        start.start(StartRequest(
            sport, outdoor, if (choice.intervals) program else planned, unified = true, workoutId = owner,
            pulse = choice.pulse, role = item?.role ?: "main", rowing = rowing, step = guided?.step, activity = ownActivity(key),
        ))
    }

    val morningRunning = morning.measurementId != null
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard(if (remembered) stringResource(R.string.movement_as_before) else null) {
            Text(
                listOfNotNull(
                    if (rowing) null else stringResource(if (outdoor) R.string.movement_outdoor else R.string.movement_indoor),
                    (program ?: planned.takeIf { !choice.intervals })?.let { stringResource(R.string.training_mode_intervals) + " " + programExtent(it) }
                        ?: stringResource(R.string.training_mode_free),
                    if (choice.pulse) stringResource(R.string.movement_with_pulse) else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.titleMedium,
            )
            item?.note?.let { Muted(it) }
            live.startError?.let { Text(stringResource(R.string.start_error, it), color = MaterialTheme.colorScheme.error) }
            when {
                live.sessionId != null && live.part?.pulseOnly != true -> BigButton(stringResource(R.string.action_open_live), onClick = { navigator.push(Route.Live) })
                morningRunning -> NavigationRow(stringResource(R.string.morning_running), icon = R.drawable.ic_sunrise) { navigator.push(Route.Morning) }
                else -> BigButton(
                    stringResource(R.string.ux_endurance_start, name), onClick = ::onStart,
                    enabled = !start.starting && (!choice.intervals || program != null),
                )
            }
            if (outdoor) GpsLine(app)
        }
        if (!rowing) {
            SectionHeading(stringResource(R.string.movement_place))
            ChoicePair(stringResource(R.string.movement_outdoor), stringResource(R.string.movement_indoor), outdoor) {
                if (it && live.sessionId == null) app.machine.disconnect()
                choose(choice.copy(outdoor = it))
            }
        }
        LocalActivityTypes.current[key]?.let { type ->
            TextButton(onClick = { editing = true }) { Text(stringResource(R.string.activity_edit)) }
            if (editing) ActivityTypeDialog(type, onDismiss = { editing = false }) { editing = false }
        }
        SectionHeading(stringResource(R.string.movement_course))
        ChoicePair(
            stringResource(if (planned != null) R.string.movement_planned else R.string.training_mode_free),
            stringResource(R.string.training_mode_intervals), !choice.intervals,
        ) { choose(choice.copy(intervals = !it)) }
        if (choice.intervals) {
            if (setupText == null) Muted(stringResource(R.string.ux_loading))
            else QuickIntervals(setup, program, voice) { setupText = it.encode() }
            if (setupText != null && program == null) Text(stringResource(R.string.interval_invalid), color = MaterialTheme.colorScheme.error)
        }
        val selected = if (choice.intervals) program else planned
        if (selected?.hasDistance == true) {
            Muted(stringResource(if (outdoor) R.string.iv2_gps_hint else R.string.iv2_machine_hint))
        }
        if (!choice.pulse && selected?.steps?.any { it.targetZone != null } == true) {
            Muted(stringResource(R.string.iv2_hr_hint))
        }
        SectionHeading(stringResource(R.string.movement_devices))
        ToggleRow(stringResource(R.string.movement_strap), choice.pulse) { choose(choice.copy(pulse = it)) }
        if (choice.pulse) SensorHint(sensor) { navigator.push(Route.Sensor) }
        if (live.sessionId == null && !morningRunning) {
            MachineEntry(app.machine, onChoose = { choose(choice.copy(outdoor = false)) })
        }
        Disclosure(stringResource(R.string.ux_other_options), icon = R.drawable.ic_sliders) {
            H10Memory(sensor, sport, live.sessionId != null || morningRunning, navigator)
            NavigationRow(stringResource(R.string.manual_title), icon = R.drawable.ic_note) { navigator.push(Route.ManualEntry) }
            NavigationRow(stringResource(R.string.tests_title), icon = R.drawable.ic_pulse) { navigator.push(Route.Tests) }
        }
    }
}

@Composable
private fun GpsLine(app: AppViewModel) {
    val context = LocalContext.current
    when {
        !context.granted(Manifest.permission.ACCESS_FINE_LOCATION) -> Muted(stringResource(R.string.gps_permission_on_start))
        !app.gpsEnabled() -> Column {
            Text(stringResource(R.string.gps_disabled), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { context.openLocationSettings() }) { Text(stringResource(R.string.action_location_settings)) }
        }
        else -> Muted(stringResource(R.string.gps_ready_hint))
    }
}
