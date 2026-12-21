package malteish.athlete.recording

enum class MachineSource { TREADMILL, BIKE, RUN_SENSOR }

/**
 * A complete measurement. During preview the counters are the console's totals. In the session
 * journal they are accumulated across active spans only. No device name or address is stored.
 */
data class MachineSample(
    val source: MachineSource,
    val speedMps: Double?,
    val distanceM: Double? = null,
    val watts: Int? = null,
    val gradePercent: Double? = null,
    val energyKj: Double? = null,
    val cadence: Double? = null,
) {
    fun encode(): String = listOf("1", source.name, speedMps, distanceM, watts, gradePercent, energyKj, cadence)
        .joinToString("|") { it?.toString().orEmpty() }

    companion object {
        fun decode(detail: String?): MachineSample? {
            val p = detail?.split('|') ?: return null
            if (p.size != 8 || p[0] != "1") return null
            val source = MachineSource.entries.find { it.name == p[1] } ?: return null
            fun number(i: Int) = p[i].takeIf { it.isNotEmpty() }?.toDouble()?.also { require(it.isFinite()) }
            return try {
                MachineSample(source, number(2), number(3), p[4].takeIf { it.isNotEmpty() }?.toInt(),
                    number(5), number(6), number(7)).also {
                    require((it.speedMps ?: 0.0) >= 0 && (it.distanceM ?: 0.0) >= 0 && (it.energyKj ?: 0.0) >= 0)
                }
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

/** Ignore counters from before connection, time paused and gaps. Never bridge two devices. */
class MachineTracker(initial: MachineSample? = null) {
    private var distance = initial?.distanceM
    private var energy = initial?.energyKj
    private var previous: MachineSample? = null
    private var lastMs = 0L
    private var connection = 0L

    fun breakSegment() {
        previous = null
    }

    fun add(value: MachineSample, elapsedMs: Long, connectionId: Long): MachineSample {
        val dt = elapsedMs - lastMs
        val old = previous?.takeIf { connection == connectionId && it.source == value.source && dt in 0L until 5_000L }
        if (value.distanceM != null || value.speedMps != null) {
            val delta = when {
                old == null -> 0.0
                old.distanceM != null && value.distanceM != null -> {
                    // A reset or a jump to a different counter starts a new baseline.
                    (value.distanceM - old.distanceM).takeIf { it in 0.0..(10.0 + 40.0 * dt / 1000) } ?: 0.0
                }
                old.speedMps != null && value.speedMps != null -> (old.speedMps + value.speedMps) * dt / 2000
                else -> 0.0
            }
            distance = (distance ?: 0.0) + delta
        }
        if (value.energyKj != null) {
            val delta = old?.energyKj?.let { value.energyKj - it } ?: 0.0
            energy = (energy ?: 0.0) + delta.coerceAtLeast(0.0)
        }
        previous = value
        lastMs = elapsedMs
        connection = connectionId
        return value.copy(distanceM = distance, energyKj = energy)
    }
}
