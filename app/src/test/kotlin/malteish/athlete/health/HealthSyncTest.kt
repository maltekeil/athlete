package malteish.athlete.health

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import org.junit.Test

class HealthSyncTest {
    private val today = LocalDate.of(2026, 12, 21)
    private val zone = ZoneId.of("Europe/Berlin")
    private val weight = Source(Area.WEIGHT, BEGINNING, Origins.SCALE_OSS, zone)
    private val fat = weight.copy(area = Area.FAT)
    private val visible = Period.ending(today, 7)
    private val row = Reading(Area.WEIGHT, weight.origin, "test", today, zone, 80.1,
        instant = Instant.parse("2026-12-21T08:30:00Z"), revision = 2)
    private class Fake : HealthReader {
        var online = true
        val allowed = mutableSetOf(Area.WEIGHT.permission)
        var respond: (Fetch) -> List<Reading> = { emptyList() }
        val requests = mutableListOf<Fetch>()
        override fun available() = online
        override fun granted(permission: String) = permission in allowed
        override suspend fun read(fetch: Fetch): List<Reading> {
            requests.add(fetch)
            return respond(fetch)
        }
    }

    @Test fun onlySuccessfulReadsReplaceEvenIfEmpty() = runTest {
        val fake = Fake()
        var cache = listOf(row)
        suspend fun refresh() = refreshHealth(fake, listOf(weight, fat), Area.scale.toSet(), visible, today) { _, rows ->
            cache = rows
        }
        fake.online = false
        assertEquals(setOf(Problem.UNAVAILABLE), refresh()[Area.WEIGHT])
        assertTrue(fake.requests.isEmpty())
        fake.online = true
        fake.respond = { error("page two") }
        val problems = refresh()
        assertEquals(setOf(Problem.FAILED), problems[Area.WEIGHT])
        assertEquals(setOf(Problem.DENIED), problems[Area.FAT])
        assertEquals(listOf(row), cache)
        assertEquals(Area.WEIGHT, fake.requests.single().source.area)
        fake.respond = { listOf(row.copy(origin = "another.source")) }
        assertEquals(setOf(Problem.FAILED), refresh()[Area.WEIGHT])
        assertEquals(listOf(row), cache)
        fake.respond = { fake.allowed.clear(); emptyList() }
        assertEquals(setOf(Problem.DENIED), refresh()[Area.WEIGHT])
        assertEquals(listOf(row), cache)
        fake.allowed.add(Area.WEIGHT.permission)
        fake.respond = { emptyList() }
        assertNull(refresh()[Area.WEIGHT])
        assertTrue(cache.isEmpty())
    }

    @Test fun hiddenHistoryDoesNotEraseOlderCopies() = runTest {
        val fake = Fake()
        val period = Period.ending(today, 90)
        var replaced: Period? = null
        suspend fun refresh() = refreshHealth(fake, listOf(weight), setOf(Area.WEIGHT), period, today) { request, _ ->
            replaced = request.period
        }
        assertEquals(setOf(Problem.HISTORY), refresh()[Area.WEIGHT])
        assertEquals(Period.ending(today, 30), replaced)
        fake.allowed.add(HISTORY)
        assertTrue(refresh().isEmpty())
        assertEquals(period.withHistory(), replaced)
    }

    @Test fun leavingTheScreenCancelsWithoutErasing() = runTest {
        val fake = Fake().apply { respond = { throw CancellationException() } }
        assertFailsWith<CancellationException> {
            refreshHealth(fake, listOf(weight), setOf(Area.WEIGHT), visible, today) { _, _ -> fail() }
        }
        assertEquals(row, row.entity().model())
        assertEquals(weight, weight.entity().model())
    }
}
