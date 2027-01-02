package malteish.athlete.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.exerciseMs
import malteish.athlete.plan.trainingWeek
import malteish.athlete.recording.Volumes
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.ExerciseDay
import malteish.athlete.strength.LoadConvention
import malteish.athlete.ui.chart.Bar
import malteish.athlete.ui.chart.BarRow
import malteish.athlete.ui.chart.ChartPoint
import malteish.athlete.ui.chart.Sparkline
import malteish.athlete.ui.health.rememberToday
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.openActivity
import malteish.athlete.ui.strength.CoachExportDialog
import malteish.athlete.ui.strength.ProgressMetric
import malteish.athlete.ui.strength.StrengthViewModel
import malteish.athlete.ui.strength.catalogueLanguage
import malteish.athlete.ui.strength.loadText
import malteish.athlete.ui.strength.metricLabel
import malteish.athlete.ui.strength.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The week, strength and movement at a glance, then the last trainings and every other view (spec 3.8). */
@Composable
fun InsightsScreen(
    navigator: Navigator, plan: PlanViewModel = viewModel(), strength: StrengthViewModel = viewModel(),
) {
    val activities by plan.activities.collectAsStateWithLifecycle()
    val data by strength.data.collectAsStateWithLifecycle()
    val all = activities
    val d = data
    if (all == null || d == null) {
        Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp))
        return
    }
    val today = rememberToday()
    val catalogue = remember(d.exercises) { strength.catalogue(d) }
    val overview by produceState<Overview?>(null, all, catalogue, today) {
        value = withContext(Dispatchers.Default) { Overview(all, catalogue, today) }
    }
    var showCoachExport by rememberSaveable { mutableStateOf(false) }
    if (showCoachExport) CoachExportDialog(strength, d) { showCoachExport = false }
    val shown = overview ?: return
    val done = shown.done
    val exercises = shown.exercises
    val movement = shown.movement
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (done.isEmpty()) Muted(stringResource(R.string.insights_empty)) else WeekCard(done, catalogue, today, navigator)
        NavigationRow(
            stringResource(R.string.insights_timeline), stringResource(R.string.history_short),
            R.drawable.ic_clock, emphasized = true,
        ) { navigator.push(Route.Sessions()) }
        NavigationRow(
            stringResource(R.string.period_comparison_title), stringResource(R.string.period_comparison_short),
            R.drawable.ic_insights, emphasized = true,
        ) { navigator.push(Route.PeriodComparison) }
        NavigationRow(
            stringResource(R.string.coach_title), stringResource(R.string.coach_export_short),
            R.drawable.ic_export, emphasized = true,
        ) { showCoachExport = true }
        if (exercises.isNotEmpty()) StrengthCard(exercises, today, navigator)
        movement?.let { MovementCard(it, today) { navigator.push(Route.Sessions(enduranceOnly = true)) } }
        if (done.isNotEmpty()) Column {
            SectionHeading(stringResource(R.string.insights_last_trainings))
            done.take(3).forEach { TrainingLine(it, catalogue, today, navigator) }
        }
        MenuSection(stringResource(R.string.insights_performance)) {
            if (exercises.isEmpty()) MenuRow(stringResource(R.string.strength_insights_title), R.drawable.ic_dumbbell) {
                navigator.push(Route.StrengthInsights)
            }
            if (movement == null) MenuRow(stringResource(R.string.training_endurance), R.drawable.ic_endurance) {
                navigator.push(Route.Sessions(enduranceOnly = true))
            }
            MenuRow(stringResource(R.string.skills_title), R.drawable.ic_peak) { navigator.push(Route.Skills) }
            MenuRow(stringResource(R.string.tests_title), R.drawable.ic_stopwatch) { navigator.push(Route.Tests) }
            MenuRow(stringResource(R.string.benchmarks_title), R.drawable.ic_flag) { navigator.push(Route.Benchmarks) }
            MenuRow(stringResource(R.string.similar_title), R.drawable.ic_heart) { navigator.push(Route.SimilarHr) }
        }
        MenuSection(stringResource(R.string.insights_recovery)) {
            MenuRow(stringResource(R.string.load_title), R.drawable.ic_trend) { navigator.push(Route.Load) }
            MenuRow(stringResource(R.string.days_title), R.drawable.ic_plan) { navigator.push(Route.Days) }
            MenuRow(stringResource(R.string.morning_title), R.drawable.ic_sunrise) { navigator.push(Route.MorningTrend) }
            MenuRow(stringResource(R.string.insights_morning_compare), R.drawable.ic_note) { navigator.push(Route.MorningNotes) }
        }
        MenuSection(stringResource(R.string.insights_daily)) {
            MenuRow(stringResource(R.string.hc_body), R.drawable.ic_profile) { navigator.push(Route.HealthTrend()) }
            MenuRow(stringResource(R.string.hc_nutrition), R.drawable.ic_meal) { navigator.push(Route.HealthTrend("NUTRITION")) }
            MenuRow(stringResource(R.string.hc_steps), R.drawable.ic_endurance) { navigator.push(Route.Steps) }
            MenuRow(stringResource(R.string.hc_day_title), R.drawable.ic_today) { navigator.push(Route.HealthDay()) }
        }
    }
}

