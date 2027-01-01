package malteish.athlete.health

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import org.junit.Test

class HistoryTest {
    private val today = LocalDate.of(2027, 1, 1)
    private val zone = ZoneId.of("Europe/Berlin")
    private val food = Source(Area.NUTRITION, BEGINNING, Origins.WAISTLINE_SYNC, zone)
    private val weight = Source(Area.WEIGHT, BEGINNING, Origins.SCALE, zone)
    private val allowed = healthPermissions.toMutableSet()
    private val reader = object : HealthReader {
        override fun available() = true
        override fun granted(permission: String) = permission in allowed
        override suspend fun read(fetch: Fetch): List<Reading> = listOf(
            Reading(fetch.source.area, fetch.source.origin, "test", fetch.period.first, zone, 10.0)
        )
    }

    @Test fun onlySupportedTypesAndNoDuplicateDefaults() {
        assertEquals(9, allowed.size)
        assertTrue(HISTORY in allowed && READ_STEPS in allowed && Area.CUSTOM.permission !in allowed)
        val installed = setOf(Origins.SCALE, Origins.WAISTLINE_SYNC)
        assertEquals(7, suggestedSources(emptyList(), installed, zone).size)
        val existing = listOf(food.copy(origin = Origins.WAISTLINE), weight.copy(origin = Origins.OFF))
        assertTrue(suggestedSources(existing, installed, zone).none { it.area in listOf(Area.WEIGHT, Area.NUTRITION) })
        assertEquals(listOf(food), suggestedSources(emptyList(), installed + Origins.SCALE_OSS, zone))
    }

    @Test fun sourceChangesAndGapsLimitHistory() {
        val switch = today.minusYears(1)
        val sources = listOf(food.copy(origin = Origins.CONNECTOR), food.copy(since = switch),
            weight, weight.copy(origin = Origins.OFF, since = today))
        val ranges = historyRanges(sources, today)
        assertEquals(listOf(Period(switch, today), Period(BEGINNING, switch.minusDays(1))), ranges.map { it.period })
        assertEquals(listOf(Origins.WAISTLINE_SYNC, Origins.CONNECTOR), ranges.map { it.source.origin })
    }

    @Test fun oldDataAndStepsLoadAcrossEmptyYears() = runTest {
        val saved = mutableListOf<Fetch>()
        val result = readHistory(reader, listOf(food, weight), today, {
            it.period.occupiedYears(setOf(2012, 2027, 2028))
        }, {
            assertEquals(Period(BEGINNING, today), it)
            12
        }) { f, _ -> saved.add(f) }
        assertEquals(HistoryResult(1, 2, 12, 0), result)
        assertEquals(Period(today, today), saved.first().period)
        assertEquals(366, saved[1].period.length)
        assertEquals(BEGINNING, saved.last().period.first)
    }

    @Test fun partialGrantsNeverOverwriteHistoricalCopies() = runTest {
        allowed.remove(HISTORY)
        allowed.remove(Area.WEIGHT.permission)
        allowed.remove(READ_STEPS)
        val result = readHistory(reader, listOf(food, weight), today, { fail() }, { fail() }) { request, _ ->
            assertEquals(Period.ending(today, 30), request.period)
        }
        assertEquals(HistoryResult(0, 1, 0, 0), result)
    }

    @Test fun revokedHistoryAndCancellationDoNotCommit() = runTest {
        val result = readHistory(reader, listOf(food), today, {
            allowed.remove(HISTORY)
            listOf(it.period)
        }, { 0 }) { _, _ -> fail() }
        assertTrue(result.failures > 0)
        allowed.add(HISTORY)
        assertFailsWith<CancellationException> {
            readHistory(reader, listOf(food), today, { throw CancellationException() }, { 0 }) { _, _ -> fail() }
        }
    }
}
