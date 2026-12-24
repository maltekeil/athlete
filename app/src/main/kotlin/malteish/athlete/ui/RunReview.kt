package malteish.athlete.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.recording.EventType
import malteish.athlete.recording.HeightSource
import malteish.athlete.recording.LIVE_TRACE_MS
import malteish.athlete.recording.Lap
import malteish.athlete.recording.LapMark
import malteish.athlete.recording.LiveState
import malteish.athlete.recording.PressureState
import malteish.athlete.recording.RUN_GAP_MS
import malteish.athlete.recording.RunAnalysis
import malteish.athlete.recording.RunValue
import malteish.athlete.recording.SessionDetails
import malteish.athlete.recording.analyseRun
import malteish.athlete.ui.chart.ChartBand
import malteish.athlete.ui.chart.ChartPoint
import malteish.athlete.ui.chart.ChartSeries
import malteish.athlete.ui.chart.ElapsedTimeAxis
import malteish.athlete.ui.chart.rememberChartViewport
import malteish.athlete.ui.chart.TimeSeriesChart

@Composable
internal fun RunReview(d: SessionDetails) {
    val outdoor = d.session.outdoor || d.track != null
    if (!outdoor && d.events.none { it.type == EventType.LAP.name && it.utcMs <= d.endUtcMs }) return
    // Replacing a corrected session must also replace selections into the old rows.
    val review by key(d) {
        produceState<RunAnalysis?>(initialValue = null) {
            value = withContext(Dispatchers.Default) { analyseRun(d) }
        }
    }
    val data = review ?: return
    key(d.session.id, d.endUtcMs) {
        if (data.laps.isNotEmpty()) {
            Disclosure(
                stringResource(R.string.run_laps), summary = stringResource(R.string.run_mark_count, data.marks.size),
                icon = R.drawable.ic_flag,
            ) {
                Muted(stringResource(if (outdoor) R.string.run_lap_method else R.string.run_lap_method_indoor))
                MetricHelp(GlossaryMetric.LAP)
                var count by rememberSaveable { mutableIntStateOf(10) }
                for (lap in data.laps.take(count)) {
                    LapRow(lap)
                    HorizontalDivider()
                }
                if (count < data.laps.size) TextButton(onClick = { count += 10 }) { Text(stringResource(R.string.run_more_laps)) }
                Disclosure(stringResource(R.string.run_table)) {
                    ValuesTable(remember(data) { lapValues(data.laps) }, stringResource(R.string.run_laps))
                }
            }
        }
        if (outdoor) {
            val profile = data.height
            val summary = profile?.let {
                stringResource(R.string.run_change, it.ascentM.roundToInt(), it.descentM.roundToInt())
            } ?: stringResource(R.string.run_no_height)
            Disclosure(stringResource(R.string.run_profile), summary = summary, icon = R.drawable.ic_trend) {
                val zone = remember(d) { runCatching { ZoneId.of(d.session.timeZone) }.getOrDefault(ZoneId.systemDefault()) }
                val start = d.session.startUtcMs
                val bands = remember(d) { pausedBands(d, d.endUtcMs).filter { it.startX < d.endUtcMs }.map { it.copy(endX = minOf(it.endX, d.endUtcMs)) } }
                RunChart(
                    buildList {
                        if (data.pace.isNotEmpty()) add(RunChannel.PACE)
                        if (profile != null) add(RunChannel.HEIGHT)
                        if (data.rawPressure.isNotEmpty()) add(RunChannel.PRESSURE)
                    },
                    start, start, d.endUtcMs, zone, data.marks, bands, data,
                ) { channel ->
                    when (channel) {
                        RunChannel.PACE -> data.pace
                        RunChannel.HEIGHT -> profile?.points.orEmpty()
                        RunChannel.PRESSURE -> data.pressure
                        RunChannel.PULSE -> emptyList()
                    }
                }
                if (profile != null) {
                    MetricRow(stringResource(R.string.run_ascent), "${profile.ascentM.roundToInt()} m", metric = GlossaryMetric.ASCENT)
                    MetricRow(stringResource(R.string.run_descent), "${profile.descentM.roundToInt()} m", metric = GlossaryMetric.DESCENT)
                    Muted(stringResource(R.string.run_coverage, Format.duration(profile.coveredMs), Format.duration(data.activeMs)))
                    Muted(stringResource(heightSource(profile.source)))
                } else {
                    Muted(stringResource(R.string.run_no_height))
                    MetricHelp(GlossaryMetric.ELEVATION)
                }
                if (data.pace.isEmpty()) {
                    Muted(stringResource(R.string.run_no_pace))
                    MetricHelp(GlossaryMetric.PACE)
                }
                if (data.pressure.isEmpty()) {
                    Muted(stringResource(pressureMessage(data.pressureState)))
                    if (data.rawPressure.isEmpty()) MetricHelp(GlossaryMetric.PRESSURE)
                }
            }
        }
    }
}