@Composable
private fun WeekCard(done: List<Activity>, catalogue: Catalogue, today: LocalDate, navigator: Navigator) {
    val locale = LocalConfiguration.current.locales[0]
    val lang = catalogueLanguage()
    val monday = Volumes.weekStart(today)
    val oldest = remember(done, monday) { ChronoUnit.WEEKS.between(Volumes.weekStart(done.minOf { it.localDate }), monday).toInt().coerceAtLeast(0) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    val week = remember(done, monday, back) { trainingWeek(done, monday.minusWeeks(back.toLong())) }
    var choosing by remember(week) { mutableStateOf<LocalDate?>(null) }
    SectionCard(null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (back == 0) stringResource(R.string.training_week)
                else Format.shortDate(week.days.first(), today, locale) + " – " + Format.shortDate(week.days.last(), today, locale),
                Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            )
            IconButton(onClick = { back++ }, enabled = back < oldest) {
                Icon(painterResource(R.drawable.ic_chevron), stringResource(R.string.insights_week_previous), Modifier.size(24.dp).rotate(180f))
            }
            IconButton(onClick = { back-- }, enabled = back > 0) {
                Icon(painterResource(R.drawable.ic_chevron), stringResource(R.string.insights_week_next), Modifier.size(24.dp))
            }
        }
        Text(
            pluralStringResource(R.plurals.training_count, week.count, week.count) +
                if (week.count > 0) " · " + stringResource(R.string.training_time, minutesText(week.totalMs)) else "",
            style = MaterialTheme.typography.bodyLarge.tabular(),
        )
        val names = week.trainings.associate { it.id to it.names(catalogue, lang) }
        val bars = week.days.map { day ->
            val trainings = week.on(day)
            val ms = trainings.sumOf { it.exerciseMs }
            Bar(
                day.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale).removeSuffix("."), ms, if (trainings.isEmpty()) null else "${ms / 60_000}",
                onClick = if (trainings.isEmpty()) null else ({ trainings.singleOrNull()?.let(navigator::openActivity) ?: run { choosing = day } }),
            ) {
                // Two trainings on one day: ask which one.
                DropdownMenu(
                    expanded = choosing == day, onDismissRequest = { choosing = null },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    for (training in trainings) DropdownMenuItem(
                        text = { Text(names[training.id].orEmpty() + " · " + minutesText(training.exerciseMs)) },
                        onClick = { choosing = null; navigator.openActivity(training) },
                    )
                }
            }
        }
        val spoken = week.days.map { day ->
            val trainings = week.on(day)
            if (trainings.isEmpty()) null else stringResource(
                R.string.insights_day_open, day.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale),
                trainings.joinToString { names[it.id].orEmpty() }, minutesText(trainings.sumOf { it.exerciseMs }),
            )
        }
        BarRow(bars, MaterialTheme.colorScheme.primary) { spoken[it] }
        if (week.count > 0) Muted(stringResource(R.string.insights_minutes_per_day))
    }
}

