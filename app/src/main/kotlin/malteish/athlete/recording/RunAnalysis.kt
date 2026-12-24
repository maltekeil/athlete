package malteish.athlete.recording

import kotlin.math.abs
import kotlin.math.pow
import malteish.athlete.data.SessionEventEntity

/** See docs/methods/run-review.md. One vertical datum throughout each review. */
internal enum class HeightSource(val thresholdM: Double) { PRESSURE(3.0), GPS_MSL(10.0), GPS_ELLIPSOID(10.0) }

internal data class HeightProfile(
    val source: HeightSource,
    val points: List<RunValue>,
    val ascentM: Double,
    val descentM: Double,
    val coveredMs: Long,
)

internal data class RunAnalysis(
    val activeMs: Long,
    val marks: List<LapMark>,
    val laps: List<Lap>,
    val pace: List<RunValue>,
    val height: HeightProfile?,
    val pressure: List<RunValue>,
    val rawPressure: List<SessionEventEntity>,
    val pressureState: PressureState?,
)

/** Null samples and boundaries invalidate the line, including gaps shorter than the timeout. */
private class TraceBuilder {
    val points = mutableListOf<RunValue>()
    private var interrupted = true

    fun breakLine() { interrupted = true }

    fun add(t: Long, value: Double?) {
        if (value == null || !value.isFinite()) return breakLine()
        val previous = points.lastOrNull()
        if (previous != null && previous.utcMs >= t) return breakLine()
        points += RunValue(t, value, interrupted || previous == null || t - previous.utcMs > RUN_GAP_MS)
        interrupted = false
    }
}

internal fun analyseRun(d: SessionDetails): RunAnalysis {
    val start = d.session.startUtcMs
    val end = d.endUtcMs
    val active = d.active.mapNotNull {
        val clipped = Interval(maxOf(it.startMs, start), minOf(it.endMs, end))
        if (clipped.lengthMs > 0) clipped else null
    }
    val events = d.events.filter { it.utcMs in start..end }
    val marks = events.lapMarks(active, end)
    val (pressure, rawPressure, state) = pressureSeries(events, active)
    val pace = TraceBuilder()
    val msl = TraceBuilder()
    val ellipsoid = TraceBuilder()
    val track = TrackBuilder(d.sport)
    for (segment in d.track?.segments.orEmpty()) {
        var previousSpan: Interval? = null
        var lastFix: Fix? = null
        for (fix in segment) {
            val t = fix.utcMs
            val span = active.firstOrNull { t in it.startMs..it.endMs } ?: continue
            if (previousSpan !== span || lastFix == null || t - lastFix.utcMs > RUN_GAP_MS) {
                track.breakSegment()
                pace.breakLine()
                msl.breakLine()
                ellipsoid.breakLine()
            }
            previousSpan = span
            lastFix = fix
            track.add(fix, active = true)
            val speed = track.currentSpeedMps(t)?.takeIf { it <= d.sport.maxPlausibleSpeedMps }
            pace.add(t, paceSecondsPerKm(speed))
            msl.add(t, fix.altitudeMslM)
            ellipsoid.add(t, fix.ellipsoidAltitudeM)
        }
    }
    val height = heightProfile(pressure, HeightSource.PRESSURE)
        ?: listOfNotNull(
            heightProfile(msl.points, HeightSource.GPS_MSL),
            heightProfile(ellipsoid.points, HeightSource.GPS_ELLIPSOID),
        ).maxByOrNull { it.coveredMs }
    val measured = when {
        d.track == null -> events.lastMachineSample()?.distanceM ?: 0.0
        d.track.segments.any { it.lastOrNull()?.utcMs?.let { time -> time > end } == true } -> track.measuredM
        else -> (d.track.distanceM - d.track.bridgedDistanceM).coerceAtLeast(0.0)
    }
    val finish = LapMark(end, active.totalMs(), measured)
    return RunAnalysis(
        finish.activeMs, marks, laps(marks, finish, active, d.hr),
        pace.points, height, pressure, rawPressure, state,
    )
}

private data class PressureSeries(
    val filtered: List<RunValue>, val raw: List<SessionEventEntity>, val state: PressureState?,
)

private fun pressureSeries(
    events: List<SessionEventEntity>, active: List<Interval>,
): PressureSeries {
    val trace = TraceBuilder()
    val raw = mutableListOf<SessionEventEntity>()
    var previous: Interval? = null
    var state: PressureState? = null
    var zero = false
    var invalid = false
    for (row in events) {
        when (row.type) {
            EventType.PRESSURE_STATUS.name -> {
                state = PressureState.entries.firstOrNull { it.name == row.detail }
                trace.breakLine()
            }
            EventType.PRESSURE_SAMPLE.name -> {
                val span = active.firstOrNull { row.utcMs in it.startMs..it.endMs } ?: continue
                raw += row
                if (previous !== span) trace.breakLine()
                previous = span
                val value = row.detail?.toDoubleOrNull()
                when (pressureState(value)) {
                    PressureState.OK -> trace.add(row.utcMs, value)
                    PressureState.ZERO -> { zero = true; trace.breakLine() }
                    else -> { invalid = true; trace.breakLine() }
                }
            }
        }
    }
    val result = when {
        trace.points.isNotEmpty() -> PressureState.OK
        invalid -> PressureState.INVALID
        zero -> PressureState.ZERO
        else -> state
    }
    return PressureSeries(trace.points, raw, result)
}

/**
 * v1. A centred 3-sample median rejects isolated spikes. Report only observed changes within a run
 * of samples, with a direction reversal required to exceed the dead band. No baseline crosses a gap.
 */
internal fun heightProfile(values: List<RunValue>, source: HeightSource): HeightProfile? {
    val filtered = mutableListOf<RunValue>()
    var up = 0.0
    var down = 0.0
    var covered = 0L
    var reference = 0.0
    var extreme = 0.0
    var direction = 0
    var newSegment = true
    val threshold = source.thresholdM
    for (i in 1 until values.lastIndex) {
        val a = values[i - 1]
        val b = values[i]
        val c = values[i + 1]
        if (b.gapBefore || c.gapBefore || b.utcMs - a.utcMs !in 1..RUN_GAP_MS || c.utcMs - b.utcMs !in 1..RUN_GAP_MS) {
            newSegment = true
            continue
        }
        val median = b.value.coerceIn(minOf(a.value, c.value), maxOf(a.value, c.value))
        if (newSegment) reference = median
        fun height() = if (source == HeightSource.PRESSURE) 44330.0 * (1.0 - (median / reference).pow(1.0 / 5.255))
            else median
        var y = height()
        val previous = filtered.lastOrNull()
        if (!newSegment && previous != null) {
            val dt = b.utcMs - previous.utcMs
            if (abs(y - previous.value) > threshold + 5.0 * dt / 1000.0) {
                newSegment = true
                reference = median
                y = height()
            } else {
                covered += dt
                val delta = y - extreme
                if (delta >= threshold || (direction > 0 && delta > 0)) {
                    up += delta
                    extreme = y
                    direction = 1
                } else if (delta <= -threshold || (direction < 0 && delta < 0)) {
                    down -= delta
                    extreme = y
                    direction = -1
                }
            }
        }
        if (newSegment) {
            extreme = y
            direction = 0
        }
        filtered += RunValue(b.utcMs, y, newSegment)
        newSegment = false
    }
    return if (covered > 0) HeightProfile(source, filtered, up, down, covered) else null
}
