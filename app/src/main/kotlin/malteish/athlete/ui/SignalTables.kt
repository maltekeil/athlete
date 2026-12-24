package malteish.athlete.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import malteish.athlete.R
import malteish.athlete.hrv.RawStatus
import malteish.athlete.recording.RawChannel
import malteish.athlete.recording.RawSignalFile
import malteish.athlete.recording.SessionDetails
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.SignalBreak
import malteish.athlete.recording.SignalQuality
import malteish.athlete.recording.SignalRow
import malteish.athlete.recording.SignalSeries
import malteish.athlete.recording.SignalTable

@Composable
internal fun SignalTables(d: SessionDetails, onChanged: () -> Unit) {
    if (d.state != SessionState.FINISHED) return
    SignalSections(strength = false) { files -> SignalPanel(d, files, onChanged) }
}

@Composable
internal fun SignalSections(strength: Boolean, panel: @Composable (files: Boolean) -> Unit) {
    val title = if (strength) R.string.signals_strength else R.string.signals_title
    val hint = if (strength) R.string.signals_strength_hint else R.string.signals_summary
    Disclosure(stringResource(title), summary = stringResource(hint)) { panel(false) }
    Disclosure(stringResource(R.string.signals_files), summary = stringResource(R.string.signals_files_summary)) { panel(true) }
}

@Composable
internal fun SignalPanel(d: SessionDetails, files: Boolean, onChanged: () -> Unit) {
    if (d.state != SessionState.FINISHED) return
    val vm: SignalViewModel = viewModel(key = "signals-${d.session.id}")
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { vm.picked(it) }
    val zone = remember(d.session.timeZone) { runCatching { ZoneId.of(d.session.timeZone) }.getOrDefault(ZoneId.of("UTC")) }
    fun save(request: SignalExport) {
        if (vm.busy) return
        val name = when (request) {
            is SignalExport.Table -> "table_${request.table.series.name.lowercase()}"
            SignalExport.Rr -> "raw_rr"
            is SignalExport.File -> "raw_${request.file.channel.key}"
        }
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(zone).format(Instant.ofEpochMilli(d.session.startUtcMs))
        vm.prepare(d, request)
        try {
            picker.launch("athlete_${stamp}_$name.csv")
        } catch (_: Exception) {
            vm.picked(null, failed = true)
        }
    }

    if (!files) {
        SignalBrowser(d, zone, vm, ::save)
    } else {
        RawCounts(d)
        if (vm.rawMessage != 0) Text(stringResource(vm.rawMessage))
        key(d.session.id, vm.revision) {
            LoadSignals({ vm.inventory(d.session.id) }) { inventory ->
                RawActions(d, zone, inventory, vm, ::save, onChanged)
            }
        }
    }
}

