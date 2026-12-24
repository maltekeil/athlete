package malteish.athlete.recording

enum class PressureState { ABSENT, FAILED, WAITING, ZERO, INVALID, OK }

internal fun pressureState(hPa: Double?) = when {
    hPa == 0.0 -> PressureState.ZERO
    hPa != null && hPa in 250.0..1100.0 -> PressureState.OK
    else -> PressureState.INVALID
}

data class RunValue(val utcMs: Long, val value: Double, val gapBefore: Boolean = false)

internal const val RUN_GAP_MS = 5_000L
internal const val LIVE_TRACE_MS = 300_000L

/** Bounded display cache, independent of screen lifetime. The journal keeps the complete measurements. */
data class LiveTrace(val points: List<RunValue> = emptyList(), val interrupted: Boolean = true) {
    internal fun add(time: Long, value: Double?): LiveTrace {
        if (value == null || !value.isFinite()) return breakLine()
        val last = points.lastOrNull()
        if (last != null && (time <= last.utcMs || (!interrupted && time / 1000 == last.utcMs / 1000))) return this
        val point = RunValue(time, value, interrupted || last == null || time - last.utcMs > RUN_GAP_MS)
        var first = (points.size - 300).coerceAtLeast(0)
        while (first < points.size && time - points[first].utcMs > LIVE_TRACE_MS) first++
        return LiveTrace(points.subList(first, points.size) + point, false)
    }

    internal fun breakLine() = if (interrupted) this else copy(interrupted = true)
}
