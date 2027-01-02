package malteish.athlete.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import malteish.athlete.R
import malteish.athlete.recording.LiveState
import malteish.athlete.recording.MachineSample
import malteish.athlete.recording.MachineSource
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.paceSecondsPerKm
import malteish.athlete.sensor.FitnessMachine
import malteish.athlete.sensor.GuestStatus
import malteish.athlete.sensor.MachinePhase
import malteish.athlete.sensor.MachineState
import malteish.athlete.sensor.MachineProbe
import malteish.athlete.sensor.hasLifeFitnessProfile
import malteish.athlete.sensor.NearbyMachine

@Composable
internal fun MachineEntry(machine: FitnessMachine, live: LiveState? = null, quick: Boolean = false, onChoose: () -> Unit = {}) {
    val state by machine.state.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (open) machine.search()
    }
    fun search() {
        if (FitnessMachine.permissions.all(context::granted)) machine.search()
        else permissions.launch(FitnessMachine.permissions)
    }
    fun close() {
        machine.stopScan()
        open = false
    }

    LifecycleStartEffect(machine) {
        machine.previewVisible(true)
        onStopOrDispose { machine.previewVisible(false) }
    }
    val selected = state.selected
    val current = state.reading
    if (live != null) {
        // Only the recorder's deltas belong to the session, never the console's initial counters.
        val measured = live.machineSample
        if (current != null && live.state == SessionState.RECORDING) {
            MachineMetrics(current.copy(distanceM = measured?.distanceM, energyKj = measured?.energyKj))
        } else {
            measured?.distanceM?.let {
                MetricRow(stringResource(R.string.machine_distance), Format.distanceKm(it, LocalConfiguration.current.locales[0]) + " km")
            }
        }
    }
    NavigationRow(
        title = selected?.displayName() ?: stringResource(if (quick) R.string.treadmill_connect else R.string.machine_connect),
        summary = if (selected == null) stringResource(if (quick) R.string.treadmill_hint else R.string.machine_services) else state.status(),
        icon = R.drawable.ic_bluetooth_machine,
    ) {
        open = true
        if (state.selected == null && state.phase != MachinePhase.SCANNING) search()
    }
    if (quick) {
        if (selected != null && !open) {
            if (state.phase == MachinePhase.WAITING) Muted(stringResource(R.string.machine_wait_hint))
            GuestControls(state, machine)
            state.reading?.let { MachineMetrics(it) }
        }
    } else {
        if (live == null) LifeFitnessQrPreview()
        MachineHistory(machine)
    }
    if (open) {
        Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.machine_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = ::close, modifier = Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.ux_done)) }
                    }
                    HorizontalDivider()
                    if (selected == null) {
                        MachineSearch(state, ::search, machine::stopScan, quick) { device, detailed ->
                            onChoose()
                            machine.connect(device, detailed)
                            if (quick) close()
                        }
                    } else {
                        MachineDetails(state, selected, machine, allowGuest = live == null) {
                            machine.disconnect()
                            close()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MachineSearch(state: MachineState, search: () -> Unit, stop: () -> Unit, quick: Boolean, connect: (NearbyMachine, Boolean) -> Unit) {
    val context = LocalContext.current
    var detailed by rememberSaveable { mutableStateOf(quick) }
    val scanning = state.phase == MachinePhase.SCANNING
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(state.status(), style = MaterialTheme.typography.titleMedium)
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
        Muted(stringResource(R.string.machine_search_hint))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.machine_debug), Modifier.weight(1f))
            Switch(checked = detailed, onCheckedChange = { detailed = it })
        }
        if (detailed) Muted(stringResource(R.string.machine_debug_note))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = if (scanning) stop else search) {
                Text(stringResource(if (scanning) R.string.machine_stop_scan else R.string.machine_scan))
            }
            if (state.phase == MachinePhase.PERMISSION) {
                OutlinedButton(onClick = { context.openAppSettings() }) { Text(stringResource(R.string.action_app_settings)) }
            }
            if (state.phase == MachinePhase.OFF) {
                OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) {
                    Text(stringResource(R.string.ux_open_bluetooth))
                }
            }
        }
    }
    LazyColumn(Modifier.fillMaxWidth()) {
        items(state.results, key = { it.address }) { device ->
            val summary = buildList {
                add(device.address.takeLast(5) + " · " + device.rssi + " dBm")
                add(device.advertised.joinToString(" · ") { it.bluetoothLabel() }.ifEmpty { stringResource(R.string.machine_unadvertised) })
            }.joinToString("\n")
            if (device.connectable) {
                NavigationRow(device.displayName(), summary, emphasized = device.fitness) { connect(device, detailed) }
            } else {
                Column(Modifier.padding(16.dp)) {
                    Text(device.displayName(), style = MaterialTheme.typography.titleMedium)
                    Muted(summary)
                    Muted(stringResource(R.string.machine_beacon))
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun MachineDetails(state: MachineState, device: NearbyMachine, machine: FitnessMachine, allowGuest: Boolean, disconnect: () -> Unit) {
    val context = LocalContext.current
    val signal = when (state.phase) {
        MachinePhase.LIVE -> Signal.READY
        MachinePhase.CONNECTING, MachinePhase.DISCOVERING, MachinePhase.SUBSCRIBING, MachinePhase.WAITING -> Signal.WAITING
        else -> Signal.WARNING
    }
    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SignalLabel(signal, device.displayName(), state.status())
                if (state.phase == MachinePhase.WAITING) Muted(stringResource(R.string.machine_wait_hint))
                if (state.services.hasLifeFitnessProfile()) {
                    Text(stringResource(R.string.machine_life_fitness))
                    if (allowGuest) GuestControls(state, machine)
                }
                state.reading?.let {
                    SectionCard(stringResource(R.string.machine_console)) { MachineMetrics(it) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (signal == Signal.WARNING || state.phase == MachinePhase.WAITING) {
                        Button(onClick = { machine.connect(device, state.detailed) }) { Text(stringResource(R.string.machine_retry)) }
                    }
                    OutlinedButton(onClick = machine::showResults) { Text(stringResource(R.string.machine_others)) }
                    TextButton(onClick = disconnect) { Text(stringResource(R.string.machine_disconnect)) }
                }
                SectionHeading(stringResource(R.string.machine_services))
                val diag = state.diagnostics
                val info = listOf(MachineProbe.MANUFACTURER, MachineProbe.MODEL, MachineProbe.FIRMWARE)
                    .mapNotNull { diag.replies[it] }.joinToString(" · ")
                if (info.isNotBlank()) Text(info)
                Muted(stringResource(R.string.machine_packets, state.packets, diag.fragments, diag.invalid))
                if (state.detailed) {
                    OutlinedButton(onClick = { context.copyMachineReport(state.report() + machine.currentTrace()) }) {
                        Text(stringResource(R.string.machine_copy_raw))
                    }
                }
                OutlinedButton(onClick = {
                    context.copyMachineReport(state.report())
                }) { Text(stringResource(R.string.machine_copy)) }
                Text(stringResource(R.string.machine_advertised), style = MaterialTheme.typography.titleSmall)
                SelectionContainer {
                    Text(device.advertised.joinToString("\n") { it.bluetoothLabel() }.ifEmpty { stringResource(R.string.machine_unadvertised) })
                }
                SectionHeading(stringResource(R.string.machine_discovered, state.services.size))
            }
        }
        items(state.services) { service ->
            SectionCard(null) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(service.uuid.bluetoothLabel(), style = MaterialTheme.typography.titleMedium)
                        for (field in service.fields) {
                            Text(field.line(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        item { Muted(stringResource(R.string.machine_privacy), Modifier.padding(bottom = 24.dp)) }
    }
}

@Composable
internal fun NearbyMachine.displayName() = name ?: stringResource(R.string.machine_unnamed, address.takeLast(5))

@Composable
internal fun MachineState.status(): String {
    val text = when (phase) {
        MachinePhase.IDLE -> R.string.machine_ready
        MachinePhase.SCANNING -> R.string.machine_scanning
        MachinePhase.FOUND -> if (results.isEmpty()) R.string.machine_empty else R.string.machine_select
        MachinePhase.PERMISSION -> R.string.machine_permission
        MachinePhase.NO_ADAPTER -> R.string.machine_unavailable
        MachinePhase.OFF -> R.string.ux_bluetooth
        MachinePhase.SCAN_FAILED -> R.string.machine_scan_failed
        MachinePhase.CONNECTING -> R.string.machine_connecting
        MachinePhase.DISCOVERING -> R.string.machine_discovering
        MachinePhase.SUBSCRIBING -> R.string.machine_subscribing
        MachinePhase.UNSUPPORTED -> R.string.machine_unsupported
        MachinePhase.WAITING -> R.string.machine_waiting
        MachinePhase.LIVE -> R.string.machine_live
        MachinePhase.STALE -> R.string.machine_stale
        MachinePhase.INVALID_DATA -> R.string.machine_invalid
        MachinePhase.CONNECTION_FAILED -> R.string.machine_connection_failed
        MachinePhase.DISCOVERY_FAILED -> R.string.machine_discovery_failed
        MachinePhase.SUBSCRIBE_FAILED -> R.string.machine_subscribe_failed
        MachinePhase.TIMEOUT -> R.string.machine_timeout
        MachinePhase.DISCONNECTED -> R.string.machine_detached
    }
    return listOfNotNull(stringResource(text), channel?.data?.bluetoothLabel(), code?.let { "#$it" }).joinToString(" · ")
}

@Composable
private fun MachineMetrics(value: MachineSample) {
    val locale = LocalConfiguration.current.locales[0]
    val speed = value.speedMps
    val pace = paceSecondsPerKm(speed)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (speed != null) Text(
                String.format(locale, "%.2f km/h", speed * 3.6), style = MaterialTheme.typography.headlineMedium.tabular(),
                color = MaterialTheme.colorScheme.primary,
            )
            if (value.source != MachineSource.BIKE && pace != null) {
                Text(Format.pace(pace) + " min/km", style = MaterialTheme.typography.headlineMedium.tabular())
            }
        }
        val fields = buildList {
            value.distanceM?.let { add(Format.distanceKm(it, locale) + " km") }
            value.watts?.let { add("$it W") }
            value.gradePercent?.let { add(String.format(locale, "%.1f %%", it)) }
            value.energyKj?.let { add("${it.roundToInt()} kJ") }
            value.cadence?.let { add(String.format(locale, "%.1f /min", it)) }
        }
        if (fields.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            fields.forEach { Text(it, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleLarge.tabular()) }
        }
    }
}

@Composable
internal fun MachineSummary(samples: List<MachineSample>) {
    val last = samples.lastOrNull() ?: return
    val locale = LocalConfiguration.current.locales[0]
    val distance = last.distanceM?.let { Format.distanceKm(it, locale) + " km" }
    Disclosure(stringResource(R.string.machine_title), summary = distance, icon = R.drawable.ic_bluetooth_machine) {
        if (distance != null) MetricRow(stringResource(R.string.machine_distance), distance,
            stringResource(R.string.machine_origin), stringResource(R.string.machine_explain))
        samples.mapNotNull { it.speedMps }.maxOrNull()?.let {
            MetricRow(stringResource(R.string.machine_top_speed), String.format(locale, "%.2f km/h", it * 3.6))
        }
        samples.mapNotNull { it.watts }.maxOrNull()?.let { MetricRow(stringResource(R.string.machine_peak_w), "$it W") }
        last.energyKj?.let { MetricRow(stringResource(R.string.machine_energy), "${it.roundToInt()} kJ") }
        MetricRow(stringResource(R.string.machine_samples), samples.size.toString())
    }
}

private fun android.content.Context.copyMachineReport(text: String) {
    val clip = ClipData.newPlainText("Athlete BLE", text)
    clip.description.extras = android.os.PersistableBundle().apply {
        putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
    }
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}

@Composable
private fun GuestControls(state: MachineState, machine: FitnessMachine) {
    if (state.phase !in listOf(MachinePhase.WAITING, MachinePhase.LIVE, MachinePhase.STALE, MachinePhase.INVALID_DATA)) return
    when (state.guestStatus) {
        GuestStatus.UNAVAILABLE -> return
        GuestStatus.READY -> if (state.phase == MachinePhase.WAITING) {
            Muted(stringResource(R.string.machine_guest_hint))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { machine.tryGuest(false) }) { Text(stringResource(R.string.machine_guest)) }
                OutlinedButton(onClick = { machine.tryGuest(true) }) { Text(stringResource(R.string.machine_test)) }
            }
        }
        GuestStatus.REQUESTED, GuestStatus.SENDING -> Muted(stringResource(R.string.machine_guest_wait))
        GuestStatus.ACCEPTED -> Muted(stringResource(R.string.machine_guest_accepted))
        GuestStatus.DECLINED -> Muted(stringResource(R.string.machine_guest_declined))
        GuestStatus.FAILED -> Muted(stringResource(R.string.machine_guest_failed))
    }
}

@Composable
internal fun MachineHistory(machine: FitnessMachine) {
    val context = LocalContext.current
    val history by machine.history.collectAsStateWithLifecycle()
    val status by machine.reportStatus.collectAsStateWithLifecycle()
    if (history.isNotEmpty()) {
        Disclosure(stringResource(R.string.machine_history, history.size), icon = R.drawable.ic_bluetooth_machine) {
            Muted(stringResource(R.string.machine_history_note))
            OutlinedButton(onClick = { context.copyMachineReport(history.visitReport(false)) }) {
                Text(stringResource(R.string.machine_copy))
            }
            if (history.any { it.second.isNotEmpty() }) {
                Muted(stringResource(R.string.machine_debug_note))
                OutlinedButton(onClick = { context.copyMachineReport(history.visitReport(true)) }) {
                    Text(stringResource(R.string.machine_copy_raw))
                }
            }
            TextButton(onClick = machine::clearHistory, enabled = !status.busy) { Text(stringResource(R.string.machine_forget)) }
        }
    }
}
