package malteish.athlete.ui.health

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.*

@Composable
internal fun HealthToggle(text: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = change).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Checkbox(checked, null)
        Text(text)
    }
}

private val TransferKind.label get() = when (this) {
    TransferKind.DAY_TOTALS -> R.string.hc_kind_summary
    TransferKind.DIARY -> R.string.hc_kind_diary
    TransferKind.SCALE -> R.string.hc_kind_scale
}
private val FileStatus.name get() = if (origin == Origins.OPEN_SCALE) "openScale" else "Waistline"

@Composable
fun HealthFilesScreen(navigator: Navigator, vm: FilesViewModel = viewModel()) {
    val resources = LocalResources.current
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::inspect) }
    val current = vm.review
    val target = vm.export
    val active = vm.editing
    val nested = current != null || target != null || active != null
    LaunchedEffect(Unit) { if (!nested) vm.refresh() }
    BackHandler(enabled = nested) { if (!vm.busy) vm.clear() }
    val scroll = rememberScrollState()
    LaunchedEffect(current, target, active, vm.notice, vm.error) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (vm.notice != 0) Text(stringResource(vm.notice), color = if (vm.notice == R.string.hc_export_unverified)
            MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        when {
            current != null -> ReviewFile(current, vm)
            target != null -> ExportFile(target, vm)
            active != null -> EditFile(active, vm)
            else -> {
                SectionCard(stringResource(R.string.hc_files_pick)) {
                    Muted(stringResource(R.string.hc_file_choices))
                    MetricPicker(TransferKind.entries, vm.picking, { resources.getString(it.label) }) { vm.picking = it }
                    val valid = runCatching { ZoneId.of(vm.zone) }.isSuccess
                    OutlinedTextField(vm.zone, { vm.zone = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(stringResource(R.string.hc_zone)) }, isError = !valid)
                    Muted(stringResource(when (vm.picking) {
                        TransferKind.SCALE -> R.string.hc_scale_limit
                        TransferKind.DIARY -> R.string.hc_restore_detail
                        TransferKind.DAY_TOTALS -> R.string.hc_waist_limit
                    }))
                    Button(enabled = valid && !vm.busy, onClick = {
                        chooser.launch(arrayOf(vm.picking.mime, "application/octet-stream",
                            if (vm.picking == TransferKind.SCALE) "application/x-zip-compressed" else "text/*"))
                    }) { Text(stringResource(R.string.hc_files_pick)) }
                }
                for (file in vm.status) FileCard(file, vm)
                NavigationRow(stringResource(R.string.hc_sources), icon = R.drawable.ic_sliders) { navigator.push(Route.HealthSources) }
                NavigationRow(stringResource(R.string.hc_measurements_title), icon = R.drawable.ic_note) { navigator.push(Route.BodyMeasurements) }
            }
        }
        if (nested) TextButton(onClick = vm::clear, enabled = !vm.busy) { Text(stringResource(R.string.hc_cancel)) }
    }
}

@Composable
private fun ReviewFile(file: FileReview, vm: FilesViewModel) {
    var selected by rememberSaveable(file.fingerprint) { mutableStateOf(file.profiles.singleOrNull()?.id) }
    var replace by rememberSaveable(file.fingerprint) { mutableStateOf(false) }
    var activate by rememberSaveable(file.fingerprint) { mutableStateOf(true) }
    val full = file.kind != TransferKind.DAY_TOTALS
    val existing = file.previous != null
    SectionCard(stringResource(R.string.hc_preview)) {
        Text(stringResource(file.kind.label))
        Muted(file.zone.id)
        if (file.kind == TransferKind.SCALE) {
            Text(stringResource(R.string.hc_import_profile))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in file.profiles) ChoiceChip(selected == option.id, { selected = option.id },
                    { Text("${option.name} · ${option.id}") })
            }
        }
        file.profiles.firstOrNull { it.id == selected }?.let { profile ->
            Text(stringResource(R.string.hc_import_days, profile.count, profile.first?.toString() ?: "–", profile.last?.toString() ?: "–"))
            if (file.kind == TransferKind.SCALE) {
                Muted(stringResource(R.string.hc_import_photos, profile.photos, profile.goals, profile.inherited))
            } else {
                Muted(stringResource(R.string.hc_import_foods, file.counts[0], file.counts[1], file.counts[2], file.emptyDays))
                if (full) Muted(stringResource(R.string.hc_omitted, file.omitted))
                if (file.sensitive) Text(stringResource(R.string.hc_sensitive))
            }
        }
        if (full && existing) {
            Text(stringResource(R.string.hc_full_overwrite), color = MaterialTheme.colorScheme.error)
            HealthToggle(stringResource(R.string.hc_replace_ack), replace) { replace = it }
        } else if (existing) Muted(stringResource(R.string.hc_file_summary_warn))
        HealthToggle(stringResource(R.string.hc_activate), activate) { activate = it }
        Button(onClick = { selected?.let { vm.accept(file, it, activate) } },
            enabled = selected != null && (!full || !existing || replace) && !vm.busy) {
            Text(stringResource(R.string.hc_accept))
        }
    }
}


