package malteish.athlete.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import malteish.athlete.R
import malteish.athlete.recording.Sport
import malteish.athlete.recording.StartRequest

/** The free endurance start, with activity and interval choices kept next to the start action. */
@Composable
fun EnduranceStartScreen(
    app: AppViewModel, navigator: Navigator, guided: Route.GuidedMovement? = null,
    strength: malteish.athlete.ui.strength.StrengthViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    training: malteish.athlete.ui.strength.UnifiedViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
) {
    val data by strength.data.collectAsStateWithLifecycle()
    val owner = strength.active(data)?.id
    val routines by training.routines.collectAsStateWithLifecycle()
    val routine = guided?.let { g -> routines.firstOrNull { it.owner == g.id || (it.owner == null && it.id == g.id) } }
    val item = routine?.routine?.exercises?.getOrNull(guided.step)
    if (data == null || (guided != null && item == null)) { Muted(stringResource(R.string.ux_loading)); return }
    if (guided != null && routine?.owner != owner) { Muted(stringResource(R.string.unified_busy)); return }
    var pulse by rememberSaveable { mutableStateOf(item?.pulse ?: true) }
    var parallel by rememberSaveable { mutableStateOf(false) }
    var rowing by rememberSaveable { mutableStateOf(item?.sport == "ROWING") }
    var role by rememberSaveable { mutableStateOf(item?.role ?: "main") }
    val context = LocalContext.current
    val live by app.live.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    val sensor by app.sensorStatus.collectAsStateWithLifecycle()
    var sport by rememberSaveable { mutableStateOf(if (rowing) Sport.OTHER else item?.sport?.let(Sport::valueOf) ?: Sport.RUNNING) }
    var outdoor by rememberSaveable { mutableStateOf(item?.outdoor ?: true) }
    var starting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(live.sessionId, live.startError, starting) {
        if (starting && live.sessionId != null && live.part?.pulseOnly != true) {
            starting = false
            navigator.push(Route.Live)
        } else if (live.startError != null) starting = false
    }
    var askNoLocation by rememberSaveable { mutableStateOf(false) }
    var intervals by rememberSaveable { mutableStateOf(false) }
    var setupText by rememberSaveable { mutableStateOf<String?>(null) }
    val voice by app.voice.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        if (setupText == null) {
            val stored = app.loadIntervalSetup().takeIf { it.program() != null } ?: IntervalSetup()
            if (setupText == null) setupText = stored.encode()
        }
    }
    LaunchedEffect(intervals) { if (intervals) app.checkVoice() }
    val setup = IntervalSetup.decode(setupText)
    val program = if (intervals && setupText != null) setup.program() else null

    fun startNow(withGps: Boolean) {
        if (app.morningLive.value.measurementId != null || (app.live.value.sessionId != null && app.live.value.part?.pulseOnly != true)) return
        if (withGps && !context.granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            askNoLocation = true
            return
        }
        if (intervals && program == null) return
        val selected = if (intervals) program else item?.program?.let { malteish.athlete.recording.IntervalProgram.decode(it) }
        app.start(StartRequest(sport, withGps, selected, unified = true, workoutId = owner, pulse = pulse, role = role,
            rowing = rowing, step = guided?.step, parallel = parallel, routineId = routine?.takeIf { it.owner == null }?.id))
        if (intervals) app.saveIntervalSetup(setup)
        starting = true
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (outdoor && !context.granted(Manifest.permission.ACCESS_FINE_LOCATION)) askNoLocation = true else startNow(outdoor)
    }

    fun onStart() {
        val needed = buildList {
            if (!context.granted(Manifest.permission.POST_NOTIFICATIONS)) add(Manifest.permission.POST_NOTIFICATIONS)
            if (outdoor && !context.granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        if (needed.isEmpty()) startNow(outdoor) else permissions.launch(needed.toTypedArray())
    }

    val morningRunning = morning.measurementId != null
    val sportName = stringResource(if (rowing) R.string.unified_row else Format.sportLabel(sport))
    val environment = stringResource(if (outdoor) R.string.env_outdoor_gps else R.string.env_indoor_no_gps)
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionHeading(stringResource(R.string.ux_sport))
        Disclosure(sportName, summary = environment, icon = R.drawable.ic_endurance) {
            Sport.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { item ->
                        ChoiceChip(
                            selected = !rowing && sport == item, onClick = { sport = item; rowing = false }, modifier = Modifier.weight(1f),
                            label = { Text(stringResource(Format.sportLabel(item))) },
                        )
                    }
                }
            }
        }
        ChoiceChip(rowing, { rowing = !rowing; sport = Sport.OTHER; outdoor = false }, label = { Text(stringResource(R.string.unified_row)) })
        malteish.athlete.ui.strength.RoleSelector(role) { role = it }
        malteish.athlete.ui.strength.PulseSwitch(pulse) { pulse = it }
        if (owner != null) malteish.athlete.ui.strength.ToggleRow(stringResource(R.string.unified_parallel), parallel) { parallel = it }
        if (!rowing) ChoicePair(stringResource(R.string.env_outdoor_gps), stringResource(R.string.env_indoor_no_gps), outdoor) {
            if (it && live.sessionId == null) app.machine.disconnect()
            outdoor = it
        }
        ChoicePair(stringResource(R.string.training_mode_free), stringResource(R.string.training_mode_intervals), !intervals) { intervals = !it }
        if (!intervals && item?.program != null) Muted(item.program.orEmpty())
        if (intervals) {
            if (setupText == null) Muted(stringResource(R.string.ux_loading))
            else QuickIntervals(setup, program, voice) { setupText = it.encode() }
        }
        if (pulse) SensorIndicator(sensor) { navigator.push(Route.Sensor) }
        if (live.sessionId == null && !morningRunning) {
            MachineEntry(app.machine, onChoose = { outdoor = false })
        }
        if (outdoor) GpsLine(app)
        live.startError?.let { Text(stringResource(R.string.start_error, it), color = MaterialTheme.colorScheme.error) }
        if (intervals && setupText != null && program == null) Text(stringResource(R.string.interval_invalid), color = MaterialTheme.colorScheme.error)

        when {
            live.sessionId != null && live.part?.pulseOnly != true -> Button(
                onClick = { navigator.push(Route.Live) }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
            ) { Text(stringResource(R.string.action_open_live), style = MaterialTheme.typography.titleMedium) }
            morningRunning -> NavigationRow(stringResource(R.string.morning_running), icon = R.drawable.ic_sunrise) { navigator.push(Route.Morning) }
            else -> Button(
                onClick = ::onStart,
                enabled = !starting && (!intervals || program != null),
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
            ) { Text(stringResource(R.string.ux_endurance_start, sportName), style = MaterialTheme.typography.titleMedium) }
        }

        SectionHeading(stringResource(R.string.ux_other_options))
        H10Memory(sensor, sport, live.sessionId != null || morningRunning, navigator)
        NavigationRow(stringResource(R.string.manual_title), icon = R.drawable.ic_note) { navigator.push(Route.ManualEntry) }
        NavigationRow(stringResource(R.string.tests_title), icon = R.drawable.ic_pulse) { navigator.push(Route.Tests) }
    }

    if (askNoLocation) {
        AlertDialog(
            onDismissRequest = { askNoLocation = false },
            title = { Text(stringResource(R.string.location_denied_title)) },
            text = { Text(stringResource(R.string.location_denied_text)) },
            confirmButton = {
                TextButton(onClick = {
                    askNoLocation = false
                    startNow(false)
                }) { Text(stringResource(R.string.action_start_without_gps)) }
            },
            dismissButton = {
                Column {
                    TextButton(onClick = {
                        askNoLocation = false
                        context.openAppSettings()
                    }) { Text(stringResource(R.string.action_app_settings)) }
                    TextButton(onClick = { askNoLocation = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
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
