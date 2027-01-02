package malteish.athlete.ui.plan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import malteish.athlete.R
import malteish.athlete.plan.ComparisonLine
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.PlanData
import malteish.athlete.plan.Session
import malteish.athlete.plan.Step
import malteish.athlete.plan.StepType
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.Announcer
import malteish.athlete.recording.Movement
import malteish.athlete.strength.formatMilli
import malteish.athlete.strength.isAddedLoad
import malteish.athlete.ui.Muted
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.rememberKeepAboveKeyboard

@Composable
fun movementName(code: String?): String =
    stringResource(Announcer.movementLabel(Movement.ofCode(code ?: "other") ?: Movement.OTHER))

/** "4 × (90 s Laufen, 120 s Gehen)" and similar, in words. */
@Composable
fun stepsDescription(steps: List<Step>): String {
    val names = Movement.entries.associate { it.code to stringResource(Announcer.movementLabel(it)) }
    val zone = stringResource(R.string.iv2_zone)
    return describeSteps(steps, zone) { code -> names[code ?: "other"] ?: names.getValue("other") }
}

private fun describeSteps(steps: List<Step>, zone: String, name: (String?) -> String): String = steps.joinToString(", ") { s ->
    when (s.type) {
        StepType.INTERVAL -> {
            val length = s.distanceMeters?.let { "$it m" } ?: durationText(s.durationSeconds ?: 0)
            val target = s.targetZone?.let { " · $zone $it" }
                ?: s.paceSecondsPerKm?.let { " · ${malteish.athlete.ui.Format.pace(it.toDouble())} min/km" }.orEmpty()
            "$length ${name(s.movement)}$target"
        }
        StepType.REPEAT -> "${s.count ?: 1} × (${describeSteps(s.steps, zone, name)})"
    }
}

fun durationText(seconds: Int): String = when {
    seconds % 60 == 0 && seconds >= 60 -> "${seconds / 60} min"
    seconds > 60 -> "${seconds / 60} min ${seconds % 60} s"
    else -> "$seconds s"
}

/** "3 × 5 · 60 kg" for a set specification, "3 × 30 s · +10 kg" with [added] weight. */
fun setSpecText(sets: Int, reps: Int?, durationSeconds: Int?, distanceMeters: Int?, load: Double?, unit: String?, added: Boolean = false): String = buildList {
    add("$sets × " + listOfNotNull(reps?.toString(), durationSeconds?.let(::durationText), distanceMeters?.let { "$it m" }).joinToString(" "))
    if (load != null) add((if (added && load > 0) "+" else "") + formatMilli(Math.round(load * 1000)) + " " + unit.orEmpty())
}.joinToString(" · ")

internal fun PlanData.addedLoad(exercise: String): Boolean = catalog.exercise(exercise)?.profile?.let(::isAddedLoad) == true

@Composable
fun sessionContent(session: Session, data: PlanData): String = when {
    session.steps.isNotEmpty() -> stepsDescription(session.steps)
    session.sets.isNotEmpty() -> session.sets.joinToString("; ") { s ->
        data.exerciseName(s.exercise) + " " + setSpecText(s.sets, s.reps, s.durationSeconds, s.distanceMeters, s.load?.value, s.load?.unit, data.addedLoad(s.exercise))
    }
    else -> ""
}

fun dateText(date: LocalDate): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)
fun dateText(text: String): String = runCatching { dateText(LocalDate.parse(text)) }.getOrDefault(text)

/** A planned/actual value for display, with its unit and a plus for [added] weight. */
@Composable
fun comparisonValue(line: ComparisonLine, value: Double?, added: Boolean = false): String =
    comparisonValue(line, value, added, LocalConfiguration.current.locales[0])

internal fun comparisonValue(line: ComparisonLine, value: Double?, added: Boolean, locale: Locale): String {
    if (value == null) return "–"
    val text = TableCsv.number(value, when (line.unit) { "m" -> 0; "sets", "reps", "trainings" -> 1; else -> 2 }).orEmpty()
        .replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
    return when (line.unit) {
        "s" -> durationText(Math.round(value).toInt())
        "sets", "reps", "trainings" -> text
        else -> (if (added && value > 0) "+" else "") + text + " " + line.unit
    }
}

/** Date chooser (spec 6: moving by date selection). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDay() * DAY_MS)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / DAY_MS)) } }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) { DatePicker(state) }
}

private const val DAY_MS = 86_400_000L

/** A date as text field (yyyy-MM-dd) with a picker button; [value] is the text, valid or not. */
@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit, optional: Boolean = false) {
    var picking by remember { mutableStateOf(false) }
    val parsed = runCatching { LocalDate.parse(value.trim()) }.getOrNull()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value, onChange, label = { Text(label) }, singleLine = true,
            isError = parsed == null && !(optional && value.isBlank()),
            supportingText = { Text(stringResource(R.string.plan_date_format)) },
            modifier = Modifier.weight(1f).then(rememberKeepAboveKeyboard(48.dp)),
        )
        TextButton(onClick = { picking = true }) { Text(stringResource(R.string.plan_pick_date)) }
    }
    if (picking) DatePickDialog(parsed ?: LocalDate.now(), onDismiss = { picking = false }) {
        picking = false
        onChange(it.toString())
    }
}

/** A text field on a scrolling screen; kept above the keyboard. */
@Composable
fun PlanTextField(label: String, value: String, onChange: (String) -> Unit, singleLine: Boolean = true, number: Boolean = false, isError: Boolean = false) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = singleLine, isError = isError,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth().then(rememberKeepAboveKeyboard(48.dp)),
    )
}

