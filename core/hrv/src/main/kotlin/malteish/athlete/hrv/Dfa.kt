package malteish.athlete.hrv

import kotlin.math.ln
import kotlin.math.sqrt

/** Exercise-only, experiment v1. The rules, numerical example and limits are in docs/methods/dfa.md. */
object Dfa {
    const val VERSION = 1
    const val WINDOW_MS = 120_000L
    const val STEP_MS = 5_000L
    const val MIN_BEATS = 200
    const val MAX_RANGE_MS = 3_600_000L
    const val FIRST = 0.75
    const val SECOND = 0.50

    // Use narrower floors only for this calculation on exercise data. Keep the original notifications.
    internal val exercise = RrCorrectionParams(minBeatChange = 0.05, minMedianDeviation = 0.05)

    /** Durations refer to clock time. Pauses and contact gaps are never concatenated. */
    fun analyse(input: RrInput, startMs: Long, endMs: Long): DfaResult {
        require(endMs >= startMs && endMs - startMs in 0..MAX_RANGE_MS)
        val c = correctRr(input, exercise)
        val windows = windows(c, startMs, endMs)
        return DfaResult(windows, estimate(windows, FIRST), estimate(windows, SECOND))
    }

    /** [skipEmpty] keeps only the last window of a stretch without any beat. [check] runs before each window. */
    internal fun windows(
        c: RrCorrection, startMs: Long, endMs: Long, skipEmpty: Boolean = false, check: () -> Unit = {},
    ): List<DfaWindow> {
        val raw = c.raw.sortedBy { it.timeMs }
        val beats = c.segments.flatMap { it.beats }.withIndex().sortedBy { it.value.timeMs }
        var left = 0
        var right = 0
        var from = 0
        var to = 0
        val result = mutableListOf<DfaWindow>()
        var start = startMs
        while (endMs - start >= WINDOW_MS) {
            check()
            val end = start + WINDOW_MS
            while (left < raw.size && raw[left].timeMs < start) left++
            while (right < raw.size && raw[right].timeMs < end) right++
            if (skipEmpty && left == right) {
                val empty = minOf(raw.getOrNull(right)?.timeMs ?: endMs, endMs) - end
                if (empty >= STEP_MS) {
                    start += empty / STEP_MS * STEP_MS
                    continue
                }
            }
            while (from < beats.size && beats[from].value.timeMs < start) from++
            while (to < beats.size && beats[to].value.timeMs < end) to++
            // Jitter may invert timestamps. Window membership uses time, DFA uses the actual beat order.
            val nn = beats.subList(from, to).sortedBy { it.index }.map { it.value }
            val received = raw.subList(left, right)
            val changed = received.count { it.status.isCorrection || it.status == RawStatus.SHORT_SEGMENT }
            val percent = if (received.isEmpty()) null else 100.0 * changed / received.size
            val segment = received.firstOrNull()?.segment
            val total = nn.sumOf { it.nnMs }
            val rejected = when {
                percent == null -> DfaQuality.GAP
                percent > 5.0 -> DfaQuality.NOISY
                segment == null || segment < 0 || received.any { it.segment != segment } -> DfaQuality.GAP
                total !in (WINDOW_MS - 2_000.0)..(WINDOW_MS + 2_000.0) -> DfaQuality.GAP
                nn.size < MIN_BEATS -> DfaQuality.SHORT
                else -> null
            }
            val alpha = if (rejected == null) alpha1(DoubleArray(nn.size) { nn[it].nnMs }) else null
            val quality = when {
                rejected != null -> rejected
                alpha == null -> DfaQuality.FLAT
                percent != null && percent >= 3.0 -> DfaQuality.CAUTION
                else -> DfaQuality.GOOD
            }
            val bpm = if (rejected == null) 60_000.0 * nn.size / total else null
            result += DfaWindow(start + WINDOW_MS / 2, nn.size, percent, bpm, alpha, quality)
            start += STEP_MS
        }
        return result
    }

