package malteish.athlete.recording

import malteish.athlete.data.SessionEventEntity

/** A lap boundary records the two cumulative counters at the time of the tap. */
data class LapMark(val utcMs: Long, val activeMs: Long, val measuredM: Double)

internal data class Lap(
    val number: Int,
    val activeMs: Long,
    val distanceM: Double?,
    val averageBpm: Int? = null,
    val tail: Boolean = false,
) {
    val pace: Double? get() = if (activeMs <= 0) null else distanceM?.let { paceSecondsPerKm(it * 1000 / activeMs) }
}

internal fun LapMark.lapSince(previous: LapMark?, number: Int) = Lap(
    number,
    (activeMs - (previous?.activeMs ?: 0L)).coerceAtLeast(0),
    (measuredM - (previous?.measuredM ?: 0.0)).takeIf { it.isFinite() && it > 0 },
)

/** A gap bridge may cross several marks. It is never assigned to any individual lap. */
internal val TrackBuilder.measuredM get() = (distanceM - bridgedDistanceM).coerceAtLeast(0.0)

internal fun List<SessionEventEntity>.lapMarks(active: List<Interval>, endUtcMs: Long): List<LapMark> = buildList {
    for (row in this@lapMarks) {
        if (row.type != EventType.LAP.name || row.utcMs > endUtcMs) continue
        val t = row.utcMs
        if (active.none { t in it.startMs..it.endMs }) continue
        val activeMs = active.sumOf { (minOf(t, it.endMs) - it.startMs).coerceAtLeast(0L) }
        val measuredM = row.detail?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        if (activeMs > (lastOrNull()?.activeMs ?: 0L)) add(LapMark(t, activeMs, measuredM))
    }
}

/** Recompute the open remainder against the effective end, even when the last marker is now out of view. */
internal fun laps(
    marks: List<LapMark>, end: LapMark, active: List<Interval>, hr: List<HrPoint>,
): List<Lap> {
    if (marks.isEmpty()) return emptyList()
    val boundaries = if (end.activeMs > marks.last().activeMs) marks + end else marks
    val pulse = hr.filter { it.valid && active.covers(it.utcMs) }.sortedBy { it.utcMs }
    var cursor = 0
    return boundaries.mapIndexed { index, mark ->
        val start = cursor
        var sum = 0L
        while (cursor < pulse.size && pulse[cursor].utcMs < mark.utcMs) sum += pulse[cursor++].bpm
        val count = cursor - start
        mark.lapSince(boundaries.getOrNull(index - 1), index + 1).copy(
            averageBpm = if (count > 0) ((sum + count / 2) / count).toInt() else null,
            tail = index >= marks.size,
        )
    }
}
