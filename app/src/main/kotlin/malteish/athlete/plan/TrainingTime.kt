package malteish.athlete.plan

import malteish.athlete.data.PENDING_SET
import malteish.athlete.data.TrainingSpan
import malteish.athlete.recording.Interval

/** Durations on the same UTC axis. Adjacent spans (e.g. pulse toggles) introduce no gaps. */
data class TrainingTime(val sections: Long, val strength: Long, val paused: Long, val transition: Long) {
    companion object {
        fun calculate(start: Long, end: Long, spans: List<TrainingSpan>, movement: List<Interval>, recorded: List<Interval>): TrainingTime {
            fun union(ranges: List<Interval>): Long {
                var cursor = start
                var total = 0L
                for (range in ranges.sortedBy { it.startMs }) {
                    val right = minOf(end, range.endMs)
                    total += (right - maxOf(cursor, range.startMs)).coerceAtLeast(0)
                    cursor = maxOf(cursor, right)
                }
                return total
            }
            val sets = spans.filter { it.entryId != null && it.entryId != PENDING_SET }.map { Interval(it.startMs, it.endMs ?: end) }
            val breaks = spans.filter { it.entryId == null }.map { Interval(it.startMs, it.endMs ?: end) }
            val sections = union(sets + movement)
            val occupied = union(sets + movement + recorded + breaks)
            return TrainingTime(sections, union(sets), occupied - sections, (end - start - occupied).coerceAtLeast(0))
        }
    }
}
