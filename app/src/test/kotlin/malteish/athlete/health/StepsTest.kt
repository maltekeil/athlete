package malteish.athlete.health

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import org.junit.Test

class StepsTest {
    @Test fun noQueryWithoutServiceAndPermission() = runTest {
        assertEquals(StepsState.Unavailable, loadSteps(false, true) { _, _ -> fail() })
        assertEquals(StepsState.PermissionNeeded, loadSteps(true, false) { _, _ -> fail() })
    }

    @Test fun emptyResponseIsNotSevenZeroes() = runTest {
        val week = assertIs<StepsState.Week>(loadSteps(true, true) { _, _ -> emptyMap() })
        assertTrue(week.totals.isEmpty())
    }

    @Test fun weekIncludesTodayAndPreservesGapsAcrossClockChange() = runTest {
        val zone = ZoneId.of("Europe/Berlin")
        val today = LocalDate.of(2026, 3, 31)
        val week = assertIs<StepsState.Week>(loadSteps(true, true, zone, today) { period, actualZone ->
            assertEquals(zone, actualZone)
            assertEquals(Period(today.minusDays(6), today), period)
            assertEquals(listOf(4, 1, 2), dayBuckets(period, zone).map { it.length })
            mapOf(today to 0L, today.minusDays(2) to 4000L)
        })
        assertEquals(today, week.dates.first())
        assertEquals(7, week.dates.size)
        assertEquals(0L, week.totals[today])
        assertNull(week.totals[today.minusDays(1)])
        assertEquals(4000L, week.totals[today.minusDays(2)])
    }

    @Test fun distinguishRevocationFailureAndCancellation() = runTest {
        assertEquals(StepsState.PermissionNeeded, loadSteps(true, true) { _, _ -> throw SecurityException() })
        assertEquals(StepsState.Failed, loadSteps(true, true) { _, _ -> error("service") })
        assertFailsWith<CancellationException> { loadSteps(true, true) { _, _ -> throw CancellationException() } }
    }
}
