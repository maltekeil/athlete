package malteish.athlete.ui.training

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale
import kotlin.math.roundToInt
import malteish.athlete.R
import malteish.athlete.hrv.Dfa
import malteish.athlete.hrv.DfaEstimate
import malteish.athlete.hrv.DfaProblem
import malteish.athlete.hrv.DfaQuality
import malteish.athlete.hrv.DfaResult
import malteish.athlete.hrv.DfaWindow
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.TableColumn
import malteish.athlete.plan.TableCsv
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.LocalTheme
import malteish.athlete.ui.MetricRow
import malteish.athlete.ui.Muted
import malteish.athlete.ui.SectionHeading
import malteish.athlete.ui.chart.ChartPoint
import malteish.athlete.ui.chart.ChartSeries
import malteish.athlete.ui.chart.ChartZone
import malteish.athlete.ui.chart.ElapsedTimeAxis
import malteish.athlete.ui.chart.SeriesEmphasis
import malteish.athlete.ui.chart.SeriesStyle
import malteish.athlete.ui.chart.TimeSeriesChart
import malteish.athlete.ui.chart.rememberChartViewport
import malteish.athlete.ui.chart.yScale
import malteish.athlete.ui.plan.TableCard

@StringRes
private fun DfaQuality.label() = when (this) {
    DfaQuality.GOOD -> R.string.dfa_good
    DfaQuality.CAUTION -> R.string.dfa_caution
    DfaQuality.NOISY -> R.string.dfa_noisy
    DfaQuality.GAP -> R.string.dfa_gap
    DfaQuality.SHORT -> R.string.dfa_short
    DfaQuality.FLAT -> R.string.dfa_flat
}

@Composable
internal fun DfaOutput(result: DfaResult, recording: DfaRecording, from: Long, to: Long, ramp: Boolean) {
    val origin = recording.start
    val windows = result.windows
    val usable = windows.count { it.quality == DfaQuality.GOOD }
    val caution = windows.count { it.quality == DfaQuality.CAUTION }
    if (usable + caution > 0) {
        SectionHeading(stringResource(R.string.dfa_chart))
        DfaChart(windows, origin, from, to, recording.stageMarkers(from, to))
        Muted(stringResource(R.string.dfa_chart_hint))
    }
    SectionHeading(stringResource(R.string.dfa_quality))
    Text(stringResource(R.string.dfa_count, usable, windows.size), style = MaterialTheme.typography.titleSmall)
    for (q in DfaQuality.entries) {
        val count = windows.count { it.quality == q }
        if (q != DfaQuality.GOOD && count > 0) {
            MetricRow(stringResource(q.label()), count.toString(), metric = GlossaryMetric.DFA)
        }
    }
    if (usable + caution == 0) Muted(stringResource(R.string.dfa_unusable))
    if (ramp) {
        SectionHeading(stringResource(R.string.dfa_estimates))
        Muted(stringResource(R.string.dfa_uncertainty))
        Estimate(stringResource(R.string.dfa_hrvt1), result.first)
        Estimate(stringResource(R.string.dfa_hrvt2), result.second)
        DfaZoneOffer(result.first.bpm?.roundToInt(), result.second.bpm?.roundToInt(), recording.session)
    } else if (usable > 0) {
        Muted(stringResource(R.string.dfa_curve_only))
    }
    Disclosure(stringResource(R.string.dfa_windows)) {
        val table = remember(windows, origin, from, to) { dfaTable(windows, origin, from, to) }
        val labels = DfaQuality.entries.map { stringResource(it.label()) }
        val locale = LocalConfiguration.current.locales[0]
        TableCard(
            stringResource(R.string.dfa_chart), table, "dfa-alpha1.csv", viewModel(),
            description = stringResource(R.string.dfa_method),
            headers = listOf(
                stringResource(R.string.dfa_time_range), "α1", stringResource(R.string.dfa_mean_hr),
                "NN", stringResource(R.string.dfa_artifacts), stringResource(R.string.dfa_quality),
            ),
            cell = { i, c, v ->
                val w = windows[i]
                when (c) {
                    0 -> w.elapsedRange(origin)
                    1 -> w.alpha?.let { String.format(locale, "%.3f", it) }
                    2 -> w.meanPulseText(locale)
                    4 -> w.artifactPercent?.let { Format.share(it, locale) }
                    5 -> labels[w.quality.ordinal]
                    else -> v
                } ?: "–"
            },
        )
    }
}

@Composable
private fun Estimate(title: String, e: DfaEstimate) {
    val bpm = e.bpm
    MetricRow(
        title,
        if (bpm != null) stringResource(R.string.dfa_bpm, bpm.roundToInt()) else "–",
        metric = GlossaryMetric.DFA_THRESHOLD,
    )
    val problem = e.problem
    if (problem == null) {
        Muted(stringResource(R.string.dfa_fit, e.windowCount, e.rSquared!!))
    } else {
        Muted(stringResource(when (problem) {
            DfaProblem.QUALITY -> R.string.dfa_insufficient
            DfaProblem.NOT_REACHED -> R.string.dfa_missed
            DfaProblem.AMBIGUOUS -> R.string.dfa_ambiguous
            DfaProblem.TREND -> R.string.dfa_trend
        }))
    }
}

