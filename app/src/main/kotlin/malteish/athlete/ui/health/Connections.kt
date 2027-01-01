package malteish.athlete.ui.health

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.health.connect.HealthConnectManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.HealthPrivacyActivity
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.*
import malteish.athlete.ui.plan.DateField

internal val Area.label: Int get() = when (this) {
    Area.WEIGHT -> R.string.hc_weight
    Area.FAT -> R.string.hc_fat
    Area.WATER -> R.string.hc_water
    Area.LEAN -> R.string.hc_lean
    Area.BONE -> R.string.hc_bone
    Area.BMR -> R.string.hc_bmr
    Area.NUTRITION -> R.string.hc_nutrition
    Area.CUSTOM -> R.string.hc_custom
}

internal fun Context.sourceName(origin: String?): String = when (origin) {
    null, Origins.OFF -> getString(R.string.hc_no_source)
    Origins.SCALE -> "openScale sync"
    Origins.SCALE_OSS -> "openScale sync (OSS)"
    Origins.WAISTLINE_SYNC -> "Waistline Sync"
    Origins.CONNECTOR -> getString(R.string.hc_manual_connector)
    "com.maltekeil.trainlibre" -> "Train Libre MK"
    "com.rfivesix.trainlibre" -> "Train Libre"
    Origins.OPEN_SCALE -> getString(R.string.hc_scale_file)
    Origins.WAISTLINE -> getString(R.string.hc_waist_file)
    Origins.LOCAL -> getString(R.string.hc_manual)
    else -> origin
}

private fun Context.installed(id: String) = runCatching {
    packageManager.getApplicationInfo(id, PackageManager.ApplicationInfoFlags.of(0))
}.isSuccess

@Composable
internal fun PermissionSettings() {
    val context = LocalContext.current
    var manual by remember { mutableStateOf(false) }
    TextButton(onClick = {
        val intent = Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS)
            .putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
        manual = runCatching { context.startActivity(intent) }.isFailure
    }) { Text(stringResource(R.string.hc_settings)) }
    if (manual) Muted(stringResource(R.string.hc_settings_missing))
}

@Composable
private fun AllHealthAccess(vm: HealthViewModel, sources: List<Source>) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val supported = remember {
        healthPermissions.filter { runCatching { context.packageManager.getPermissionInfo(it, 0) }.isSuccess }
    }
    val installed = remember {
        setOf(Origins.WAISTLINE_SYNC, Origins.SCALE, Origins.SCALE_OSS).filterTo(mutableSetOf()) { context.installed(it) }
    }
    val defaults = suggestedSources(sources, installed, ZoneId.systemDefault())
    var missing by remember { mutableStateOf(supported.filterNot(vm.reader::granted)) }
    var running by rememberSaveable { mutableStateOf(false) }
    var result by remember { mutableStateOf<HistoryResult?>(null) }
    var failed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        missing = supported.filterNot(vm.reader::granted)
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        missing = supported.filterNot(vm.reader::granted)
        vm.refresh.value++
        running = true
    }
    LaunchedEffect(running, lifecycle) {
        if (!running) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!running) return@repeatOnLifecycle
            try {
                result = vm.importHistory(defaults)
                failed = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            }
            missing = supported.filterNot(vm.reader::granted)
            running = false
        }
    }
    SectionCard(stringResource(R.string.hc_bulk_title)) {
        Muted(stringResource(R.string.hc_bulk_hint))
        if (defaults.isNotEmpty()) Muted(stringResource(R.string.hc_bulk_defaults,
            defaults.map { context.sourceName(it.origin) }.distinct().joinToString()))
        Button(enabled = !running, onClick = {
            failed = false
            result = null
            val needed = supported.filterNot(vm.reader::granted)
            if (needed.isEmpty()) running = true else request.launch(needed.toTypedArray())
        }) {
            Text(stringResource(if (missing.isEmpty()) R.string.hc_bulk_refresh else R.string.hc_bulk_allow))
        }
        if (running) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Muted(stringResource(R.string.hc_bulk_running))
        }
        result?.let { totals ->
            Muted(stringResource(R.string.hc_bulk_summary, totals.foodDays, totals.bodyDays, totals.stepDays))
            if (totals.failures > 0) Text(stringResource(R.string.hc_bulk_failed), color = MaterialTheme.colorScheme.error)
        }
        if (failed) Text(stringResource(R.string.hc_bulk_failed), color = MaterialTheme.colorScheme.error)
        if (HISTORY !in supported || (result != null && HISTORY in missing)) Muted(stringResource(R.string.hc_history_hint))
        if (result != null && missing.isNotEmpty()) {
            Muted(stringResource(R.string.hc_bulk_partial, missing.size))
            PermissionSettings()
        }
    }
}

