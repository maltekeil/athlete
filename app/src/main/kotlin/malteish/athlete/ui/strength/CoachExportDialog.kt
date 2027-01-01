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
import malteish.athlete.strength.CoachPeriod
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
    var daily by rememberSaveable { mutableStateOf(false) }
    var upper by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(ListOrder.AZ) }
    var selected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var review by rememberSaveable { mutableStateOf(false) }
    var written by remember { mutableStateOf<Boolean?>(null) }
    var saving by remember { mutableStateOf(false) }
    val period = remember(data.workouts, from, end) { CoachPeriod(data.workouts, from, end) }
    val choices = remember(period, catalogue, lang, upper, query) {
        val terms = searchTerms(query)
        period.references.map { ref -> Choice(ref, catalogue[ref]?.name(lang) ?: ref, catalogue[ref]) }
            .filter { (!upper || it.exercise?.hasUpperBodyFocus() == true) && it.matches(terms) }
    }
    val groups = choiceGroups(choices, order)
    val visible = remember(choices, lang, order, groups) { orderedChoices(choices, lang, order, groups) }
    val valid = remember(period, selected) { selected.intersect(period.references.toSet()) }
    val report = remember(review, period, catalogue, valid, daily, lang) {
        if (review) period.report(catalogue, valid, daily, lang) else null
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null && report != null && report.setCount > 0) {
            saving = true
            vm.exportCoach(uri, report) { written = it; saving = false }
        }
    }
    val list = rememberLazyListState()
    fun back() {
        if (saving) return
        if (review && written != true) { review = false; written = null } else close()
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.coach_title), Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleLarge)
                if (report == null) {
                    LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DateBound(stringResource(R.string.coach_from), from, Modifier.weight(1f)) { from = it; selected = emptyList() }
                                DateBound(stringResource(R.string.coach_to), end, Modifier.weight(1f)) { end = it; selected = emptyList() }
                            }
                        }
                        if (end < from) item { Text(stringResource(R.string.coach_range), color = MaterialTheme.colorScheme.error) }
                        else if (period.references.isEmpty()) item { Muted(stringResource(R.string.coach_empty)) }
                        else {
                            item {
                                Text(stringResource(R.string.coach_timing), style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ChoiceChip(!daily, { daily = false }, { Text(stringResource(R.string.coach_weeks)) })
                                    ChoiceChip(daily, { daily = true }, { Text(stringResource(R.string.coach_days)) })
                                }
                                Muted(stringResource(if (daily) R.string.coach_day_hint else R.string.coach_week_hint))
                            }
                            item {
                                ListControls(query, { query = it }, order, exerciseOrders) { order = it }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ChoiceChip(!upper, { upper = false }, { Text(stringResource(R.string.category_all)) })
                                    ChoiceChip(upper, { upper = true }, { Text(stringResource(R.string.coach_upper)) })
                                }
                                if (upper) Muted(stringResource(R.string.coach_upper_hint))
                                FlowRow {
                                    TextButton(onClick = { selected = (selected + visible.map { it.key }).distinct() }, enabled = visible.isNotEmpty()) {
                                        Text(stringResource(R.string.coach_all))
                                    }
                                    TextButton(onClick = { selected = emptyList() }, enabled = selected.isNotEmpty()) {
                                        Text(stringResource(R.string.coach_clear))
                                    }
                                }
                            }
                            if (visible.isEmpty()) item { Muted(stringResource(R.string.list_order_none)) }
                            items(visible, key = { it.key }) { choice ->
                                val checked = choice.key in valid
                                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(checked, role = Role.Checkbox) {
                                    selected = if (it) selected + choice.key else selected - choice.key
                                }, verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked, null)
                                    Column(Modifier.padding(start = 12.dp)) {
                                        Text(choice.name)
                                        groups[choice.key]?.let { Muted(it) }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { Text(stringResource(R.string.coach_summary, report.names.size, report.sessionCount, report.setCount)) }
                        item { Text(stringResource(if (daily) R.string.coach_day_hint else R.string.coach_week_hint)) }
                        item { Muted(stringResource(R.string.coach_privacy)) }
                        item { Muted(stringResource(R.string.coach_fields)) }
                        val labels = report.names.map { (ref, exported) ->
                            val local = catalogue[ref]?.name(lang) ?: ref
                            if (local == exported) exported else "$local → $exported"
                        }
                        if (labels.any { " → " in it }) item { Muted(stringResource(R.string.coach_aliases)) }
                        items(labels) { Text(it) }
                    }
                }
                HorizontalDivider()
                written?.let { Text(stringResource(if (it) R.string.strength_export_done else R.string.strength_export_failed)) }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = ::back, enabled = !saving) {
                        Text(stringResource(if (written == true) R.string.coach_done else if (review) R.string.coach_back else R.string.action_cancel))
                    }
                    if (!review) Button(onClick = { review = true }, enabled = valid.isNotEmpty()) {
                        Text(stringResource(R.string.coach_review, valid.size))
                    } else if (written != true) Button(
                        onClick = { save.launch("athlete-coach.csv") }, enabled = !saving && report != null && report.setCount > 0,
                    ) { Text(stringResource(R.string.coach_save)) }
                }
            }
        }
    }
}
