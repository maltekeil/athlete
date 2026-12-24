package malteish.athlete.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.plan.TableCsv
import malteish.athlete.strength.Catalogue
import malteish.athlete.ui.health.rememberToday
import malteish.athlete.ui.plan.DatePickDialog
import malteish.athlete.ui.plan.PlanViewModel

/** Compare two independent, inclusive ranges. The default rolls forward until the dates are edited. */
@Composable
fun PeriodComparisonScreen(navigator: Navigator) {
    val plan = viewModel<PlanViewModel>()
    val activities by plan.activities.collectAsStateWithLifecycle()
    val data by plan.strengthData.collectAsStateWithLifecycle()
    val all = activities
    val catalogue = remember(data?.exercises) { data?.let { Catalogue(it.exercises) } }
    val today = rememberToday()
    val recent = ComparisonPeriod.fourWeeksEnding(today)
    val previous = ComparisonPeriod.fourWeeksEnding(recent.from.minusDays(1))
    var custom by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    val a = custom?.let { ComparisonPeriod(LocalDate.ofEpochDay(it[0]), LocalDate.ofEpochDay(it[1])) } ?: recent
    val b = custom?.let { ComparisonPeriod(LocalDate.ofEpochDay(it[2]), LocalDate.ofEpochDay(it[3])) } ?: previous
    fun select(first: ComparisonPeriod, second: ComparisonPeriod) {
        custom = listOf(first.from, first.to, second.from, second.to).map { it.toEpochDay() }
    }
    var weekly by rememberSaveable { mutableStateOf(false) }
    val valid = a.valid && b.valid
    val totals = remember(all, catalogue, a, b) { mutableStateOf<Pair<PeriodTotals, PeriodTotals>?>(null) }
    if (valid && all != null && catalogue != null) LaunchedEffect(totals) {
        totals.value = withContext(Dispatchers.Default) {
            periodTotals(a, all, catalogue) to periodTotals(b, all, catalogue)
        }
    }
    val report = totals.value?.let { PeriodComparison(it.first, it.second, weekly) }
    // Keep the selected data and launcher alive across recomputation, rotation and midnight in the file picker.
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val csv = pending
        pending = null
        if (uri != null && csv != null) plan.write(uri, {}) { csv }
    }
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(null) {
                PeriodDates("A", a) { select(it, b) }
                HorizontalDivider()
                PeriodDates("B", b) { select(a, it) }
                if (custom != null) {
                    TextButton(onClick = { custom = null }, contentPadding = PaddingValues(vertical = 8.dp)) {
                        Text(stringResource(R.string.period_reset))
                    }
                } else Muted(stringResource(R.string.period_default))
                if (valid && a.from <= b.to && b.from <= a.to) Muted(stringResource(R.string.period_overlap))
            }
        }
        if (!valid) return@LazyColumn
        if (report == null) {
            item { Muted(stringResource(R.string.ux_loading)) }
            return@LazyColumn
        }
        if (report.a.empty && report.b.empty) {
            item {
                Muted(stringResource(R.string.period_empty))
                MetricHelp(GlossaryMetric.COMPARISON)
                NavigationRow(stringResource(R.string.insights_timeline)) { navigator.push(Route.Sessions()) }
            }
            return@LazyColumn
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (report.a.empty || report.b.empty) {
                    Text(stringResource(R.string.period_no_training, if (report.a.empty) "A" else "B"))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(!weekly, { weekly = false }, { Text(stringResource(R.string.period_total)) })
                    ChoiceChip(weekly, { weekly = true }, { Text(stringResource(R.string.period_weekly)) })
                }
                if (weekly) Muted(stringResource(R.string.period_weekly_hint))
                else if (a.days != b.days) Muted(stringResource(R.string.period_different_lengths))
                Muted(stringResource(R.string.period_legend) + " ⓘ", Modifier.fillMaxWidth().metricHelp(GlossaryMetric.COMPARISON))
            }
        }
        for (group in PeriodGroup.entries) item { PeriodCard(report, group) }
        item {
            OutlinedButton(
                onClick = {
                    pending = TableCsv.write(report.table())
                    save.launch("period-comparison.csv")
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.period_export))
            }
        }
        item { NavigationRow(stringResource(R.string.insights_timeline)) { navigator.push(Route.Sessions()) } }
    }
}

