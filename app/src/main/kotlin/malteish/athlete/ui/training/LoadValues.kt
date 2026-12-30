package malteish.athlete.ui.training

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.LocalDate
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.KIND_ENDURANCE
import malteish.athlete.plan.TableCsv
import malteish.athlete.plan.movement
import malteish.athlete.training.DayKind
import malteish.athlete.training.HrZones
import malteish.athlete.training.LoadDay
import malteish.athlete.training.LoadItem
import malteish.athlete.training.LoadParams
import malteish.athlete.training.LoadSettings
import malteish.athlete.training.MaxSource
import malteish.athlete.training.SubjectiveLoads
import malteish.athlete.training.TrimpResult
import malteish.athlete.training.ZoneSet
import malteish.athlete.ui.DetailValues
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.LocalActivityTypes
import malteish.athlete.ui.MetricHelp
import malteish.athlete.ui.Muted
import malteish.athlete.ui.ValueChoices
import malteish.athlete.ui.ValueColumn
import malteish.athlete.ui.ValuesTable
import malteish.athlete.ui.movementName
import malteish.athlete.ui.plan.PlanViewModel

internal enum class LoadSeries(val unit: String) { SUBJECTIVE("AU"), TRIMP("TRIMP") }

internal const val LOAD_SHOWN_DAYS = 42L
internal class LoadSource(val activity: Activity, val item: LoadItem, val trimp: TrimpResult?)

/** The daily calculation and session table share the same sources. Only TRIMP looks inside a mixed workout. */
internal fun loadSources(activities: List<Activity>, series: LoadSeries, trimp: Map<String, TrimpResult>): List<LoadSource> {
    val sessions = when (series) {
        LoadSeries.SUBJECTIVE -> activities.filter { it.training && (it.kind == KIND_ENDURANCE || it.finished) }
        LoadSeries.TRIMP -> activities.flatMap { it.recordings }.filter { it.training }
    }
    return sessions.map { a ->
        val result = trimp[a.id].takeIf { series == LoadSeries.TRIMP }
        val load = when (series) {
            LoadSeries.SUBJECTIVE -> a.loadDurationMs?.let { SubjectiveLoads.of(a.rpe, it, a.rpeRatedUtcMs) }?.au
            LoadSeries.TRIMP -> (result as? TrimpResult.Ok)?.trimp
        }
        LoadSource(a, LoadItem(a.localDate, load), result)
    }
}

internal fun loadDays(
    days: List<LoadDay>, inputs: List<LoadSource>, series: LoadSeries, settings: LoadSettings,
): DetailValues {
    val known = inputs.filter { it.item.load != null }.mapTo(mutableSetOf()) { it.item.date }
    val unit = series.unit
    return DetailValues(
        "load",
        listOf(
            ValueColumn("date", R.string.compare_col_date), ValueColumn("day_kind", R.string.days_day),
            ValueColumn("load", R.string.load_title, unit), ValueColumn("short_average", R.string.values_short_average, unit),
            ValueColumn("long_average", R.string.values_long_average, unit), ValueColumn("short_coverage", R.string.values_short_coverage, "%"),
            ValueColumn("long_coverage", R.string.values_long_coverage, "%"), ValueColumn("difference", R.string.load_difference, unit),
        ),
        days.map { d ->
            listOf(
                d.date.toString(), d.kind.name.lowercase(),
                TableCsv.number(d.load.takeIf { d.kind == DayKind.REST || d.date in known }, 4),
                TableCsv.number(d.short, 4), TableCsv.number(d.long, 4), TableCsv.number(d.shortCoverage * 100, 2),
                TableCsv.number(d.longCoverage * 100, 2), TableCsv.number(d.difference, 4),
            )
        },
        filter = loadRule(series, settings) + ", exponential averages from 0, N=${settings.shortDays}/${settings.longDays} days, k=1-exp(-1/N)",
        gaps = R.string.values_day_gaps,
    )
}

private fun loadRule(series: LoadSeries, settings: LoadSettings) =
    "last $LOAD_SHOWN_DAYS days, load v${LoadParams.VERSION}, " + when (series) {
        LoadSeries.SUBJECTIVE -> "current RPE times duration in minutes, one rating per workout"
        LoadSeries.TRIMP -> "per movement, zones on training date, HR coverage >= 90%, a=${settings.trimp?.a}, b=${settings.trimp?.b}"
    }

