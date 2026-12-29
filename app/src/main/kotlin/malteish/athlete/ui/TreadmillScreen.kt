package malteish.athlete.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.recording.Sport
import malteish.athlete.recording.StartRequest
import malteish.athlete.sensor.FitnessMachine
import malteish.athlete.sensor.GuestStatus
import malteish.athlete.sensor.MachinePhase
import malteish.athlete.sensor.MachineState
import malteish.athlete.sensor.NearbyMachine
import malteish.athlete.sensor.TreadmillAction
import malteish.athlete.sensor.ftms
import malteish.athlete.sensor.soleConsole
import malteish.athlete.sensor.treadmillAction
import malteish.athlete.ui.strength.StrengthViewModel

internal data class TreadmillScanResult(
    val message: Int,
    val choices: List<NearbyMachine> = emptyList(),
    val automatic: NearbyMachine? = null,
)

internal fun MachineState.treadmillScanResult(): TreadmillScanResult? {
    if (phase != MachinePhase.FOUND) return null
    if (results.isEmpty()) return TreadmillScanResult(R.string.machine_empty)
    soleConsole()?.let { return TreadmillScanResult(R.string.machine_connecting, automatic = it) }
    val candidates = results.filter { it.ftms }
    return if (candidates.isEmpty()) TreadmillScanResult(R.string.treadmill_no_match)
    else TreadmillScanResult(R.string.treadmill_choose, choices = candidates)
}

@Composable
internal fun TreadmillScreen(app: AppViewModel, navigator: Navigator, strength: StrengthViewModel = viewModel()) {
    val context = LocalContext.current
    val machine = app.machine
    val state by machine.state.collectAsStateWithLifecycle()
    val data by strength.data.collectAsStateWithLifecycle()
    val live by app.live.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    val start = rememberMovementStart(app, navigator)
    var resumed by remember { mutableStateOf(false) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var handled by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val available = live.sessionId == null && morning.measurementId == null
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (available && !submitted) machine.search(treadmill = true)
    }
    fun scan() {
        requested = true
        handled = false
        if (FitnessMachine.permissions.all(context::granted)) machine.search(treadmill = true)
        else permission.launch(FitnessMachine.permissions)
    }
    fun record() {
        if (submitted || !available || data == null || start.starting) return
        submitted = true
        start.start(StartRequest(Sport.RUNNING, outdoor = false, unified = true, workoutId = strength.active(data)?.id))
    }
    LifecycleResumeEffect(machine) {
        resumed = true
        machine.previewVisible(true)
        onPauseOrDispose {
            if (machine.state.value.phase == MachinePhase.SCANNING) requested = false
            resumed = false
            machine.previewVisible(false)
        }
    }

    val action = state.treadmillAction()
    val phase = state.phase
    val scanResult = state.treadmillScanResult()
    LaunchedEffect(resumed, available, phase, action, state.guestStatus, data != null, submitted) {
        if (!resumed || !available || submitted) return@LaunchedEffect
        if (!requested) {
            scan()
            return@LaunchedEffect
        }
        if (!handled && phase in setOf(MachinePhase.FOUND, MachinePhase.SCAN_FAILED, MachinePhase.OFF,
                MachinePhase.PERMISSION, MachinePhase.NO_ADAPTER)) {
            handled = true
            scanResult?.automatic?.let { machine.connect(it, detailed = true, treadmill = true) }
            return@LaunchedEffect
        }
        when (action) {
            TreadmillAction.GUEST -> machine.tryGuest(testProfile = true)
            TreadmillAction.RECORD -> record()
            TreadmillAction.WAIT -> if (phase == MachinePhase.WAITING && state.guestStatus == GuestStatus.UNAVAILABLE) {
                // A plain FTMS treadmill may stay silent until the belt starts.
                delay(8000)
                if (machine.state.value.phase == MachinePhase.WAITING && machine.state.value.guestStatus == GuestStatus.UNAVAILABLE) record()
            }
            TreadmillAction.FALLBACK -> Unit
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(state.selected?.displayName() ?: stringResource(R.string.treadmill))
        Text(if (scanResult == null) state.status() else stringResource(scanResult.message))
        val retry = (scanResult != null && scanResult.automatic == null) || action == TreadmillAction.FALLBACK || phase in setOf(
            MachinePhase.IDLE, MachinePhase.OFF, MachinePhase.PERMISSION, MachinePhase.NO_ADAPTER, MachinePhase.SCAN_FAILED,
        )
        when {
            !available -> Muted(stringResource(R.string.unified_busy))
            submitted && live.startError != null -> {
                Text(stringResource(R.string.start_error, live.startError.orEmpty()))
                OutlinedButton(onClick = { submitted = false; scan() }) { Text(stringResource(R.string.machine_scan)) }
            }
            retry -> {
                scanResult?.choices?.forEach { device ->
                    NavigationRow(device.displayName(), device.address.takeLast(5) + " · " + device.rssi + " dBm",
                        R.drawable.ic_bluetooth_machine) { machine.connect(device, detailed = true, treadmill = true) }
                }
                OutlinedButton(onClick = ::scan) { Text(stringResource(R.string.machine_scan)) }
                if (phase == MachinePhase.PERMISSION) {
                    TextButton(onClick = { context.openAppSettings() }) { Text(stringResource(R.string.action_app_settings)) }
                }
                Button(onClick = { machine.disconnect(); record() }, enabled = data != null && !submitted) {
                    Text(stringResource(R.string.treadmill_without))
                }
                LifeFitnessQrPreview()
            }
            else -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Muted(stringResource(if (state.guestStatus in setOf(GuestStatus.REQUESTED, GuestStatus.SENDING))
                    R.string.machine_guest_wait else R.string.treadmill_progress))
            }
        }
        Muted(stringResource(R.string.treadmill_info))
        // Keep the result launcher registered even when pausing for the document picker resets the BLE state.
        MachineReportShortcut(machine)
    }
}

@Composable
internal fun MachineReportShortcut(machine: FitnessMachine) {
    val history by machine.history.collectAsStateWithLifecycle()
    val saved by machine.hasTreadmillReports.collectAsStateWithLifecycle()
    val storageError by machine.treadmillStorageError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<Int?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = runCatching {
                    val report = listOf(machine.savedTreadmillReports(), history.visitReport(true), machine.activeManualReport())
                        .filter { it.isNotEmpty() }.joinToString("\n---\n")
                    check(report.isNotEmpty())
                    withContext(Dispatchers.IO) {
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(report) }
                    }
                }.isSuccess
                result = if (ok) R.string.strength_export_done else R.string.strength_export_failed
            }
        }
    }
    if (storageError) Text(stringResource(R.string.treadmill_storage_error))
    if (history.isEmpty() && !saved && !storageError) {
        result?.let { Text(stringResource(it)) }
        return
    }
    OutlinedButton(onClick = { save.launch("Athlete-BLE-${System.currentTimeMillis()}.txt") }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.treadmill_export))
    }
    result?.let { Text(stringResource(it)) }
    Muted(stringResource(R.string.treadmill_report_hint))
    TextButton(onClick = { result = null; machine.clearReports() }) { Text(stringResource(R.string.machine_forget)) }
}
