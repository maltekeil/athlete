package malteish.athlete.recording

/**
 * Version 2 STEP details. The first observation stores the session's measured metre counter at entry;
 * on completion we add the true active duration and the reason. The prescription remains unchanged.
 * Duplicate announcements, ordinary STEP events and foreign event versions have no effect.
 */
data class DistanceMark(
    val index: Int, val baseM: Double, val durationMs: Long? = null, val manual: Boolean = false,
    val measuredM: Double? = null,
) {
    fun encode(): String = "$PREFIX$index|$baseM|${durationMs ?: ""}|${if (manual) 1 else 0}|${measuredM ?: ""}"

    companion object {
        const val PREFIX = "meters2|"

        fun decode(detail: String?): DistanceMark? {
            if (detail == null || !detail.startsWith(PREFIX)) return null
            val v = detail.split('|', limit = 7)
            if (v.size != 6) return null
            val index = v[1].toIntOrNull()?.takeIf { it in 0 until IntervalProgram.MAX_STEPS } ?: return null
            val base = v[2].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
            val ms = if (v[3].isEmpty()) null else v[3].toLongOrNull()?.takeIf { it in 1..Long.MAX_VALUE / 4_000 } ?: return null
            if (v[4] != "0" && (v[4] != "1" || ms == null)) return null
            val distance = if (v[5].isEmpty()) null else v[5].toDoubleOrNull()?.takeIf {
                ms != null && it.isFinite() && it > 0
            } ?: return null
            return DistanceMark(index, base, ms, v[4] == "1", distance)
        }
    }
}

/**
 * Advance only on received distance, never by estimating elapsed time from a pace target.
 * [measuredM] excludes bridged GPS gaps. The indoor counter has already discarded pauses and resets.
 * One observation can finish at most one step. The next interval starts at the same counter value.
 */
class DistanceSteps(original: IntervalProgram, marks: List<DistanceMark> = emptyList()) {
    private val known = marks.asSequence().filter { original.steps.getOrNull(it.index)?.distanceMeters != null }
        .associateBy { it.index }.toMutableMap()

    var program = resolved(original)
        private set
    var remainingMeters: Int? = null
        private set

    private fun resolved(source: IntervalProgram): IntervalProgram {
        val completed = known.filterValues { it.durationMs != null }
        return if (completed.isEmpty()) source else IntervalProgram(source.nodes, completed)
    }

    /** Returns new marks to append to the same journal as the samples, in order. */
    fun tick(activeMs: Long, measuredM: Double, manualIndex: Int? = null): List<DistanceMark> {
        require(measuredM.isFinite() && measuredM >= 0.0)
        remainingMeters = null
        val step = program.positionAt(activeMs).current?.takeIf { it.openDistance } ?: return emptyList()
        val mark = known[step.index] ?: DistanceMark(step.index, if (step.index == 0) 0.0 else measuredM)
        val newEntry = known.put(step.index, mark) == null
        val remaining = requireNotNull(step.distanceMeters) - (measuredM - mark.baseM).coerceAtLeast(0.0)
        val duration = activeMs - step.startMs
        val manual = step.index == manualIndex
        if ((!manual && remaining > 0) || duration <= 0) {
            remainingMeters = kotlin.math.ceil(remaining).toInt().coerceAtLeast(0)
            return if (newEntry) listOf(mark) else emptyList()
        }
        val end = mark.copy(durationMs = duration, manual = manual, measuredM = (measuredM - mark.baseM).takeIf { it > 0 })
        known[step.index] = end
        program = resolved(program)
        val next = program.steps.getOrNull(step.index + 1)?.takeIf { it.openDistance } ?: return listOf(end)
        val start = DistanceMark(next.index, measuredM)
        known[next.index] = start
        remainingMeters = next.distanceMeters
        return listOf(end, start)
    }
}
