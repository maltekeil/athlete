package malteish.athlete.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.activityText
import malteish.athlete.ui.plan.openActivity

/** Recent activity, morning results and the analysis tools. */
@Composable
fun HistoryScreen(app: AppViewModel, navigator: Navigator, plan: PlanViewModel = viewModel()) {
    val activities by plan.activities.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(app.nowUtcMs()).atZone(zone).toLocalDate()
    val first = today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
    val endExclusive = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val finished = activities.orEmpty().filter { it.finished }
    val recent = finished.filter { it.startUtcMs in first until endExclusive }
    val activeTime = recent.sumOf { it.loadDurationMs ?: 0L }
    val latest = finished.maxByOrNull { it.startUtcMs }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NavigationRow(
            stringResource(R.string.ux_show_units),
            if (activities != null) pluralStringResource(
                R.plurals.ux_week_summary, recent.size, recent.size,
                Format.duration(activeTime),
            ) + " · " + stringResource(R.string.ux_recorded_week) else null,
            R.drawable.ic_clock, emphasized = true,
        ) { navigator.push(Route.Sessions()) }
        if (latest != null) {
            SectionHeading(stringResource(R.string.ux_latest_training))
            NavigationRow(activityText(latest), Format.dateTime(latest.startUtcMs), R.drawable.ic_clock) { navigator.openActivity(latest) }
        }
        SectionHeading(stringResource(R.string.hc_day_title))
        NavigationRow(stringResource(R.string.hc_body), stringResource(R.string.hc_body_summary),
            R.drawable.ic_trend, emphasized = true) { navigator.push(Route.HealthTrend()) }
        NavigationRow(stringResource(R.string.hc_day), stringResource(R.string.hc_day_hint),
            R.drawable.ic_today) { navigator.push(Route.HealthDay()) }
        NavigationRow(stringResource(R.string.hc_nutrition), stringResource(R.string.hc_nutrition_hint),
            R.drawable.ic_note) { navigator.push(Route.HealthTrend("NUTRITION")) }

        SectionHeading(stringResource(R.string.morning_title))
        NavigationRow(stringResource(R.string.morning_trend_title), icon = R.drawable.ic_trend) { navigator.push(Route.MorningTrend) }
        NavigationRow(stringResource(R.string.ux_morning_compare), icon = R.drawable.ic_note) { navigator.push(Route.MorningNotes) }

        SectionHeading(stringResource(R.string.tab_training))
        NavigationRow(stringResource(R.string.strength_insights_title), icon = R.drawable.ic_dumbbell) { navigator.push(Route.StrengthInsights) }
        NavigationRow(stringResource(R.string.training_endurance), icon = R.drawable.ic_endurance) { navigator.push(Route.Sessions(enduranceOnly = true)) }
        NavigationRow(stringResource(R.string.tests_title), icon = R.drawable.ic_pulse) { navigator.push(Route.Tests) }
        Disclosure(stringResource(R.string.ux_comparisons), icon = R.drawable.ic_trend) {
            Destinations(
                navigator, R.string.benchmarks_title to Route.Benchmarks, R.string.similar_title to Route.SimilarHr,
                R.string.load_title to Route.Load, R.string.days_title to Route.Days,
            )
        }
    }
}

/** Full combined timeline or the endurance-only list. */
@Composable
fun SessionsScreen(enduranceOnly: Boolean, app: AppViewModel, navigator: Navigator, plan: PlanViewModel = viewModel()) {
    val activities by plan.activities.collectAsStateWithLifecycle()
    val list = activities.orEmpty().filter { !enduranceOnly || it.recordings.isNotEmpty() }.asReversed()
    val loc = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            activities == null -> item { Muted(stringResource(R.string.ux_loading)) }
            list.isEmpty() -> item { Muted(stringResource(R.string.insights_empty)) }
            else -> items(list, key = { it.kind + ":" + it.id }) { row ->
                val info = listOfNotNull(
                    Format.dateTime(row.startUtcMs, runCatching { ZoneId.of(row.timeZone) }.getOrDefault(ZoneId.systemDefault())),
                    row.distanceM?.takeIf { it > 0 }?.let { Format.distanceKm(it, loc) + " km" },
                    row.avgHr?.let { "${it.toInt()} bpm" },
                    if (!row.finished) stringResource(R.string.plan_status_running) else null,
                )
                NavigationRow(activityText(row), info.joinToString(" · "), if (row.hasStrength) R.drawable.ic_dumbbell else R.drawable.ic_endurance) {
                    navigator.openActivity(row)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
            }
        }
    }
}