@Composable
private fun <T> LoadSignals(load: suspend () -> T, content: @Composable (T) -> Unit) {
    var retry by remember { mutableIntStateOf(0) }
    val result by produceState<Result<T>?>(null, retry) {
        value = null
        value = try {
            Result.success(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val loaded = result
    when {
        loaded == null -> Muted(stringResource(R.string.signals_loading))
        loaded.isFailure -> TextButton(onClick = { retry++ }) { Text(stringResource(R.string.signals_load_failed)) }
        else -> content(loaded.getOrThrow())
    }
}

@Composable
private fun SignalBrowser(d: SessionDetails, zone: ZoneId, vm: SignalViewModel, save: (SignalExport) -> Unit) {
    var series by rememberSaveable(d.session.id) {
        mutableStateOf(if (d.hr.isEmpty() && d.fixCount > 0) SignalSeries.GPS else SignalSeries.HR)
    }
    var filtered by rememberSaveable { mutableStateOf(false) }
    var gapsOnly by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (item in SignalSeries.entries) {
            val label = when (item) {
                SignalSeries.HR -> R.string.signals_hr
                SignalSeries.RR -> R.string.signals_rr
                SignalSeries.HRV -> R.string.signals_hrv
                SignalSeries.GPS -> R.string.signals_gps
            }
            ChoiceChip(series == item, { series = item }, { Text(stringResource(label)) })
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (series != SignalSeries.HRV) {
            ChoiceChip(!filtered, { filtered = false }, { Text(stringResource(R.string.signals_raw)) })
            ChoiceChip(filtered, { filtered = true }, {
                Text(stringResource(if (series == SignalSeries.RR) R.string.hrv_show_corrected else R.string.signals_filtered))
            })
        }
        ChoiceChip(gapsOnly, { gapsOnly = !gapsOnly }, { Text(stringResource(R.string.signals_gaps_only)) })
    }
    val rr = series == SignalSeries.HRV || series == SignalSeries.RR
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (series) {
            SignalSeries.HR -> MetricHelp(GlossaryMetric.HR)
            SignalSeries.RR -> MetricHelp(GlossaryMetric.RR)
            SignalSeries.HRV -> MetricHelp(GlossaryMetric.RMSSD)
            SignalSeries.GPS -> {
                MetricHelp(GlossaryMetric.PACE)
                MetricHelp(GlossaryMetric.ELEVATION)
            }
        }
        if (rr) HrvEye()
    }
    Muted(when (series) {
        SignalSeries.HR -> stringResource(R.string.signals_hr_method)
        SignalSeries.RR -> stringResource(R.string.signals_rr_method)
        SignalSeries.HRV -> stringResource(R.string.signals_hrv_method)
        SignalSeries.GPS -> stringResource(R.string.signals_gps_method, d.sport.maxPlausibleSpeedMps.toInt())
    })
    key(d, series, filtered, gapsOnly) {
        LoadSignals({ vm.table(d, series, filtered, gapsOnly) }) { table ->
            val hidden = rr && LocalHrvHidden.current
            if (table.rows.isEmpty() || (!gapsOnly && table.rows.all { it is SignalRow.Gap })) {
                Muted(stringResource(when {
                    gapsOnly -> R.string.signals_no_gaps
                    series == SignalSeries.HRV -> R.string.signals_no_windows
                    series == SignalSeries.RR && d.hrv != null && filtered -> R.string.hrv_no_segments
                    series == SignalSeries.RR -> R.string.detail_no_rr
                    filtered -> R.string.signals_no_filtered
                    series == SignalSeries.GPS -> R.string.signals_no_gps
                    else -> R.string.signals_no_hr
                }))
            }
            if (table.rows.isNotEmpty()) SignalRows(table, zone, hidden, vm.busy, save)
        }
    }
    if (vm.tableMessage != 0) Text(stringResource(vm.tableMessage))
}

private const val SIGNAL_PAGE_SIZE = 10

@Composable
private fun SignalRows(table: SignalTable, zone: ZoneId, hidden: Boolean, busy: Boolean, save: (SignalExport) -> Unit) {
    val clock = remember(zone) { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS xxx").withZone(zone) }
    val count = table.rows.size
    var selected by remember(table) { mutableStateOf(emptySet<Int>()) }
    var page by remember(table) { mutableIntStateOf(0) }
    val lastPage = (count - 1) / SIGNAL_PAGE_SIZE
    val first = page * SIGNAL_PAGE_SIZE
    val end = minOf(first + SIGNAL_PAGE_SIZE, count)
    if (hidden) Muted(stringResource(R.string.signals_hidden))
    else {
        if (lastPage > 0) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { page-- }, enabled = page > 0) { Text(stringResource(R.string.values_prev)) }
                Text(stringResource(R.string.values_range, first + 1, end, count), Modifier.align(Alignment.CenterVertically))
                TextButton(onClick = { page++ }, enabled = page < lastPage) { Text(stringResource(R.string.values_next)) }
            }
            if (lastPage > 5) {
                val label = stringResource(R.string.signals_page)
                Slider(
                    page.toFloat(), { page = it.roundToInt() }, valueRange = 0f..lastPage.toFloat(),
                    modifier = Modifier.semantics { contentDescription = label },
                )
            }
        }
        Muted(stringResource(R.string.signals_columns, zone.id))
        for (i in first until end) {
            val row = table.rows[i]
            val checked = i in selected
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Checkbox) {
                    selected = if (it) selected + i else selected - i
                }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked, onCheckedChange = null)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Muted(clock.format(Instant.ofEpochMilli(row.timeMs)))
                    SignalReading(row, clock)
                }
            }
        }
    }
    if (selected.isNotEmpty()) {
        TextButton(onClick = { selected = emptySet() }) { Text(stringResource(R.string.values_unselect, selected.size)) }
    }
    OutlinedButton(onClick = { save(SignalExport.Table(table, selected)) }, enabled = !busy) {
        Text(if (selected.isEmpty()) stringResource(R.string.plan_table_export_all, count)
            else stringResource(R.string.plan_table_export_selected, selected.size))
    }
}