@Composable
private fun PeriodDates(letter: String, period: ComparisonPeriod, onEdit: (ComparisonPeriod) -> Unit) {
    val label = stringResource(R.string.period_label, letter)
    val days = if (period.valid) pluralStringResource(R.plurals.period_days, period.days, period.days) else null
    Text(listOfNotNull(label, days).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DateButton(stringResource(R.string.eval_from), period.from) { onEdit(period.copy(from = it)) }
        DateButton(stringResource(R.string.eval_to), period.to) { onEdit(period.copy(to = it)) }
    }
    if (!period.valid) Text(stringResource(R.string.period_invalid), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun DateButton(label: String, date: LocalDate, change: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val format = DateTimeFormatter.ofPattern(if (locale.language == "de") "d.M.uuuu" else "d MMM uuuu", locale)
    OutlinedButton(
        onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(10.dp),
    ) {
        Text("$label ${date.format(format)}", style = MaterialTheme.typography.labelLarge.tabular())
    }
    if (open) DatePickDialog(date, { open = false }) {
        open = false
        change(it)
    }
}

@Composable
private fun PeriodCard(report: PeriodComparison, group: PeriodGroup) {
    val title = when (group) {
        PeriodGroup.TRAINING -> R.string.period_overview
        PeriodGroup.STRENGTH -> R.string.strength_insights_title
        PeriodGroup.ENDURANCE -> R.string.training_endurance
    }
    val hint = when (group) {
        PeriodGroup.TRAINING -> R.string.period_training_hint
        PeriodGroup.STRENGTH -> R.string.period_strength_hint
        PeriodGroup.ENDURANCE -> R.string.period_endurance_hint
    }
    val accent = when (group) {
        PeriodGroup.TRAINING -> MaterialTheme.colorScheme.primary
        PeriodGroup.STRENGTH -> LocalTheme.current.palette.strengthAccent
        PeriodGroup.ENDURANCE -> LocalTheme.current.palette.enduranceAccent
    }
    val suffix = if (report.weekly) " · " + stringResource(R.string.period_weekly) else ""
    SectionCard(stringResource(title) + suffix) {
        val metrics = PeriodMetric.entries.filter { it.group == group }
        val sessions = when (group) {
            PeriodGroup.TRAINING -> PeriodMetric.TRAININGS
            PeriodGroup.STRENGTH -> PeriodMetric.WITH_STRENGTH
            PeriodGroup.ENDURANCE -> PeriodMetric.WITH_ENDURANCE
        }
        if (group != PeriodGroup.TRAINING && report.a.amount(sessions, false) == 0.0 && report.b.amount(sessions, false) == 0.0) {
            Muted(stringResource(if (group == PeriodGroup.STRENGTH) R.string.period_no_strength else R.string.period_no_endurance))
            MetricHelp(if (group == PeriodGroup.STRENGTH) GlossaryMetric.WORK_SETS else GlossaryMetric.VOLUME)
            return@SectionCard
        }
        for ((index, metric) in metrics.withIndex()) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
            ComparisonBars(report, metric, accent)
        }
        Muted(stringResource(hint))
    }
}

private fun PeriodMetric.explanation(): GlossaryMetric = when (this) {
    PeriodMetric.TRAININGS, PeriodMetric.TRAINING_DAYS, PeriodMetric.WITH_STRENGTH, PeriodMetric.WITH_ENDURANCE -> GlossaryMetric.TRAININGS
    PeriodMetric.EXERCISE_TIME, PeriodMetric.STRENGTH_TIME -> GlossaryMetric.EXERCISE_TIME
    PeriodMetric.WORKING_SETS -> GlossaryMetric.WORK_SETS
    PeriodMetric.REPETITIONS -> GlossaryMetric.REPS
    PeriodMetric.AEROBIC, PeriodMetric.RUN, PeriodMetric.WALK, PeriodMetric.OTHER_CARDIO -> GlossaryMetric.VOLUME
    PeriodMetric.DISTANCE -> GlossaryMetric.DISTANCE
}

private fun PeriodMetric.label(): Int = when (this) {
    PeriodMetric.TRAININGS -> R.string.target_sessions
    PeriodMetric.TRAINING_DAYS -> R.string.period_training_days
    PeriodMetric.EXERCISE_TIME -> R.string.period_exercise_time
    PeriodMetric.WITH_STRENGTH -> R.string.target_strength
    PeriodMetric.STRENGTH_TIME -> R.string.period_strength_time
    PeriodMetric.WORKING_SETS -> R.string.period_working_sets
    PeriodMetric.REPETITIONS -> R.string.period_repetitions
    PeriodMetric.WITH_ENDURANCE -> R.string.period_with_endurance
    PeriodMetric.AEROBIC -> R.string.period_aerobic
    PeriodMetric.RUN -> R.string.sport_running
    PeriodMetric.WALK -> R.string.period_walk
    PeriodMetric.OTHER_CARDIO -> R.string.period_other_cardio
    PeriodMetric.DISTANCE -> R.string.period_distance
}

private fun PeriodMetric.formatted(value: Double, locale: Locale): String {
    val number = NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = if (value != 0.0 && abs(value) < 0.01) 6 else 2
    }.format(value)
    return if (unit == "min" || unit == "km") "$number $unit" else number
}