@Composable
private fun StrengthCard(trends: List<StrengthTrend>, today: LocalDate, navigator: Navigator) = SectionCard(stringResource(R.string.strength_insights_title)) {
    Muted(stringResource(R.string.insights_weeks, INSIGHT_WEEKS))
    for (trend in trends) {
        StrengthRow(trend, today) { navigator.push(Route.ExerciseDetail(trend.exercise.ref, trend.metric)) }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
    }
    TextButton(
        onClick = { navigator.push(Route.StrengthInsights) }, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        Text(stringResource(R.string.insights_all_exercises))
    }
}

@Composable
private fun StrengthRow(trend: StrengthTrend, today: LocalDate, onOpen: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val name = trend.exercise.name(catalogueLanguage())
    val metric = metricLabel(trend.metric)
    val first = trend.text(trend.days.first())
    val last = trend.text(trend.days.last())
    val side = if (trend.metric == ProgressMetric.TOP_LOAD && trend.exercise.loadConvention == LoadConvention.PER_SIDE) {
        " " + stringResource(R.string.insights_per_side)
    } else ""
    val several = trend.days.size > 1
    val dates = listOf(trend.days.first(), trend.days.last())
        .map { Format.shortDate(LocalDate.parse(it.localDate), today, locale) }.distinct().joinToString(" – ")
    val description = if (several) stringResource(R.string.insights_strength_trend, name, metric, first + side, last + side, trend.days.size)
        else stringResource(R.string.insights_strength_once, name, metric, last + side)
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 56.dp).padding(vertical = 4.dp)) {
        Column(Modifier.clearAndSetSemantics { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // The values move below the name when both do not fit on one line.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                Text((if (several) "$first → $last" else last) + side, style = MaterialTheme.typography.titleMedium.tabular())
            }
            if (several) Sparkline(
                remember(trend) { trend.days.map { ChartPoint(it.startUtcMs, it.value(trend.metric) ?: 0.0) } }, LocalTheme.current.palette.strengthAccent,
            )
            Muted("$metric · $dates")
        }
    }
}

@Composable
private fun StrengthTrend.text(day: ExerciseDay): String = when (metric) {
    ProgressMetric.TOP_LOAD -> loadText(day.topLoadMilli ?: 0, exercise.profile)
    ProgressMetric.TOTAL_REPS -> stringResource(R.string.strength_reps_value, day.totalReps ?: 0)
    ProgressMetric.MAX_DURATION -> Format.duration((day.maxDurationS ?: 0) * 1000L)
    ProgressMetric.UNLOADED_DURATION -> Format.duration((day.maxUnloadedDurationS ?: 0) * 1000L)
    ProgressMetric.MAX_DISTANCE -> "${day.maxDistanceM ?: 0} m"
    ProgressMetric.WORKING_SETS -> day.workingSets.toString()
}

@Composable
private fun MovementCard(trend: MovementTrend, today: LocalDate, onOpen: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val name = movementTitle(trend.key)
    val unit = stringResource(R.string.insights_minutes_per_week)
    val moved = trend.weeks.filter { it.ms > 0 }
    val lines = moved.map { week ->
        val label = if (week.start == Volumes.weekStart(today)) stringResource(R.string.training_week)
            else stringResource(R.string.insights_week_of, Format.shortDate(week.start, today, locale))
        label + " · " + minutesText(week.ms)
    }
    SectionCard(null, Modifier.clickable(role = Role.Button, onClick = onOpen)) {
        Column(
            Modifier.clearAndSetSemantics { contentDescription = "$name, $unit. " + lines.joinToString("; ") },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(lines.last(), style = MaterialTheme.typography.bodyLarge.tabular())
            // A single week needs no chart.
            if (moved.size > 1) {
                BarRow(
                    trend.weeks.map { week ->
                        Bar(
                            Format.shortDate(week.start, week.start, locale), week.ms,
                            if (week.ms > 0) "${week.ms / 60_000}" else null,
                        )
                    },
                    LocalTheme.current.palette.enduranceAccent,
                )
                Muted(unit)
            }
        }
    }
}