/** Keep the pulse scale stable during time zoom and avoid magnifying sub-bpm fluctuations. */
internal fun dfaPulseSeries(points: List<DfaWindow>, unit: String): ChartSeries {
    val pulse = points.mapNotNull { window -> window.meanBpm?.let { ChartPoint(window.midMs, it) } }
    val low = pulse.minOfOrNull { it.y } ?: 0.0
    val high = pulse.maxOfOrNull { it.y } ?: 0.0
    val padding = ((10.0 - (high - low)) / 2).coerceAtLeast(0.0)
    return ChartSeries(unit, pulse, Dfa.STEP_MS, rightAxis = yScale(low - padding, high + padding))
}

internal fun DfaWindow.meanPulseText(locale: Locale): String? =
    meanBpm?.let { String.format(locale, "%.1f", it) }

internal fun DfaWindow.elapsedRange(origin: Long): String {
    val centre = midMs - origin
    return Format.duration(centre - Dfa.WINDOW_MS / 2) + "–" + Format.duration(centre + Dfa.WINDOW_MS / 2)
}

/** Live and retrospective views use the same time axis for both measurements. */
@Composable
internal fun DfaChart(windows: List<DfaWindow>, origin: Long, from: Long, to: Long, stages: List<Long> = emptyList()) {
    val locale = LocalConfiguration.current.locales[0]
    val labels = DfaQuality.entries.map { stringResource(it.label()) }
    val bpm = stringResource(R.string.unit_bpm)
    val points = remember(windows) { windows.filter { it.alpha != null } }
    val series = remember(points, origin, from, to, locale, bpm) {
        fun guide(name: String, cut: Double) = ChartSeries(
            String.format(locale, "%s · %.2f", name, cut),
            listOf(ChartPoint(origin + from, cut), ChartPoint(origin + to, cut)),
            to - from, emphasis = SeriesEmphasis.SECONDARY, selectable = false, dashed = true, showLabel = true,
        )
        listOf(
            ChartSeries("α1", points.map { ChartPoint(it.midMs, it.alpha!!) }, Dfa.STEP_MS),
            dfaPulseSeries(points, bpm),
            guide("α1", Dfa.FIRST), guide("α1", Dfa.SECOND),
            ChartSeries(
                labels[DfaQuality.CAUTION.ordinal],
                points.filter { it.quality == DfaQuality.CAUTION }.map { ChartPoint(it.midMs, it.alpha!!) },
                Dfa.STEP_MS, style = SeriesStyle.POINTS, emphasis = SeriesEmphasis.MARKER, selectable = false,
            ),
        )
    }
    val palette = LocalTheme.current.palette
    val zones = remember(palette) {
        listOf(
            ChartZone(Dfa.FIRST, Double.POSITIVE_INFINITY, palette.chartEasy),
            ChartZone(Dfa.SECOND, Dfa.FIRST, palette.chartMiddle),
            ChartZone(Double.NEGATIVE_INFINITY, Dfa.SECOND, palette.chartHard),
        )
    }
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val chartHeight = with(LocalDensity.current) { windowHeight.toDp() * 0.40f }
    val viewport = rememberChartViewport(origin + from, origin + to, 30_000L)
    val corrected = stringResource(R.string.dfa_window_corrections)
    Muted(stringResource(R.string.dfa_chart_axes))
    if (stages.isNotEmpty()) Muted(stringResource(R.string.dfa_stage_lines))
    TimeSeriesChart(
        height = chartHeight.coerceIn(260.dp, 460.dp),
        zones = zones,
        markers = stages,
        series = series,
        viewport = viewport,
        xAxis = ElapsedTimeAxis(origin),
        yUnit = "α1",
        description = stringResource(R.string.dfa_chart),
        tooltip = { selection ->
            val w = selection.hit(0)?.let { points.getOrNull(it.pointIndex) }
            if (w == null) emptyList() else listOfNotNull(
                w.elapsedRange(origin),
                String.format(locale, "α1 %.3f · Ø %s %s", w.alpha, w.meanPulseText(locale) ?: "–", bpm),
                w.artifactPercent?.let { String.format(locale, corrected, Format.share(it, locale)) },
                labels[w.quality.ordinal],
            )
        },
    )
    Row {
        for (minutes in listOf(1, 5, 10)) {
            val span = minutes * 60_000L
            TextButton(
                enabled = viewport.domain.span >= span,
                onClick = {
                    val centre = if (viewport.isZoomed) viewport.visible.run { start + this.span / 2 }
                        else (points.lastOrNull()?.midMs ?: viewport.domain.end) - span / 2
                    viewport.showSpan(span, centre)
                },
            ) { Text(stringResource(R.string.dfa_zoom_minutes, minutes)) }
        }
    }
}

internal fun dfaTable(windows: List<DfaWindow>, origin: Long, from: Long, to: Long) = DataTable(
    view = "dfa-alpha1-v${Dfa.VERSION}",
    columns = listOf(
        TableColumn("midpoint", "ms"), TableColumn("alpha1"), TableColumn("heart_rate", "bpm"),
        TableColumn("nn_count"), TableColumn("artifacts", "%"), TableColumn("quality"),
    ),
    rows = windows.map { w ->
        listOf(
            (w.midMs - origin).toString(), TableCsv.number(w.alpha, 5), TableCsv.number(w.meanBpm),
            w.beatCount.toString(), TableCsv.number(w.artifactPercent), w.quality.name,
        )
    },
    timeBase = "Elapsed milliseconds from recording start, including pauses. Times mark window centres.",
    filter = "Range [$from, $to) ms. Window 120 s, step 5 s. Only GOOD windows eligible for fitting.",
    gaps = "Blank alpha1 if unavailable. CAUTION marks 3–5% changed intervals. See quality per window.",
)