    /** Fit only a continuous decline bracketing the cut. In particular, never extrapolate from a partial ramp. */
    internal fun estimate(windows: List<DfaWindow>, cut: Double): DfaEstimate {
        fun fail(reason: DfaProblem) = DfaEstimate(problem = reason)
        val good = windows.filter { it.quality == DfaQuality.GOOD }
        if (good.size < 6 || good.size * 5 < windows.size * 4) return fail(DfaProblem.QUALITY)
        // A visible recrossing, even in a caution window, rules out a unique crossing.
        val plotted = windows.filter { it.alpha != null }
        val changes = plotted.zipWithNext().filter { (a, b) -> (a.alpha!! > cut) != (b.alpha!! > cut) }
        if (changes.isEmpty()) return fail(DfaProblem.NOT_REACHED)
        if (changes.size != 1 || changes.first().first.alpha!! <= cut) return fail(DfaProblem.AMBIGUOUS)
        val (before, after) = changes.single()
        if (after.midMs - before.midMs != STEP_MS || before.quality != DfaQuality.GOOD || after.quality != DfaQuality.GOOD) {
            return fail(DfaProblem.QUALITY)
        }
        val pivot = good.indexOf(before)
        fun inRange(w: DfaWindow) = w.alpha!! in 0.35..1.10
        var lo = pivot
        var hi = pivot + 1
        while (lo > 0 && good[lo].midMs - good[lo - 1].midMs == STEP_MS && inRange(good[lo - 1])) lo--
        while (hi < good.lastIndex && good[hi + 1].midMs - good[hi].midMs == STEP_MS && inRange(good[hi + 1])) hi++
        val fit = good.subList(lo, hi + 1)
        if (!inRange(before) || !inRange(after) || lo == pivot || hi == pivot + 1 || fit.size < 6) {
            return fail(DfaProblem.AMBIGUOUS)
        }
        val first = fit.first()
        val last = fit.last()
        if (last.alpha!! >= cut || fit.count { it.alpha == cut } > 1) return fail(DfaProblem.AMBIGUOUS)
        if (last.meanBpm!! - first.meanBpm!! < 8.0 || first.alpha!! - last.alpha < 0.12) {
            return fail(DfaProblem.TREND)
        }
        val x = fit.map { it.meanBpm!! }.average()
        val y = fit.map { it.alpha!! }.average()
        val xx = fit.sumOf { square(it.meanBpm!! - x) }
        val yy = fit.sumOf { square(it.alpha!! - y) }
        val xy = fit.sumOf { (it.meanBpm!! - x) * (it.alpha!! - y) }
        val r2 = xy * xy / (xx * yy)
        val bpm = x + (cut - y) * xx / xy
        if (xy >= 0.0 || !r2.isFinite() || r2 < 0.60 || bpm !in first.meanBpm..last.meanBpm) {
            return fail(DfaProblem.TREND)
        }
        return DfaEstimate(bpm = bpm, rSquared = r2.coerceAtMost(1.0), windowCount = fit.size)
    }

    /** First-order detrended fluctuation analysis over all integer scales 4 through 16. */
    internal fun alpha1(nn: DoubleArray): Double? {
        if (nn.size < MIN_BEATS || nn.any { !it.isFinite() || it <= 0.0 } || nn.max() - nn.min() < 1e-8) return null
        val detrended = removeTrend(nn)
        val mean = detrended.average()
        var sum = 0.0
        val profile = DoubleArray(nn.size) { i ->
            sum += detrended[i] - mean
            sum
        }
        var x = 0.0
        var y = 0.0
        var xx = 0.0
        var xy = 0.0
        val scales = 4..16
        for (size in scales) {
            val mid = (size - 1) / 2.0
            val denom = size * (size * size - 1) / 12.0
            val count = profile.size / size
            var error = 0.0
            // Boxes from both ends give the remainder at either end the same weight.
            for (offset in intArrayOf(0, profile.size % size)) {
                for (j in 0 until count) {
                    val start = offset + size * j
                    var level = 0.0
                    var slope = 0.0
                    for (i in 0 until size) {
                        level += profile[start + i]
                        slope += (i - mid) * profile[start + i]
                    }
                    for (i in 0 until size) {
                        error += square(profile[start + i] - level / size - slope * (i - mid) / denom)
                    }
                }
            }
            if (error <= 1e-14 || !error.isFinite()) return null
            val logSize = ln(size.toDouble())
            val logF = 0.5 * ln(error / (2 * count * size))
            x += logSize
            y += logF
            xx += square(logSize)
            xy += logSize * logF
        }
        val n = scales.count()
        return ((n * xy - x * y) / (n * xx - x * x)).takeIf { it.isFinite() }
    }