@Composable
internal fun LapRow(lap: Lap) {
    val locale = LocalConfiguration.current.locales[0]
    val title = if (lap.tail) stringResource(R.string.run_tail) else stringResource(R.string.run_lap_title, lap.number)
    Text(
        "$title · " + Format.duration(lap.activeMs), modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.titleLarge.tabular(),
    )
    val details = listOfNotNull(
        lap.distanceM?.let { if (it < 1000) "${it.roundToInt()} m" else Format.distanceKm(it, locale) + " km" },
        lap.pace?.let { Format.pace(it) + " min/km" },
        lap.averageBpm?.let { "Ø $it " + stringResource(R.string.unit_bpm) },
    )
    if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.titleMedium.tabular())
}

internal enum class RunChannel(@param:StringRes val label: Int, val unit: String) {
    PACE(R.string.run_pace, "s/km"),
    HEIGHT(R.string.run_height, "m"),
    PRESSURE(R.string.run_pressure, "hPa"),
    PULSE(R.string.detail_hr_curve, "bpm");

    fun format(value: Double, locale: Locale, unitLabel: String) = when (this) {
        PACE -> Format.pace(value) + " min/km"
        PULSE -> "${value.roundToInt()} $unitLabel"
        HEIGHT, PRESSURE -> String.format(locale, "%.1f %s", value, unit)
    }
}

@StringRes
private fun heightSource(source: HeightSource) = when (source) {
    HeightSource.PRESSURE -> R.string.run_relative
    HeightSource.GPS_MSL -> R.string.run_msl
    HeightSource.GPS_ELLIPSOID -> R.string.run_ellipsoid
}

@StringRes
private fun pressureMessage(state: PressureState?) = when (state) {
    PressureState.ZERO -> R.string.run_zero_pressure
    PressureState.ABSENT -> R.string.run_no_sensor
    PressureState.FAILED -> R.string.run_failed_pressure
    PressureState.INVALID -> R.string.run_invalid_pressure
    else -> R.string.run_no_pressure
}

@Composable
internal fun PressureStatus(live: LiveState, now: Long) {
    val last = live.pressureTrace.points.lastOrNull()
    val state = live.pressureState
    val current = last != null && !live.pressureTrace.interrupted && now - last.utcMs in -1000L..RUN_GAP_MS
    val label = when {
        current -> stringResource(R.string.run_pressure) + " · " +
            RunChannel.PRESSURE.format(last.value, LocalConfiguration.current.locales[0], "hPa")
        state == PressureState.WAITING || state == null -> stringResource(R.string.run_waiting_pressure)
        state == PressureState.ZERO -> stringResource(R.string.run_recent_zero)
        else -> stringResource(pressureMessage(state))
    }
    Muted(label)
}

@Composable
internal fun LiveRunHistory(live: LiveState, now: Long) {
    val start = maxOf(live.startUtcMs, now - LIVE_TRACE_MS)
    val choices = buildList {
        if (live.pulseTrace.points.lastOrNull()?.utcMs?.let { it >= start } == true) add(RunChannel.PULSE)
        if (live.paceTrace.points.lastOrNull()?.utcMs?.let { it >= start } == true) add(RunChannel.PACE)
        if (live.pressureTrace.points.lastOrNull()?.utcMs?.let { it >= start } == true) add(RunChannel.PRESSURE)
    }
    Text(stringResource(R.string.run_recent), style = MaterialTheme.typography.titleMedium)
    if (choices.isEmpty()) Muted(stringResource(if (live.outdoor) R.string.run_history_wait else R.string.run_history_indoor))
    RunChart(choices, live.startUtcMs, start, now, ZoneId.systemDefault(), live.laps) {
        val trace = when (it) {
            RunChannel.PULSE -> live.pulseTrace
            RunChannel.PACE -> live.paceTrace
            RunChannel.PRESSURE -> live.pressureTrace
            RunChannel.HEIGHT -> return@RunChart emptyList()
        }
        trace.points.filter { value -> value.utcMs in start..now }
    }
    if (live.outdoor) PressureStatus(live, now)
}