@Composable
internal fun HistoryAccess(vm: HealthViewModel) {
    val context = LocalContext.current
    if (!vm.reader.available()) return
    val known = remember { runCatching { context.packageManager.getPermissionInfo(HISTORY, 0) }.isSuccess }
    var granted by remember { mutableStateOf(vm.reader.granted(HISTORY)) }
    var refused by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        granted = vm.reader.granted(HISTORY)
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        refused = !allowed
        if (allowed) vm.refresh.value++
    }
    if (granted) Muted(stringResource(R.string.hc_history_allowed))
    else {
        Muted(stringResource(R.string.hc_history_hint))
        if (known) OutlinedButton(onClick = { request.launch(HISTORY) }) { Text(stringResource(R.string.hc_history)) }
        if (refused) PermissionSettings()
    }
}

@Composable
internal fun EnergyChoice(vm: HealthViewModel) {
    val kcal by vm.kcal.collectAsStateWithLifecycle()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (useKcal in listOf(false, true)) ChoiceChip(kcal == useKcal, { vm.energyUnit(useKcal) },
            { Text(if (useKcal) "kcal" else "kJ") })
    }
}

@Composable
fun ConnectionsScreen(navigator: Navigator, vm: HealthViewModel = viewModel()) {
    val context = LocalContext.current
    val loaded by vm.sources.collectAsStateWithLifecycle()
    val sources = loaded ?: return
    val failed by vm.failed.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (vm.reader.available()) AllHealthAccess(vm, sources)
        NavigationRow(stringResource(R.string.hc_steps), icon = R.drawable.ic_trend) { navigator.push(Route.Steps) }
        Muted(stringResource(R.string.hc_sources_intro))
        if (failed) Text(stringResource(R.string.hc_failed_save), color = MaterialTheme.colorScheme.error)
        if (!vm.reader.available()) Muted(stringResource(R.string.hc_no_service))
        for (area in Area.entries) {
            val current = sources.at(area, LocalDate.now())
            Disclosure(stringResource(area.label), summary = context.sourceName(current?.origin), icon = R.drawable.ic_sliders) {
                SourceEditor(vm, area, sources)
            }
        }
        SectionCard(stringResource(R.string.hc_energy_unit)) { EnergyChoice(vm) }
        SectionCard(stringResource(R.string.hc_history)) { HistoryAccess(vm) }
        NavigationRow(stringResource(R.string.hc_pick_data), icon = R.drawable.ic_note) { navigator.push(Route.HealthFiles) }
        PermissionSettings()
        TextButton(onClick = { context.startActivity(Intent(context, HealthPrivacyActivity::class.java)) }) {
            Text(stringResource(R.string.hc_help))
        }
    }
}