internal fun loadSessions(
    inputs: List<LoadSource>, series: LoadSeries, settings: LoadSettings, sets: List<ZoneSet>, today: LocalDate,
): DetailValues {
    val subjective = series == LoadSeries.SUBJECTIVE
    val recent = inputs.filter { it.item.date in today.minusDays(LOAD_SHOWN_DAYS - 1)..today }.sortedByDescending { it.activity.startUtcMs }
    val rows = recent.map { src ->
        val a = src.activity
        val zone = if (subjective) null else a.sport?.let { HrZones.validOn(sets, it, a.localDate) }
        val result = src.trimp
        val status = when {
            src.item.load != null -> "ok"
            subjective -> if (a.rpe == null) "no_rating" else "no_duration"
            result is TrimpResult.NotAvailable -> result.problem.name.lowercase()
            !HrZones.reservePlausible(zone?.restBpm, zone?.maxBpm) -> "rest_or_max_implausible"
            zone?.maxSource == MaxSource.TANAKA -> "max_estimated"
            else -> "no_data"
        }
        buildList {
            add(a.localDate.toString())
            add(a.movement ?: if (a.movements.isNotEmpty()) "combined" else a.kind)
            add(TableCsv.number(src.item.load, 4))
            add(status)
            add(TableCsv.number(a.loadDurationMs?.div(60_000.0), 5))
            if (subjective) {
                add(a.rpe?.toString())
                add(a.rpeRatedUtcMs?.let { Instant.ofEpochMilli(it).toString() })
            } else {
                val coverage = when (result) {
                    is TrimpResult.Ok -> result.coverage
                    is TrimpResult.NotAvailable -> result.coverage
                    null -> null
                }
                add(TableCsv.number(coverage?.times(100), 2))
                add(zone?.restBpm?.toString())
                add(zone?.maxBpm?.toString())
            }
            add(if (!a.startKnown) null else Instant.ofEpochMilli(a.startUtcMs).toString())
            add(a.id)
        }
    }
    return DetailValues(
        "load-" + series.name.lowercase(),
        buildList {
            add(ValueColumn("date", R.string.compare_col_date))
            add(ValueColumn("activity", R.string.unified_title))
            add(ValueColumn("load", R.string.load_title, series.unit))
            add(ValueColumn("quality", R.string.compare_col_validity))
            add(ValueColumn("duration", R.string.values_load_duration, "min"))
            if (subjective) {
                add(ValueColumn("rpe", R.string.values_rpe, "0–10"))
                add(ValueColumn("rated_utc", R.string.values_rated))
            } else {
                add(ValueColumn("hr_coverage", R.string.values_coverage, "%"))
                add(ValueColumn("rest", R.string.morning_resting_hr, "bpm"))
                add(ValueColumn("max", R.string.values_hr_max, "bpm"))
            }
            add(ValueColumn("start_utc", R.string.values_start))
            add(ValueColumn("activity_id", R.string.values_session_id))
        },
        rows, filter = loadRule(series, settings),
    )
}

@Composable
internal fun LoadValues(
    shown: List<LoadDay>, inputs: List<LoadSource>, series: LoadSeries, settings: LoadSettings,
    sets: List<ZoneSet>, today: LocalDate, plan: PlanViewModel,
) {
    Disclosure(stringResource(R.string.values_open)) {
        var sessions by rememberSaveable { mutableStateOf(false) }
        ValueChoices(sessions, false to R.string.load_days, true to R.string.similar_sessions) { sessions = it }
        if (!sessions) {
            Muted(stringResource(R.string.values_average_rule, settings.shortDays, settings.longDays))
            MetricHelp(GlossaryMetric.LOAD_MEAN)
        } else if (series == LoadSeries.SUBJECTIVE) {
            Muted(stringResource(R.string.values_subjective_rule))
            MetricHelp(GlossaryMetric.SUBJECTIVE_LOAD)
        } else {
            Muted(stringResource(R.string.values_trimp_rule, settings.trimp?.a.toString(), settings.trimp?.b.toString()))
            MetricHelp(GlossaryMetric.TRIMP)
        }
        val table = remember(shown, inputs, series, settings, sets, today, sessions) {
            if (sessions) loadSessions(inputs, series, settings, sets, today) else loadDays(shown, inputs, series, settings)
        }
        val types = LocalActivityTypes.current
        if (table.rows.isEmpty()) Muted(stringResource(R.string.values_load_empty, LOAD_SHOWN_DAYS))
        else ValuesTable(table, stringResource(if (series == LoadSeries.SUBJECTIVE) R.string.load_subjective else R.string.load_trimp), plan) { name, value ->
            when (name) {
                "activity" -> types[value]?.name ?: getString(when (value) {
                    "strength" -> R.string.training_strength
                    "combined" -> R.string.values_combined
                    else -> movementName(value)
                })
                "quality" -> getString(when (value) {
                    "ok" -> R.string.action_ok
                    "no_rating" -> R.string.load_no_rating
                    "no_duration" -> R.string.values_no_duration
                    "rest_or_max_implausible" -> R.string.trimp_problem_values
                    "max_estimated" -> R.string.trimp_problem_estimated
                    "no_active_time" -> R.string.trimp_problem_no_time
                    "too_little_hr" -> R.string.values_hr_gaps
                    else -> R.string.unified_missing
                })
                "day_kind" -> getString(dayKindLabel(DayKind.valueOf(value.uppercase())))
                else -> value
            }
        }
    }
}
