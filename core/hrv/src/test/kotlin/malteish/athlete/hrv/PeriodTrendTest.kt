package malteish.athlete.hrv

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class PeriodTrendTest {
    private val today: LocalDate = LocalDate.of(2027, 6, 1)

    /** [count] day values ending [end] days ago, alternating [mean] − 2 and [mean] + 2. */
    private fun block(end: Long, count: Int, mean: Double, protocol: Int = 1) =
        (0 until count).map { DailyValue(today.minusDays(end + it), protocol, if (it % 2 == 0) mean - 2 else mean + 2) }

    /**
     * The worked example of docs/methods/morning-measurement.md: 16 values each, alternating ±2 around the mean.
     * Variance 16 × 4 / 15 = 4.267; standard error sqrt(1.5 × 2 × 4.267 / 16) = 0.894; clear from 1.789 bpm.
     */
    @Test
    fun workedExample_byHand() {
        val t = periodTrend(block(0, 16, 54.0) + block(28, 16, 55.0) + block(84, 16, 57.0), 1, today)
        assertEquals(54.0, t.recent.mean!!, 1e-12)
        assertEquals(64.0 / 15, t.recent.variance!!, 1e-12)
        assertEquals(listOf(28, 84), t.earlier.map { it.daysBack })
        assertEquals(PeriodChange.NOT_CLEAR, t.earlier[0].change)
        assertEquals(PeriodChange.LOWER, t.earlier[1].change)
        assertEquals(PeriodChange.LOWER, periodTrend(block(0, 16, 54.0) + block(28, 16, 55.8), 1, today).earlier[0].change)
        assertEquals(PeriodChange.NOT_CLEAR, periodTrend(block(0, 16, 54.0) + block(28, 16, 55.7), 1, today).earlier[0].change)
        assertEquals(PeriodChange.HIGHER, periodTrend(block(0, 16, 58.0) + block(28, 16, 55.0), 1, today).earlier[0].change)
    }

    @Test
    fun periodsAreTwentyEightDaysAndDoNotOverlap() {
        val t = periodTrend((0L..111L).map { DailyValue(today.minusDays(it), 1, 50.0) }, 1, today)
        assertEquals(listOf(28, 28, 28), listOf(t.recent.count) + t.earlier.map { it.period.count })
        assertEquals(today.minusDays(27), t.recent.from)
        assertEquals(today.minusDays(28), t.earlier[0].period.to)
        assertEquals(today.minusDays(84), t.earlier[1].period.to)
        assertEquals(PeriodChange.NOT_CLEAR, t.earlier[0].change, "no spread and no difference")
    }

    @Test
    fun tooFewValuesOrAnotherProtocolGiveNoFigure() {
        val few = periodTrend(block(0, 12, 54.0) + block(28, 11, 60.0), 1, today)
        assertEquals(54.0, few.recent.mean!!, 1e-12)
        assertEquals(11, few.earlier[0].period.count)
        assertNull(few.earlier[0].period.mean)
        assertNull(few.earlier[0].change)
        val changed = periodTrend(block(0, 14, 54.0, protocol = 2) + block(28, 14, 60.0, protocol = 1), 2, today)
        assertEquals(0, changed.earlier[0].period.count)
        assertNull(changed.earlier[0].change)
    }
}
