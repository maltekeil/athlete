package malteish.athlete.hrv

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

/*
 * Slow change of a morning value: the mean of the last weeks against fixed earlier periods of the same length. The
 * baseline cannot show this, because its reference period moves along. Method sheet:
 * docs/methods/morning-measurement.md ("Resting heart rate trend"), versioned with [BaselineParams.VERSION].
 */

/** All numbers are product conventions. */
data class PeriodParams(
    val days: Int = 28,
    /** Day values each period needs. */
    val minValues: Int = 12,
    /** Days between the ends of the recent and each earlier period. */
    val daysBack: List<Int> = listOf(28, 84),
    /** A difference is clear from this many standard errors. */
    val clearErrors: Double = 2.0,
    /** Neighbouring days resemble each other: the variance of a mean is larger than for independent days. */
    val varianceInflation: Double = 1.5,
) {
    init {
        require(days >= 1 && minValues in 2..days)
        require(daysBack.all { it >= days }) { "periods must not overlap" }
        require(clearErrors > 0 && varianceInflation >= 1)
    }
}

/** The day values of one period; [mean] is null with fewer than [PeriodParams.minValues]. */
data class PeriodMean(val from: LocalDate, val to: LocalDate, val count: Int, val mean: Double?, val variance: Double?)

enum class PeriodChange { LOWER, NOT_CLEAR, HIGHER }

/** An earlier period and how the recent one differs from it; [change] is null if either has too few values. */
data class EarlierPeriod(val daysBack: Int, val period: PeriodMean, val change: PeriodChange?)

data class PeriodTrend(val recent: PeriodMean, val earlier: List<EarlierPeriod>)

/** The trend as of [today] from day values taken under [protocolVersion]. */
fun periodTrend(values: List<DailyValue>, protocolVersion: Int, today: LocalDate, params: PeriodParams = PeriodParams()): PeriodTrend {
    val same = values.filter { it.protocolVersion == protocolVersion }
    fun period(to: LocalDate): PeriodMean {
        val from = to.minusDays(params.days - 1L)
        val v = same.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.map { it.value }
        if (v.size < params.minValues) return PeriodMean(from, to, v.size, null, null)
        val mean = v.average()
        return PeriodMean(from, to, v.size, mean, v.sumOf { (it - mean) * (it - mean) } / (v.size - 1))
    }
    val recent = period(today)
    return PeriodTrend(recent, params.daysBack.map { back -> period(today.minusDays(back.toLong())).let { EarlierPeriod(back, it, change(recent, it, params)) } })
}

private fun change(recent: PeriodMean, earlier: PeriodMean, params: PeriodParams): PeriodChange? {
    val difference = (recent.mean ?: return null) - (earlier.mean ?: return null)
    val error = sqrt(params.varianceInflation * (recent.variance!! / recent.count + earlier.variance!! / earlier.count))
    return when {
        abs(difference) <= params.clearErrors * error -> PeriodChange.NOT_CLEAR
        difference < 0 -> PeriodChange.LOWER
        else -> PeriodChange.HIGHER
    }
}