@Composable
private fun RunChart(
    choices: List<RunChannel>, origin: Long, start: Long, end: Long, zone: ZoneId, marks: List<LapMark>,
    bands: List<ChartBand> = emptyList(), review: RunAnalysis? = null,
    values: (RunChannel) -> List<RunValue>,
) {
    if (choices.isEmpty()) return
    var selection by rememberSaveable { mutableStateOf(choices.first()) }
    val channel = selection.takeIf { it in choices } ?: choices.first()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { option ->
            ChoiceChip(channel == option, onClick = { selection = option }, label = { Text(stringResource(option.label)) })
        }
    }
    val label = stringResource(channel.label)
    val unit = if (channel == RunChannel.PULSE) stringResource(R.string.unit_bpm) else channel.unit
    val points = values(channel)
    val res = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val source = stringResource(when (channel) {
        RunChannel.PULSE -> R.string.tip_source_strap
        RunChannel.PACE -> if (review == null) R.string.run_live_pace else R.string.run_gps_method
        RunChannel.HEIGHT -> heightSource(checkNotNull(review?.height).source)
        RunChannel.PRESSURE -> R.string.run_pressure_method
    })
    val viewport = rememberChartViewport(start, end, minSpan = 10_000L)
    val axis = remember(origin) { ElapsedTimeAxis(origin) }
    val markers = remember(marks) { marks.map { it.utcMs } }
    fun tooltip(t: Long, value: Double?) = listOfNotNull(
        if (value != null) channel.format(value, locale, unit) else res.getString(R.string.tip_gap),
        res.getString(R.string.tip_time, Format.duration(t - origin), Format.time(t, zone)),
        when {
            marks.isEmpty() -> null
            review != null && t > marks.last().utcMs -> res.getString(R.string.run_tail)
            else -> res.getString(R.string.run_lap_title, markers.count { it < t } + 1)
        },
        source,
    )
    if (points.size == 1) {
        val point = points.single()
        Text(tooltip(point.utcMs, point.value).joinToString(" · "))
    } else if (points.isNotEmpty()) {
        val series = remember(channel, points, label) {
            listOf(ChartSeries(label, points.map { ChartPoint(it.utcMs, it.value, it.gapBefore) }, maxGapX = RUN_GAP_MS))
        }
        key(channel) {
            TimeSeriesChart(
                series, viewport, axis, unit,
                description = stringResource(
                    R.string.run_range, label, channel.format(points.minOf { it.value }, locale, unit),
                    channel.format(points.maxOf { it.value }, locale, unit),
                ),
                bands = bands, markers = markers,
                tooltip = {
                    val point = it.hit(0)?.point
                    tooltip(point?.x ?: it.x, point?.y)
                },
            )
        }
    }
    if (review != null) {
        if (channel != RunChannel.HEIGHT && points.isNotEmpty()) Muted(source)
        MetricHelp(when (channel) {
            RunChannel.PACE -> GlossaryMetric.PACE
            RunChannel.HEIGHT -> GlossaryMetric.ELEVATION
            RunChannel.PRESSURE -> GlossaryMetric.PRESSURE
            RunChannel.PULSE -> GlossaryMetric.HR
        })
        Disclosure(stringResource(R.string.run_table)) {
            var raw by rememberSaveable(channel) { mutableStateOf(points.isEmpty()) }
            if (channel == RunChannel.PRESSURE && points.isNotEmpty()) {
                ValueChoices(raw, false to R.string.signals_filtered, true to R.string.signals_raw) { raw = it }
            }
            val table by key(channel, review, raw) {
                produceState<DetailValues?>(null) {
                    value = withContext(Dispatchers.Default) {
                        if (raw && channel == RunChannel.PRESSURE) rawPressureValues(review.rawPressure, origin)
                        else runValues(channel, points, origin, review.height?.source)
                    }
                }
            }
            table?.let { ValuesTable(it, label) { name, value -> if (name == "gap_before") yesNo(value) else value } }
        }
    }
}