/** Parses a decimal typed with a comma or a point. */
fun decimal(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/**
 * The table view of a stage-3 view (spec 3.8): every row as text, readable without a chart, with selectable rows and
 * CSV export of the selection (all rows when nothing is selected). [headers] and [cell] change only what the screen
 * shows (e.g. translated headers and status words); the CSV keeps the table's own headers and values.
 */
@Composable
fun TableCard(
    title: String,
    table: DataTable,
    fileName: String,
    vm: PlanViewModel,
    headers: List<String> = table.columns.map { it.header },
    refreshExport: (suspend (selection: DataTable?) -> DataTable)? = null,
    description: String = table.timeBase + " · " + table.gaps,
    cell: (row: Int, column: Int, value: String?) -> String = { _, _, v -> v ?: "–" },
) {
    // Selection always refers to the source row. Changing the data or filter clears the selection.
    var query by rememberSaveable(table.view) { mutableStateOf("") }
    val matching = remember(table, query, headers, cell) { table.matchingRows(query, cell) }
    var selected by remember(table, matching, query) { mutableStateOf(emptySet<Int>()) }
    var page by remember(table, matching, query) { mutableStateOf(0) }
    val first = page * TABLE_PAGE_SIZE
    val shown = matching.subList(first, minOf(first + TABLE_PAGE_SIZE, matching.size))
    // Keep exactly what the user chose even if a background refresh lands under the document picker.
    var pending by remember { mutableStateOf<(suspend () -> DataTable)?>(null) }
    var retry by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val snapshot = pending
        pending = null
        if (uri != null && snapshot != null) {
            vm.write(uri, {}) { withContext(Dispatchers.Default) { TableCsv.write(snapshot()) } }
        } else if (uri != null) retry = true
    }
    SectionCard(title) {
        Muted(description)
        if (table.rows.isEmpty()) {
            Muted(stringResource(R.string.plan_table_empty))
            return@SectionCard
        }
        if (table.rows.size > TABLE_PAGE_SIZE || query.isNotEmpty()) {
            OutlinedTextField(
                query, { query = it.take(100) }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.values_search)) }, singleLine = true,
                trailingIcon = if (query.isEmpty()) null else ({ TextButton(onClick = { query = "" }) { Text(stringResource(R.string.values_clear)) } }),
            )
        }
        if (matching.isEmpty()) {
            Muted(stringResource(R.string.values_no_match))
            return@SectionCard
        }
        if (matching.size > TABLE_PAGE_SIZE) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { page-- }, enabled = page > 0) { Text(stringResource(R.string.values_prev)) }
                Text(
                    stringResource(R.string.values_range, page * TABLE_PAGE_SIZE + 1, page * TABLE_PAGE_SIZE + shown.size, matching.size),
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f, fill = false),
                )
                TextButton(onClick = { page++ }, enabled = (page + 1) * TABLE_PAGE_SIZE < matching.size) { Text(stringResource(R.string.values_next)) }
            }
        }
        if (selected.isNotEmpty()) {
            TextButton(onClick = { selected = emptySet() }) { Text(stringResource(R.string.values_unselect, selected.size)) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("", Modifier.width(48.dp))
                    headers.forEach { Text(it, Modifier.width(110.dp).padding(end = 8.dp), style = MaterialTheme.typography.labelMedium) }
                }
                for (i in shown) {
                    val checked = i in selected
                    Row(
                        Modifier.heightIn(min = 48.dp).toggleable(value = checked, role = Role.Checkbox) {
                            selected = if (it) selected + i else selected - i
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.width(48.dp))
                        table.rows[i].forEachIndexed { c, v -> Text(cell(i, c, v), Modifier.width(110.dp).padding(end = 8.dp), style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
        if (retry) Muted(stringResource(R.string.values_retry))
        OutlinedButton(
            onClick = {
                retry = false
                val snapshot = table.exportRows(matching, selected)
                val all = selected.isEmpty() && query.isBlank()
                pending = { refreshExport?.invoke(if (all) null else snapshot) ?: snapshot }
                launcher.launch(fileName)
            }, modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (selected.isEmpty()) stringResource(R.string.plan_table_export_all, matching.size) else stringResource(R.string.plan_table_export_selected, selected.size))
        }
    }
}

/** "2 von 4 geplanten Einheiten erledigt", with the number of paused sessions when there are any (spec 3.4). */
@androidx.compose.runtime.Composable
fun balanceText(b: malteish.athlete.plan.WeeklyBalance): String =
    if (b.paused == 0) androidx.compose.ui.res.stringResource(malteish.athlete.R.string.plan_balance, b.completed, b.planned)
    else androidx.compose.ui.res.stringResource(malteish.athlete.R.string.plan_balance_paused, b.completed, b.planned, b.paused)

@androidx.compose.runtime.Composable
fun statusText(s: malteish.athlete.plan.BalanceStatus): String = androidx.compose.ui.res.stringResource(
    when (s) {
        malteish.athlete.plan.BalanceStatus.COMPLETED -> malteish.athlete.R.string.plan_status_done
        malteish.athlete.plan.BalanceStatus.OPEN -> malteish.athlete.R.string.plan_status_open
        malteish.athlete.plan.BalanceStatus.PAUSED -> malteish.athlete.R.string.plan_status_paused
    },
)
