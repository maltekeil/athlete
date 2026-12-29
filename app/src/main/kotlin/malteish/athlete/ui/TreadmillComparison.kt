package malteish.athlete.ui

import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.data.SessionDao
import malteish.athlete.data.SessionEntity
import malteish.athlete.recording.SessionDetails
import malteish.athlete.recording.SessionSummaries
import malteish.athlete.recording.toPoint
import malteish.athlete.ui.chart.ChartCursor
import malteish.athlete.ui.chart.ElapsedTimeAxis
import malteish.athlete.ui.chart.TimeSeriesChart
import malteish.athlete.ui.chart.rememberChartViewport
import malteish.athlete.ui.chart.select
import malteish.athlete.ui.plan.TableCard

@HiltViewModel
class TreadmillViewModel @Inject constructor(private val dao: SessionDao) : ViewModel() {
    internal fun choices(id: String) = dao.observeOtherTreadmillRuns(id)

    internal suspend fun compare(a: SessionDetails, b: SessionEntity): TreadmillPair = withContext(Dispatchers.IO) {
        val events = dao.events(b.id)
        val end = checkNotNull(b.endUtcMs)
        val active = SessionSummaries.timeline(b, events, end).active
        val pulse = dao.hrThrough(b.id, end).map { it.toPoint() }
        check(dao.session(b.id) == b)
        TreadmillPair(
            TreadmillTrace(a.session.startUtcMs, a.endUtcMs, a.active, a.events, a.hr),
            TreadmillTrace(b.startUtcMs, end, active, events, pulse),
        )
    }
}

private fun SessionEntity.stamp() = Format.dateTime(startUtcMs, ZoneId.of(timeZone))

@Composable
internal fun TreadmillComparison(details: SessionDetails, vm: TreadmillViewModel = viewModel()) {
    val current = details.session
    Disclosure(stringResource(R.string.treadmill_compare), summary = stringResource(R.string.treadmill_summary)) {
        val stream = remember(current.id) { vm.choices(current.id) }
        val choices by stream.collectAsStateWithLifecycle(initialValue = null)
        val runs = choices
        if (runs == null) {
            LinearProgressIndicator()
            return@Disclosure
        }
        if (runs.isEmpty()) {
            Muted(stringResource(R.string.treadmill_empty))
            return@Disclosure
        }
        var chosen by rememberSaveable(current.id) { mutableStateOf<String?>(null) }
        var picking by rememberSaveable(current.id) { mutableStateOf(false) }
        val other = if (chosen == null) runs.firstOrNull { it.startUtcMs < current.startUtcMs } ?: runs.first()
            else runs.firstOrNull { it.id == chosen }
        Text(stringResource(R.string.treadmill_a, current.stamp()))
        if (picking || other == null) {
            var limit by rememberSaveable { mutableIntStateOf(8) }
            runs.take(limit).forEach { run ->
                NavigationRow(run.stamp(), Format.duration(checkNotNull(run.endUtcMs) - run.startUtcMs)) {
                    chosen = run.id
                    picking = false
                }
            }
            if (runs.size > limit) TextButton(onClick = { limit += 10 }) { Text(stringResource(R.string.dfa_more)) }
            return@Disclosure
        }
        Text(stringResource(R.string.treadmill_b, other.stamp()))
        TextButton(onClick = { picking = true }) { Text(stringResource(R.string.dfa_change)) }
        key(details, other) {
            val result by produceState<Result<TreadmillPair>?>(null) {
                value = try {
                    Result.success(vm.compare(details, other))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            val pair = result?.getOrNull()
            when {
                result == null -> LinearProgressIndicator()
                pair == null -> Muted(stringResource(R.string.treadmill_error))
                pair.charts.getValue(RunMetric.SPEED).any { it.points.isEmpty() } -> Muted(stringResource(R.string.treadmill_empty))
                else -> TreadmillPlots(pair)
            }
        }
    }
}

@Composable
private fun TreadmillPlots(pair: TreadmillPair) {
    val locale = LocalConfiguration.current.locales[0]
    val viewport = rememberChartViewport(0, pair.duration, 30_000)
    val last = (pair.duration - 1) / 1000 * 1000
    var time by rememberSaveable { mutableLongStateOf(pair.charts.getValue(RunMetric.SPEED).first().points.first().x) }
    fun choose(ms: Long) {
        time = ms.coerceIn(0L, last) / 1000 * 1000
        viewport.show(time)
    }
    val cursor = ChartCursor(time, ::choose, { choose(time + it * 1000L) })
    val labels = listOf(stringResource(R.string.treadmill_speed), stringResource(R.string.treadmill_grade), stringResource(R.string.signals_hr))
    val units = listOf("km/h", "%", stringResource(R.string.unit_bpm))
    Muted(stringResource(R.string.treadmill_explain))
    for ((metric, lines) in pair.charts) {
        val label = labels[metric.ordinal]
        val unit = units[metric.ordinal]
        if (lines.all { it.points.isEmpty() }) {
            Muted(stringResource(R.string.treadmill_missing, label))
            continue
        }
        val selection = select(lines, time)
        fun reading(index: Int) = selection.hit(index)?.let { String.format(locale, "%.1f", it.point.y) } ?: "–"
        val text = "$label · ${Format.duration(time)} · A ${reading(0)} · B ${reading(1)} $unit"
        Text(text)
        TimeSeriesChart(lines, viewport, ElapsedTimeAxis(0), unit, text, tooltip = { emptyList() }, cursor = cursor)
    }
    val windowLabels = buildList {
        add(stringResource(R.string.dfa_from))
        add(stringResource(R.string.dfa_to))
        for (index in labels.indices) {
            add("A ${labels[index]} (${units[index]})")
            add("B ${labels[index]} (${units[index]})")
            add(stringResource(R.string.treadmill_coverage, labels[index]))
        }
    }
    TableCard(
        stringResource(R.string.treadmill_windows), pair.windows, "treadmill-comparison.csv", viewModel(),
        headers = windowLabels, description = stringResource(R.string.treadmill_window_hint),
    ) { _, column, value ->
        if (column < 2) value?.toLongOrNull()?.let { Format.duration(it) } ?: "–" else value ?: "–"
    }
}
