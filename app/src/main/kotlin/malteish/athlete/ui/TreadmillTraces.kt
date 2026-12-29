package malteish.athlete.ui

import java.time.Instant
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.TableColumn
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.HrPoint
import malteish.athlete.recording.Interval
import malteish.athlete.recording.MachineSource
import malteish.athlete.recording.machineSample
import malteish.athlete.ui.chart.ChartPoint
import malteish.athlete.ui.chart.ChartSeries
import malteish.athlete.ui.chart.SeriesEmphasis

internal enum class RunMetric(val field: String, val unit: String) {
    SPEED("speed", "km/h"), GRADE("grade", "%"), PULSE("pulse", "bpm"),
}

/** A second with several packets counts once. Keep empty seconds empty, even inside a short gap. */
private class Second(val interval: Interval) {
    var sum = 0.0
    var count = 0
}

internal class TreadmillTrace(
    val startMs: Long,
    val endMs: Long,
    active: List<Interval>,
    events: List<SessionEventEntity>,
    pulse: List<HrPoint>,
) {
    val duration = endMs - startMs
    val values: Map<RunMetric, List<ChartPoint>>

    init {
        val samples = RunMetric.entries.associateWith { sortedMapOf<Long, Second>() }
        fun add(metric: RunMetric, time: Long, value: Double?) {
            if (value == null || time !in startMs until endMs) return
            val span = active.firstOrNull { time in it } ?: return
            val elapsed = (time - startMs) / 1000 * 1000
            val bucket = samples.getValue(metric).getOrPut(elapsed) { Second(span) }
            bucket.sum += value
            bucket.count++
        }
        for (event in events) {
            val sample = event.machineSample() ?: continue
            if (sample.source != MachineSource.TREADMILL) continue
            add(RunMetric.SPEED, event.utcMs, sample.speedMps?.times(3.6))
            add(RunMetric.GRADE, event.utcMs, sample.gradePercent)
        }
        for (point in pulse) {
            if (point.valid && point.contact != false && point.bpm > 0) add(RunMetric.PULSE, point.utcMs, point.bpm.toDouble())
        }
        values = samples.mapValues { (_, buckets) ->
            var last: Interval? = null
            buckets.map { (x, second) ->
                val gap = last != null && last != second.interval
                last = second.interval
                ChartPoint(x, second.sum / second.count, gap)
            }
        }
    }
}

internal class TreadmillPair(a: TreadmillTrace, b: TreadmillTrace) {
    val duration = maxOf(a.duration, b.duration)
    val charts = RunMetric.entries.associateWith { metric ->
        listOf(
            ChartSeries("A", a.values.getValue(metric), 1000),
            ChartSeries("B", b.values.getValue(metric), 1000, emphasis = SeriesEmphasis.SECONDARY, dashed = true),
        )
    }

    /** Fixed elapsed windows, never inferred stages. Each metric uses exactly the same seconds on both sides. */
    val windows: DataTable
    init {
        val windowMs = 120_000L
        val commonEnd = minOf(a.duration, b.duration) / 1000 * 1000
        val rows = sortedMapOf<Long, MutableList<String?>>()
        for ((metric, lines) in charts) {
            val other = lines[1].points.associate { it.x to it.y }
            val paired = lines[0].points.filter { it.x < commonEnd && it.x in other }
            for ((start, points) in paired.groupBy { it.x / windowMs * windowMs }) {
                val row = rows.getOrPut(start) {
                    MutableList<String?>(2 + 3 * RunMetric.entries.size) { null }.apply {
                        this[0] = start.toString()
                        this[1] = minOf(commonEnd, start + windowMs).toString()
                    }
                }
                val offset = 2 + 3 * metric.ordinal
                row[offset] = TableCsv.number(points.map { it.y }.average())
                row[offset + 1] = TableCsv.number(points.map { other.getValue(it.x) }.average())
                row[offset + 2] = points.size.toString()
            }
        }
        windows = DataTable(
            view = "treadmill-comparison",
            columns = listOf(TableColumn("from", "ms"), TableColumn("until", "ms")) + RunMetric.entries.flatMap {
                listOf(TableColumn("A_${it.field}", it.unit), TableColumn("B_${it.field}", it.unit), TableColumn("${it.field}_coverage", "s"))
            },
            rows = rows.values.toList(),
            timeBase = "Elapsed from A ${Instant.ofEpochMilli(a.startMs)} and B ${Instant.ofEpochMilli(b.startMs)}, including pauses",
            filter = "120 s windows through the shorter run, end exclusive. Measured values only, averaged per second then per window.",
            gaps = "Only seconds observed in both runs per metric. Missing values and empty windows omitted. No interpolation.",
        )
    }
}