    private fun square(x: Double) = x * x

    /** Smoothness priors: subtract (I + λ² D₂ᵀ D₂)⁻¹ NN using a banded Cholesky solve in linear space/time. */
    private fun removeTrend(nn: DoubleArray): DoubleArray {
        val penalty = 500.0 * 500.0
        val n = nn.size
        val diagonal = DoubleArray(n)
        val lower = DoubleArray(n)
        val sub = DoubleArray(n)
        // Center before the solve to reduce cancellation. Constant offsets are in the null space of D₂.
        val mean = nn.average()
        val x = DoubleArray(n)
        for (i in nn.indices) {
            val edge = minOf(i, n - 1 - i)
            val weight = when (edge) { 0 -> 1; 1 -> 5; else -> 6 }
            if (i >= 2) sub[i] = penalty / diagonal[i - 2]
            if (i > 0) {
                val adj = if (i == 1 || i == n - 1) -2 else -4
                lower[i] = (adj * penalty - sub[i] * lower[i - 1]) / diagonal[i - 1]
            }
            diagonal[i] = sqrt(1.0 + weight * penalty - square(lower[i]) - square(sub[i]))
            var v = nn[i] - mean
            if (i > 0) v -= lower[i] * x[i - 1]
            if (i >= 2) v -= sub[i] * x[i - 2]
            x[i] = v / diagonal[i]
        }
        for (i in nn.indices.reversed()) {
            if (i < n - 1) x[i] -= lower[i + 1] * x[i + 1]
            if (i < n - 2) x[i] -= sub[i + 2] * x[i + 2]
            x[i] /= diagonal[i]
        }
        return DoubleArray(n) { i -> nn[i] - mean - x[i] }
    }
}

/**
 * The curve of a running recording, on the grid of an analysis from its start. Each call of [update] adds only the
 * windows completed since the last one. A window waits [SETTLE_MS] for the beats after it and sees [CONTEXT_MS] of
 * those before it, because the correction compares each beat with its neighbours on both sides. An interruption of
 * any length adds a single empty window.
 */
class LiveDfa(originMs: Long) {
    var windows: List<DfaWindow> = emptyList()
        private set
    private var nextStartMs = originMs

    /** [update] needs every notification received since then. */
    val neededFromMs: Long get() = nextStartMs - CONTEXT_MS

    /** [receivedUntilMs]: receipt time of the newest notification in [input]. If [check] throws, nothing has changed. */
    fun update(input: RrInput, receivedUntilMs: Long, check: () -> Unit = {}) {
        val end = receivedUntilMs - SETTLE_MS
        if (end - nextStartMs < Dfa.WINDOW_MS) return
        windows = windows + Dfa.windows(correctRr(input, Dfa.exercise), nextStartMs, end, skipEmpty = true, check)
        nextStartMs += ((end - nextStartMs - Dfa.WINDOW_MS) / Dfa.STEP_MS + 1) * Dfa.STEP_MS
    }

    companion object {
        const val CONTEXT_MS = 60_000L
        const val SETTLE_MS = 5_000L
    }
}

enum class DfaQuality { GOOD, CAUTION, NOISY, GAP, SHORT, FLAT }
enum class DfaProblem { QUALITY, NOT_REACHED, AMBIGUOUS, TREND }

data class DfaWindow(
    val midMs: Long,
    val beatCount: Int,
    val artifactPercent: Double?,
    val meanBpm: Double?,
    val alpha: Double?,
    val quality: DfaQuality,
)

data class DfaEstimate(
    val bpm: Double? = null,
    val rSquared: Double? = null,
    val windowCount: Int = 0,
    val problem: DfaProblem? = null,
)

data class DfaResult(val windows: List<DfaWindow>, val first: DfaEstimate, val second: DfaEstimate)