@Composable
internal fun SourceEditor(vm: HealthViewModel, area: Area, sources: List<Source>) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val current = sources.at(area, today)
    val existing = current?.origin?.takeIf(String::isNotEmpty)
    val options = remember(area) {
        if (area == Area.CUSTOM) listOf(Origins.LOCAL, Origins.OPEN_SCALE, Origins.WAISTLINE)
        else if (area.body) listOf(Origins.SCALE, Origins.SCALE_OSS).sortedByDescending { context.installed(it) }
        else listOf(Origins.WAISTLINE_SYNC, Origins.CONNECTOR, "com.maltekeil.trainlibre", "com.rfivesix.trainlibre")
            .sortedByDescending { context.installed(it) }
    }
    val files = when (area) {
        Area.NUTRITION -> listOf(Origins.WAISTLINE)
        Area.WEIGHT, Area.FAT -> listOf(Origins.OPEN_SCALE, Origins.WAISTLINE, Origins.LOCAL)
        else -> listOf(Origins.OPEN_SCALE, Origins.LOCAL)
    }
    var origin by rememberSaveable(area, current?.origin) { mutableStateOf(existing ?: options.first()) }
    var other by rememberSaveable(area, current?.origin) { mutableStateOf(origin !in options + files) }
    var sinceText by rememberSaveable(area, current?.since) { mutableStateOf(today.toString()) }
    var all by rememberSaveable(area, current?.origin) { mutableStateOf(current == null) }
    // Days are cut in the device's zone; a source set up with another one keeps it.
    val zone = current?.zone ?: ZoneId.systemDefault()
    val since = if (all) BEGINNING else runCatching { LocalDate.parse(sinceText) }.getOrNull()
    val valid = if (area == Area.CUSTOM) origin in options else !other || Origins.healthConnect(origin)
    val source = if (valid && since != null && since in BEGINNING..today) Source(area, since, origin, zone) else null
    var confirm by rememberSaveable { mutableStateOf(false) }
    var disconnect by rememberSaveable { mutableStateOf(false) }
    var erase by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<List<String>?>(null) }
    fun hasPermission() = area == Area.CUSTOM || vm.reader.granted(area.permission)
    var granted by remember(area) { mutableStateOf(hasPermission()) }
    LifecycleResumeEffect(area) {
        granted = hasPermission()
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        denied = !allowed
        if (allowed) pending?.let { vm.connect(Source(area, LocalDate.parse(it[0]), it[1], ZoneId.of(it[2]))) }
        pending = null
        vm.refresh.value++
    }
    fun apply(selected: Source) {
        confirm = false
        if (Origins.healthConnect(selected.origin) && !vm.reader.granted(area.permission)) {
            pending = listOf(selected.since.toString(), selected.origin, selected.zone.id)
            request.launch(area.permission)
        } else {
            vm.connect(selected)
            vm.refresh.value++
        }
    }
    Muted(stringResource(when (area) {
        Area.CUSTOM -> R.string.hc_custom_hint
        Area.NUTRITION -> R.string.hc_nutri_source_hint
        else -> R.string.hc_scale_hint
    }))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { id ->
            ChoiceChip(!other && origin == id, { origin = id; other = false }, { Text(context.sourceName(id)) })
        }
    }
    if (area == Area.NUTRITION && !other && origin == Origins.WAISTLINE_SYNC) {
        Muted(stringResource(R.string.hc_waist_sync))
    }
    if (area != Area.CUSTOM) Disclosure(stringResource(R.string.hc_advanced), summary = if (other || origin in files) context.sourceName(origin) else null,
        initiallyExpanded = other || origin in files) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (file in files) ChoiceChip(!other && origin == file, { other = false; origin = file },
                { Text(context.sourceName(file)) })
            ChoiceChip(other, { if (!other) origin = ""; other = true }, { Text(stringResource(R.string.hc_other)) })
        }
        if (other) OutlinedTextField(origin, { origin = it.trim() }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.hc_package)) }, singleLine = true,
            isError = !valid, supportingText = { if (!valid) Text(stringResource(R.string.hc_package_error)) })
    }
    Disclosure(stringResource(R.string.hc_more), summary = (if (all) stringResource(R.string.hc_first)
        else stringResource(R.string.hc_on_date, sinceText))) {
        ChoiceChip(all, { all = !all }, { Text(stringResource(R.string.hc_first)) })
        if (!all) DateField(stringResource(R.string.hc_change_date), sinceText, { sinceText = it })
    }
    if (Origins.healthConnect(origin) && !vm.reader.available()) Muted(stringResource(R.string.hc_no_service))
    val asking = Origins.healthConnect(origin) && !granted
    if (denied || (existing == origin && asking)) {
        Text(stringResource(R.string.hc_denied), color = MaterialTheme.colorScheme.error)
        PermissionSettings()
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = source != null && (!Origins.healthConnect(origin) || vm.reader.available()),
            onClick = {
                if (existing == origin && zone == current.zone && asking) apply(checkNotNull(current))
                else if (current != null) confirm = true else apply(checkNotNull(source))
            }) {
            Text(when {
                existing == origin && asking -> stringResource(R.string.hc_permission)
                current != null -> stringResource(R.string.hc_change)
                else -> stringResource(R.string.hc_connect, stringResource(area.label))
            })
        }
        if (existing != null) TextButton(onClick = { disconnect = true; erase = false }) { Text(stringResource(R.string.hc_disconnect)) }
    }
    if (sources.any { it.area == area }) Disclosure(stringResource(R.string.hc_source_history)) {
        for (rule in sources.filter { it.area == area }.sortedByDescending { it.since }) {
            Text(context.sourceName(rule.origin))
            Muted((if (rule.since == BEGINNING) stringResource(R.string.hc_first) else rule.since.toString()))
        }
    }
    if (confirm && source != null) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.hc_change)) },
        text = { Text(stringResource(R.string.hc_switch_notice, if (all) stringResource(R.string.hc_all_time)
            else source.since.toString(), context.sourceName(origin))) },
        confirmButton = { TextButton(onClick = { apply(source) }) { Text(stringResource(R.string.hc_apply)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.hc_cancel)) } },
    )
    if (disconnect && existing != null) AlertDialog(
        onDismissRequest = { disconnect = false },
        title = { Text(stringResource(R.string.hc_disconnect)) },
        text = {
            Column {
                Text(stringResource(R.string.hc_disconnect_body, context.sourceName(existing)))
                if (Origins.healthConnect(existing)) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(erase, { erase = it })
                    Text(stringResource(R.string.hc_remove))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                disconnect = false
                vm.connect(Source(area, today, Origins.OFF, current.zone), existing.takeIf { erase })
            }) { Text(stringResource(R.string.hc_disconnect)) }
        },
        dismissButton = { TextButton(onClick = { disconnect = false }) { Text(stringResource(R.string.hc_cancel)) } },
    )
}


@Composable
internal fun ReadAgain(vm: HealthViewModel, area: Area) {
    var denied by rememberSaveable(area) { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
        if (allowed) vm.refresh.value++
    }
    Column {
        Text(stringResource(R.string.hc_denied), color = MaterialTheme.colorScheme.error)
        if (denied) PermissionSettings()
        else TextButton(onClick = { request.launch(area.permission) }) { Text(stringResource(R.string.hc_permission)) }
    }
}