@Composable
private fun SignalReading(row: SignalRow, clock: DateTimeFormatter) {
    val locale = LocalConfiguration.current.locales[0]
    fun number(value: Number?, places: Int = 2) = value?.let { String.format(locale, "%.${places}f", it.toDouble()) } ?: "–"
    when (row) {
        is SignalRow.Gap -> Text(when (row.reason) {
            SignalBreak.PAUSE -> stringResource(R.string.signals_pause)
            SignalBreak.INTERRUPTED -> stringResource(R.string.signals_interruption)
            SignalBreak.GPS_LOST -> stringResource(R.string.signals_gps_lost)
            SignalBreak.SENSOR_LOST -> stringResource(R.string.signals_sensor_lost)
            SignalBreak.SPACING -> stringResource(R.string.signals_spacing, clock.format(Instant.ofEpochMilli(checkNotNull(row.untilMs))))
        })
        is SignalRow.Pulse -> {
            Text("${row.point.bpm} ${stringResource(R.string.unit_bpm)}")
            Muted(stringResource(qualityLabel(row.quality)))
        }
        is SignalRow.Beat -> {
            Text(stringResource(R.string.signals_ms, number(row.ms, 1)))
            Muted(stringResource(when (row.correction) {
                RawStatus.KEPT -> R.string.signals_kept
                RawStatus.MISSED_SPLIT -> R.string.rr_status_missed
                RawStatus.EXTRA_MERGED -> R.string.rr_status_extra
                RawStatus.LONG_REPLACED -> R.string.rr_status_long
                RawStatus.SHORT_REPLACED -> R.string.rr_status_short
                RawStatus.REMOVED_IMPOSSIBLE -> R.string.rr_status_impossible
                RawStatus.NO_CONTACT -> R.string.rr_status_no_contact
                RawStatus.SHORT_SEGMENT -> R.string.rr_status_short_segment
                RawStatus.INACTIVE -> R.string.rr_status_inactive
            }))
        }
        is SignalRow.Window -> {
            val w = row.window
            Text(if (w.rmssdMs == null) stringResource(R.string.signals_invalid_window)
                else stringResource(R.string.signals_ms, number(w.rmssdMs)))
            Muted(stringResource(R.string.signals_corrections, w.correctedCount, w.beatCount))
        }
        is SignalRow.Position -> {
            val fix = row.fix
            Text(stringResource(R.string.signals_location, number(fix.latitude, 6), number(fix.longitude, 6), number(fix.horizontalAccuracyM, 1)))
            Text(stringResource(R.string.signals_pace, number(row.speed), Format.pace(row.pace)))
            Muted(stringResource(R.string.signals_heights, number(fix.altitudeMslM, 1), number(fix.ellipsoidAltitudeM, 1)))
            Muted(stringResource(qualityLabel(row.quality)))
        }
    }
}

private fun qualityLabel(quality: SignalQuality) = when (quality) {
    SignalQuality.ACCEPTED -> R.string.signals_used
    SignalQuality.INVALID -> R.string.signals_invalid
    SignalQuality.NO_CONTACT -> R.string.morning_no_contact
    SignalQuality.INACTIVE -> R.string.signals_inactive
    SignalQuality.REJECTED -> R.string.signals_rejected
    SignalQuality.INVALID_WINDOW -> R.string.signals_invalid_window
}

@Composable
private fun RawActions(
    d: SessionDetails, zone: ZoneId, inventory: RawInventory, vm: SignalViewModel, save: (SignalExport) -> Unit, onChanged: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    if (inventory.files.isEmpty() && !inventory.hasRr) {
        Muted(stringResource(R.string.signals_no_files))
        return
    }
    Muted(stringResource(R.string.signals_complete, Format.dateTime(d.endUtcMs, zone)))
    if (inventory.hasRr) {
        OutlinedButton(onClick = { save(SignalExport.Rr) }, enabled = !vm.busy) { Text(stringResource(R.string.signals_rr_csv)) }
    }
    var confirm by remember { mutableStateOf<RawSignalFile?>(null) }
    for (file in inventory.files) {
        val name = stringResource(channelLabel(file.channel))
        HorizontalDivider()
        Text(stringResource(R.string.signals_size, name, Format.bytes(file.bytes, locale)))
        if (d.rawStreams.none { it.channel == file.channel.key }) Muted(stringResource(R.string.signals_recovered))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { save(SignalExport.File(file)) }, enabled = !vm.busy) {
                Text(stringResource(R.string.signals_csv, name))
            }
            MetricHelp(if (file.channel == RawChannel.ECG) GlossaryMetric.ECG else GlossaryMetric.ACCELERATION)
        }
        TextButton(onClick = { confirm = file }, enabled = !vm.busy) {
            Text(stringResource(R.string.signals_remove, name), color = MaterialTheme.colorScheme.error)
        }
    }
    confirm?.let { file ->
        val name = stringResource(channelLabel(file.channel))
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(R.string.signals_confirm, name)) },
            text = {
                Text(
                    stringResource(R.string.signals_warning, name, Format.bytes(file.bytes, locale), Format.dateTime(d.session.startUtcMs, zone)),
                    Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { confirm = null; vm.remove(file, onChanged) }, enabled = !vm.busy) {
                    Text(stringResource(R.string.signals_remove_final), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun channelLabel(channel: RawChannel) =
    if (channel == RawChannel.ECG) R.string.signals_ecg else R.string.signals_acc
