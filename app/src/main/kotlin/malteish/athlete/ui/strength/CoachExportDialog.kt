package malteish.athlete.ui.strength

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import malteish.athlete.R
import kotlinx.coroutines.launch
import malteish.athlete.plan.MOVEMENTS
import malteish.athlete.ui.LocalActivityTypes
import malteish.athlete.ui.movementTitle
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.hasUpperBodyFocus
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.ListControls
import malteish.athlete.ui.ListOrder
import malteish.athlete.ui.Muted
import malteish.athlete.ui.searchTerms

@Composable
private fun DateBound(label: String, date: LocalDate, modifier: Modifier, change: (LocalDate) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    if (open) DisposableEffect(context, date) {
        val picker = DatePickerDialog(context, { _, y, m, d -> change(LocalDate.of(y, m + 1, d)) },
            date.year, date.monthValue - 1, date.dayOfMonth)
        picker.setOnDismissListener { open = false }
        picker.show()
        onDispose { picker.dismiss() }
    }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Text(label + "\n" + date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)))
    }
}

@Composable
internal fun CoachExportDialog(vm: StrengthViewModel, data: StrengthData, close: () -> Unit) {
    val lang = catalogueLanguage()
    val catalogue = remember(data.exercises) { vm.catalogue(data) }
    var from by rememberSaveable { mutableStateOf(LocalDate.now().minusMonths(5).withDayOfMonth(1)) }
    var end by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val dates by produceState<malteish.athlete.data.CoachDates?>(null, vm) { value = vm.coachDates() }
    var profiles by remember { mutableStateOf(vm.coachProfiles()) }
    var previous by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var profile by rememberSaveable(stateSaver = Saver(save = { it.encode() }, restore = CoachProfile::decode)) {
        mutableStateOf(CoachProfile())
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var preview by vm.coachPreview
    var busy by vm.coachBusy
    var written by vm.coachWritten
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val report = preview
    fun clearPreview() {
        preview?.discard()
        preview = null
    }
    fun select(key: String?) {
        previous = key
        name = key.orEmpty()
        profile = profiles[key] ?: CoachProfile()
        written = null
    }
    fun back() {
        when {
            busy -> return
            picking -> picking = false
            report != null && written != true -> { clearPreview(); written = null }
            else -> { clearPreview(); written = null; close() }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(if (report?.zipped == true) "application/zip" else "text/csv")) { uri ->
        if (uri != null && report != null) {
            busy = true
            vm.exportCoach(uri, report) { written = it; busy = false }
        }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.coach_remove, previous.orEmpty())) },
        confirmButton = {
            TextButton(onClick = {
                vm.storeProfile(previous, "", null)
                profiles = vm.coachProfiles()
                select(null)
                deleting = false
            }) { Text(stringResource(R.string.coach_delete)) }
        },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.coach_title), Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleLarge)
                when {
                    busy -> Column(Modifier.weight(1f)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.coach_working))
                    }
                    picking -> CoachPicker(Modifier.weight(1f), catalogue.all, lang, profile) { profile = profile.copy(selected = it) }
                    report != null -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Text(name.trim().ifEmpty { stringResource(R.string.coach_title) }, style = MaterialTheme.typography.titleMedium)
                            Text("$from – $end")
                            Text(stringResource(if (profile.weekly) R.string.coach_weekly_hint else profile.time.hint))
                            if (!profile.weekly) {
                                Text(stringResource(R.string.coach_included), style = MaterialTheme.typography.titleMedium)
                                Text(if (profile.all) stringResource(R.string.coach_every) else stringResource(R.string.coach_choose, profile.selected.size))
                                profile.fields.forEach { Text(stringResource(it.label)) }
                                Muted(stringResource(R.string.coach_privacy))
                            }
                            Text(stringResource(R.string.coach_files), style = MaterialTheme.typography.titleMedium)
                            if (report.counts.isEmpty()) Text(stringResource(R.string.coach_empty))
                        }
                        if (report.labels.any { " → " in it }) item { Muted(stringResource(R.string.coach_aliases)) }
                        items(report.labels.toList()) { Text(it) }
                        items(report.counts.toList()) { (file, rows) -> Text(stringResource(R.string.coach_rows, file, rows)) }
                    }
                    else -> LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            CoachPersonalButton()
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChoiceChip(previous == null, { select(null) }, { Text(stringResource(R.string.coach_new)) })
                                profiles.keys.forEach { key -> ChoiceChip(previous == key, { select(key) }, { Text(key) }) }
                            }
                            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text(stringResource(R.string.coach_name)) })
                            val duplicate = name.trim() != previous && name.trim() in profiles
                            val changed = previous != name.trim() || profiles[previous] != profile
                            if (duplicate) Text(stringResource(R.string.coach_duplicate), color = MaterialTheme.colorScheme.error)
                            else if (changed && (previous != null || name.isNotBlank())) Muted(stringResource(R.string.coach_unsaved))
                            FlowRow {
                                TextButton(enabled = name.isNotBlank() && !duplicate && changed, onClick = {
                                    vm.storeProfile(previous, name.trim(), profile)
                                    profiles = vm.coachProfiles()
                                    select(name.trim())
                                }) { Text(stringResource(if (changed) R.string.coach_store else R.string.coach_saved)) }
                                if (previous != null) TextButton(onClick = { deleting = true }) { Text(stringResource(R.string.coach_delete)) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DateBound(stringResource(R.string.coach_from), from, Modifier.weight(1f)) { from = it }
                                DateBound(stringResource(R.string.coach_to), end, Modifier.weight(1f)) { end = it }
                            }
                            val first = dates?.firstDay
                            val last = dates?.lastDay
                            if (first != null && last != null) {
                                OutlinedButton(onClick = {
                                    from = LocalDate.parse(first)
                                    end = LocalDate.parse(last)
                                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.coach_all_dates)) }
                            } else if (dates != null) Muted(stringResource(R.string.coach_no_dates))
                            if (end < from) Text(stringResource(R.string.coach_range), color = MaterialTheme.colorScheme.error)
                            FlowRow {
                                TextButton(onClick = { profile = CoachProfile.full }) { Text(stringResource(R.string.coach_full)) }
                                TextButton(onClick = { profile = CoachProfile() }) { Text(stringResource(R.string.coach_reset)) }
                            }
                            Toggle(stringResource(R.string.coach_weekly), profile.weekly) {
                                val keys = if (it) profile.selected.intersect(catalogue.refs.toSet()) else profile.selected
                                profile = profile.copy(weekly = it, selected = keys, fields = emptySet(), time = CoachTime.WEEK)
                            }
                            if (profile.weekly) Muted(stringResource(R.string.coach_weekly_hint))
                            Toggle(stringResource(if (profile.weekly) R.string.coach_all_strength else R.string.coach_every), profile.all) {
                                profile = profile.copy(all = it, selected = emptySet())
                            }
                            if (!profile.all) OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.coach_choose, profile.selected.size))
                            }
                        }
                        if (!profile.weekly) {
                            item {
                                Text(stringResource(R.string.coach_timing), style = MaterialTheme.typography.titleMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CoachTime.entries.forEach { time ->
                                        ChoiceChip(profile.time == time, { profile = profile.copy(time = time) }, { Text(stringResource(time.label)) })
                                    }
                                }
                                Muted(stringResource(profile.time.hint))
                                Text(stringResource(R.string.coach_extras), style = MaterialTheme.typography.titleMedium)
                                Muted(stringResource(R.string.coach_birth_warning))
                                Muted(stringResource(R.string.coach_scope))
                            }
                            items(Share.entries) { field ->
                                Toggle(stringResource(field.label), field in profile.fields) {
                                    profile = profile.copy(fields = if (it) profile.fields + field else profile.fields - field)
                                }
                            }
                            item { Muted(stringResource(R.string.coach_privacy)) }
                        }
                    }
                }
                HorizontalDivider()
                written?.let { Text(stringResource(if (it) R.string.strength_export_done else R.string.strength_export_failed)) }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = ::back, enabled = !busy) {
                        Text(stringResource(when {
                            picking || written == true -> R.string.coach_done
                            report != null -> R.string.coach_back
                            else -> R.string.action_cancel
                        }))
                    }
                    if (!picking && report == null) Button(enabled = !busy && end >= from, onClick = {
                        busy = true
                        written = null
                        scope.launch {
                            try {
                                preview = vm.prepareCoach(data, from, end, profile, lang)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                written = false
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text(stringResource(R.string.coach_review)) }
                    else if (report != null && written != true) Button(
                        onClick = { save.launch(if (report.zipped) "athlete-coach.zip" else "athlete-coach.csv") },
                        enabled = !busy && report.counts.isNotEmpty(),
                    ) { Text(stringResource(if (report.zipped) R.string.coach_zip else R.string.coach_save)) }
                }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null)
        Text(label, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun CoachPicker(
    modifier: Modifier, exercises: List<malteish.athlete.strength.Exercise>, lang: String,
    profile: CoachProfile, select: (Set<String>) -> Unit,
) {
    var upper by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(ListOrder.AZ) }
    val movements = if (profile.weekly) emptyList() else (MOVEMENTS + LocalActivityTypes.current.keys).distinct().map {
        Choice(it, movementTitle(it))
    }
    val options = remember(exercises, movements, query, lang, upper) {
        val terms = searchTerms(query)
        (exercises.map { Choice(it.ref, it.name(lang), it) } + movements).distinctBy { it.key }
            .filter { (!upper || it.exercise?.hasUpperBodyFocus() == true) && it.matches(terms) }
    }
    val groups = choiceGroups(options, order)
    val visible = remember(options, lang, order, groups) { orderedChoices(options, lang, order, groups) }
    LazyColumn(modifier) {
        item {
            ListControls(query, { query = it }, order, exerciseOrders) { order = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip(!upper, { upper = false }, { Text(stringResource(R.string.category_all)) })
                ChoiceChip(upper, { upper = true }, { Text(stringResource(R.string.coach_upper)) })
            }
            if (upper) Muted(stringResource(R.string.coach_upper_hint))
            FlowRow {
                TextButton(onClick = { select(profile.selected + visible.map { it.key }) }, enabled = visible.isNotEmpty()) {
                    Text(stringResource(R.string.coach_all))
                }
                TextButton(onClick = { select(emptySet()) }, enabled = profile.selected.isNotEmpty()) {
                    Text(stringResource(R.string.coach_clear))
                }
            }
        }
        if (visible.isEmpty()) item { Muted(stringResource(R.string.list_order_none)) }
        items(visible, key = { it.key }) { choice ->
            Toggle(listOfNotNull(choice.name, groups[choice.key]).joinToString(" · "), choice.key in profile.selected) {
                select(if (it) profile.selected + choice.key else profile.selected - choice.key)
            }
        }
    }
}