@Composable
private fun ComparisonBars(report: PeriodComparison, metric: PeriodMetric, accent: Color) {
    val locale = LocalConfiguration.current.locales[0]
    val a = report.a.amount(metric, report.weekly)
    val b = report.b.amount(metric, report.weekly)
    val scale = maxOf(a ?: 0.0, b ?: 0.0)
    val delta = report.difference(metric)
    Column(
        Modifier.fillMaxWidth().metricHelp(metric.explanation()).padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(metric.label()) + " ⓘ", Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleSmall)
            if (delta != null) {
                val change = (if (delta > 0) "+" else "") + metric.formatted(delta, locale)
                Text(stringResource(R.string.period_delta, change), style = MaterialTheme.typography.labelLarge.tabular())
            }
        }
        PeriodBar("A", report.a.values.getValue(metric), metric, a, scale, accent)
        PeriodBar("B", report.b.values.getValue(metric), metric, b, scale, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PeriodBar(letter: String, observation: PeriodValue, metric: PeriodMetric, number: Double?, scale: Double, color: Color) {
    val config = LocalConfiguration.current
    val text = when {
        number != null -> metric.formatted(number, config.locales[0])
        observation.expected != null && observation.expected > 0 ->
            stringResource(R.string.period_coverage, observation.known ?: 0, observation.expected)
        else -> "–"
    }
    val label = "$letter  $text"
    if (number == null) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    // Both tracks have exactly the same width, even when one value needs more digits.
    val fraction = if (scale > 0) (number / scale).toFloat() else 0f
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val widthDp = with(LocalDensity.current) { windowWidth.toDp().value }
    if (widthDp / config.fontScale < 340) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge.tabular(), color = color)
            PeriodTrack(fraction, color, Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.tabular(), color = color)
            PeriodTrack(fraction, color, Modifier.weight(1.2f))
        }
    }
}

@Composable
private fun PeriodTrack(fraction: Float, color: Color, modifier: Modifier) {
    Box(modifier.height(8.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)) {
        if (fraction > 0) Box(Modifier.fillMaxWidth(fraction).height(8.dp).background(color, CircleShape))
    }
}