@Composable
private fun Coverage(file: FileStatus) {
    val end = file.lastDetail?.toString()
    Text(stringResource(R.string.hc_coverage_data, file.latestMeasurement ?: "–", file.last ?: "–", end ?: "–"))
    if (file.detailsAt != null) {
        Muted(stringResource(R.string.hc_snapshot_info, Format.dateTime(file.detailsAt), file.entries, file.zones ?: "–"))
        if (file.newer > 0) Text(stringResource(R.string.hc_newer, file.newer))
        if (file.latestMeasurement != null && (end == null || file.latestMeasurement > end)) {
            Text(stringResource(R.string.hc_details_gap), color = MaterialTheme.colorScheme.error)
        }
    } else Muted(stringResource(R.string.hc_no_details))
}

@Composable
private fun FileCard(file: FileStatus, vm: FilesViewModel) {
    var erase by rememberSaveable { mutableStateOf(false) }
    SectionCard(file.name) {
        file.profile?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        Coverage(file)
        if (file.detailsAt != null) {
            OutlinedButton(onClick = { vm.clear(); vm.export = file }, enabled = !vm.busy) {
                Text(stringResource(R.string.hc_file_return, file.name))
            }
            if (file.newer > 0) Muted(stringResource(R.string.hc_refresh_first))
            else TextButton(onClick = { vm.edit(file) }, enabled = !vm.busy) { Text(stringResource(R.string.hc_file_edit)) }
        }
        if (file.version != null) TextButton(onClick = { erase = true }, enabled = !vm.busy) {
            Text(stringResource(R.string.hc_file_erase), color = MaterialTheme.colorScheme.error)
        }
    }
    if (erase) AlertDialog(
        onDismissRequest = { erase = false }, title = { Text(file.name) },
        text = { Text(stringResource(R.string.hc_remove_check)) },
        confirmButton = { TextButton(onClick = { erase = false; vm.erase(file) }) { Text(stringResource(R.string.hc_delete)) } },
        dismissButton = { TextButton(onClick = { erase = false }) { Text(stringResource(R.string.hc_cancel)) } },
    )
}

@Composable
private fun ExportFile(file: FileStatus, vm: FilesViewModel) {
    val scale = file.origin == Origins.OPEN_SCALE
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(
        if (scale) TransferKind.SCALE.mime else TransferKind.DIARY.mime,
    )) { uri -> uri?.let(vm::write) }
    SectionCard(stringResource(R.string.hc_file_return, file.name)) {
        Coverage(file)
        Text(stringResource(R.string.hc_return_warning))
        if (scale) {
            Text(stringResource(R.string.hc_return_scale, file.profile ?: "–"), color = MaterialTheme.colorScheme.error)
            if (file.trials > 0) {
                HealthToggle(stringResource(R.string.hc_include_own, file.trials), vm.includeOwn) { vm.includeOwn = it }
                if (vm.includeOwn) Muted(stringResource(R.string.hc_return_attempts))
            }
        } else Muted(stringResource(R.string.hc_return_waist))
        Button(enabled = !vm.busy, onClick = {
            chooser.launch(if (scale) "openScale.zip" else "waistline_export.json")
        }) { Text(stringResource(R.string.hc_save_as)) }
    }
}
