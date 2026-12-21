package malteish.athlete.ui.health

import java.time.LocalDate
import kotlin.test.assertEquals
import malteish.athlete.health.Period
import org.junit.Test

class DateWindowTest {
    private val today = LocalDate.of(2026, 12, 21)
    private fun before(days: Long) = today.minusDays(days)
    private val picker = DateWindow(today, before(13), today)

    @Test fun movingAcrossEitherEdgeIncludesTheExactDayAndPreservesLength() {
        picker.choose(before(14), today)
        assertEquals(Period(before(14), before(1)), picker.period)
        assertEquals(before(14), picker.date)
        picker.choose(today.plusDays(2), today)
        assertEquals(today, picker.date)
        assertEquals(Period.ending(today, 14), picker.period)
        picker.range(Period(before(144), before(144)), today)
        assertEquals(before(144), picker.date)
        picker.shift(1, today)
        assertEquals(Period(before(143), before(143)), picker.period)
        assertEquals(before(143), picker.date)
    }

    @Test fun weeksStayMondayBasedAndNeverSelectTheFuture() {
        picker.range(Period.calendarWeek(today), today, true)
        assertEquals(Period(today, today.plusDays(6)), picker.period)
        picker.shift(-1, today)
        assertEquals(Period(before(7), before(1)), picker.period)
        picker.choose(before(1), today)
        picker.shift(1, today)
        assertEquals(today, picker.date)
        assertEquals(Period.calendarWeek(today), picker.period)
    }
}
