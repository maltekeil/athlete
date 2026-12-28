package malteish.athlete.ui.health

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.plan.Activity
import malteish.athlete.ui.*
import malteish.athlete.ui.morning.MorningViewModel
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.activityText
import malteish.athlete.ui.plan.openActivity
import malteish.athlete.ui.training.DaysViewModel
import malteish.athlete.ui.training.pauseText
import malteish.waistline.Nutrients

internal enum class TrainingMinutes(val label: Int) {
    ALL(R.string.hc_activity), RUN(R.string.hc_run_minutes), WALK(R.string.hc_walk_minutes),
    AEROBIC(R.string.hc_aerobic_minutes), STRENGTH(R.string.hc_strength_minutes);

    fun calculate(activities: List<Activity>): Double? {
        val durations = activities.filter { it.finished }.mapNotNull { item ->
            val split = item.time?.takeIf { item.activeMs != null }
            when (this) {
                ALL -> item.loadDurationMs
                RUN -> split?.runMs
                WALK -> split?.walkMs
                AEROBIC -> split?.aerobicMs
                STRENGTH -> item.strengthMs
            }
        }
        return durations.takeIf { it.isNotEmpty() }?.sum()?.div(60_000.0)
    }
}

@Composable
fun TrainingDayScreen(
    date: String, navigator: Navigator, vm: HealthViewModel = viewModel(), plan: PlanViewModel = viewModel(),
    morning: MorningViewModel = viewModel(), notes: DaysViewModel = viewModel(),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val loaded by vm.sources.collectAsStateWithLifecycle()
    val sources = loaded ?: return
    val savedLayout by vm.layout.collectAsStateWithLifecycle()
    val layout = savedLayout ?: return
    val kcal by vm.kcal.collectAsStateWithLifecycle()
    val today = rememberToday()
    val initial = runCatching { LocalDate.parse(date) }.getOrNull()?.coerceIn(BEGINNING, today) ?: today
    val window = rememberDateWindow(initial, 14, today, date.isEmpty())
    val day = window.date
    val snapshot = rememberHealth(vm, sources, (layout.visible + Area.NUTRITION).toSet(), window.period, today)
    val active = layout.visible.filter { it != Area.CUSTOM && !sources.at(it, day)?.origin.isNullOrEmpty() }
    val nutrition = !sources.at(Area.NUTRITION, day)?.origin.isNullOrEmpty()
    val rows = snapshot.rows
    val food = rows.filter { it.area == Area.NUTRITION }
    val entries by notes.days.collectAsStateWithLifecycle()
    val activities by plan.activities.collectAsStateWithLifecycle()
    val mornings by morning.list.collectAsStateWithLifecycle()
    val sessions = remember(activities) { activities.orEmpty().filter { it.finished }.groupBy { it.localDate } }
    val logged = sessions[day].orEmpty()
    val viewport = window.viewport()

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DayPicker(window, today)
        SectionCard(stringResource(R.string.tab_training)) {
            if (activities == null) Muted(stringResource(R.string.ux_loading))
            else if (logged.isEmpty()) Muted(stringResource(R.string.hc_no_activity))
            for (activity in logged.sortedBy { it.startUtcMs }) {
                NavigationRow(activityText(activity), if (activity.workout?.startKnown == false) activity.localDate.toString() else Format.shortTime(activity.startUtcMs, ZoneId.of(activity.timeZone)),
                    R.drawable.ic_clock) { navigator.openActivity(activity) }
            }
            mornings.orEmpty().filter { it.localDate == day.toString() }.forEach { measurement ->
                // Keep HRV and blind notes behind the existing gated result screen.
                NavigationRow(stringResource(R.string.morning_title), icon = R.drawable.ic_sunrise) {
                    navigator.push(Route.MorningResult(measurement.id))
                }
            }
            entries?.firstOrNull { it.date == day }?.let { entry ->
                entry.pause?.let { Text(pauseText(it)) }
                entry.note?.let { Text(it) }
            }
        }
        if (snapshot.refreshing) Muted(stringResource(R.string.hc_reading))
        val own = rows.filter { it.area == Area.CUSTOM && it.date == day }
        val listed = layout.visible.filter { it in active || (it == Area.CUSTOM && own.isNotEmpty()) }
        if (listed.isNotEmpty()) SectionCard(stringResource(R.string.hc_body)) {
            for (area in listed) {
                if (area == Area.CUSTOM) {
                    for ((field, samples) in own.groupBy { it.metric to it.unit }) {
                        val value = amount(samples.map { it.value }.average(), field.second, kcal, locale)
                        NavigationRow(field.first + "  " + value, stringResource(R.string.hc_custom_trend)) {
                            navigator.push(Route.HealthTrend(area.name, day.toString(), Targets.key(area, field.first, field.second)))
                        }
                    }
                    OriginNote(sources.at(area, day), snapshot, area, day)
                    continue
                }
                val point = trend(rows.filter { it.area == area }, Period(day, day), today).single()
                val mean = amount(point.daily, area.unit, kcal, locale)
                val rolling = amount(point.rolling, area.unit, kcal, locale)
                val coverage = stringResource(R.string.hc_coverage, point.coverage)
                NavigationRow(stringResource(area.label) + "  " + mean,
                    stringResource(R.string.hc_rolling) + "  " + rolling + " · " + coverage) {
                    navigator.push(Route.HealthTrend(area.name, day.toString()))
                }
                OriginNote(sources.at(area, day), snapshot, area, day)
                HealthStatus(vm, snapshot.issues[area].orEmpty() - Problem.HISTORY)
            }
        }
        if (nutrition) SectionCard(stringResource(R.string.hc_nutrition)) {
            IntakeRows(food.filter { it.date == day }, kcal)
            OriginNote(sources.at(Area.NUTRITION, day), snapshot, Area.NUTRITION, day)
            HealthStatus(vm, snapshot.issues[Area.NUTRITION].orEmpty() - Problem.HISTORY)
            TextButton(onClick = { navigator.push(Route.HealthTrend(Area.NUTRITION.name, day.toString())) }) {
                Text(stringResource(R.string.hc_nutrition_hint))
            }
        }
        if (snapshot.issues.values.any { Problem.HISTORY in it }) HistoryAccess(vm)
        if (active.isNotEmpty() || nutrition) {
            SectionHeading(stringResource(R.string.hc_compare))
            PeriodPicker(window, today)
            var duration by rememberSaveable { mutableStateOf(TrainingMinutes.ALL) }
            val activityPoints = remember(sessions, duration, window.period) {
                window.period.dates.map { d ->
                    DayPoint(d, emptyList(), duration.calculate(sessions[d].orEmpty()), null, 0, null, false)
                }
            }
            if (window.period.dates.any { it in sessions }) SectionCard(null) {
                MetricPicker(TrainingMinutes.entries, duration, { resources.getString(it.label) }) { duration = it }
                MetricRow(day.label(locale), amount(activityPoints.first { it.date == day }.daily, "min", false, locale),
                    metric = when (duration) {
                        TrainingMinutes.ALL, TrainingMinutes.STRENGTH -> GlossaryMetric.EXERCISE_TIME
                        else -> GlossaryMetric.VOLUME
                    })
                DailyChart(activityPoints, stringResource(duration.label), "min", false, window, today, viewport,
                    showRolling = false)
                Muted(stringResource(R.string.hc_duration_method))
            }
            if (active.isNotEmpty()) {
                var choice by rememberSaveable { mutableStateOf(Area.WEIGHT) }
                val area = choice.takeIf { it in active } ?: active.first()
                SectionCard(null) {
                    MetricPicker(active, area, { resources.getString(it.label) }) { choice = it }
                    val series = trend(rows.filter { it.area == area }, window.period, today)
                    MetricRow(day.label(locale), amount(series.first { it.date == day }.daily, area.unit, kcal, locale),
                        metric = GlossaryMetric.forArea(area))
                    DailyChart(series, stringResource(area.label), area.unit, kcal, window, today, viewport,
                        switches = sources.filter { it.area == area && it.since in window.period }.map { it.since })
                }
            }
            if (nutrition) {
                var key by rememberSaveable { mutableStateOf(Nutrients.ENERGY) }
                SectionCard(null) {
                    MetricPicker((primaryNutrients + food.map(Reading::metric)).distinct(), key, context::nutrient) { key = it }
                    val unit = food.lastOrNull { it.metric == key }?.unit ?: Nutrients.unit(key).orEmpty()
                    val nutrientRows = food.filter { it.metric == key && it.unit == unit }
                    val series = trend(nutrientRows, window.period, today)
                    val point = series.first { it.date == day }
                    MetricRow(day.label(locale), amount(point.daily, unit, kcal, locale),
                        metric = GlossaryMetric.forArea(Area.NUTRITION, key))
                    if (point.partial) Muted(stringResource(R.string.hc_partial))
                    MetricRow(stringResource(R.string.hc_rolling), amount(point.rolling, unit, kcal, locale),
                        stringResource(R.string.hc_coverage, point.coverage))
                    if (point.rollingPartial) Muted(stringResource(R.string.hc_partial_week))
                    DailyChart(series, context.nutrient(key), unit, kcal, window, today, viewport, nutrient = true,
                        switches = sources.filter { it.area == Area.NUTRITION && it.since in window.period }.map { it.since })
                }
            }
            OutlinedButton(onClick = { vm.refresh.value++ }, enabled = !snapshot.refreshing) { Text(stringResource(R.string.hc_recent)) }
        }
        NavigationRow(stringResource(R.string.hc_body_overview), stringResource(R.string.hc_layout),
            R.drawable.ic_trend) { navigator.push(Route.BodyOverview(day.toString())) }
        NavigationRow(stringResource(R.string.hc_sources), stringResource(R.string.hc_sources_hint),
            R.drawable.ic_sliders) { navigator.push(Route.HealthSources) }
    }
}
