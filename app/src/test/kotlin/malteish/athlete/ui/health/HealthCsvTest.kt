package malteish.athlete.ui.health

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.*
import malteish.athlete.data.HealthReadEntity
import malteish.athlete.health.*
import malteish.athlete.plan.TableCsv
import org.junit.Test

class HealthCsvTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val date = LocalDate.of(2026, 12, 14)

    @Test fun dayGapsDoNotEraseTheMeanItsScopeOrItsQuality() {
        val food = (0L..2L).map { day ->
            Reading(Area.NUTRITION, Origins.CONNECTOR, "$day", date.plusDays(day), zone, 418.4, partial = day == 0L)
        }
        val end = date.plusDays(3)
        val points = trend(food, Period(date, end), end)
        val snapshot = HealthSnapshot(reads = listOf(HealthReadEntity(Area.NUTRITION.name,
            Origins.CONNECTOR, end.toString(), zone.id, 1000)))
        val table = trendTable(points, Area.NUTRITION, Area.NUTRITION.metric, "kJ", true,
            listOf(Source(Area.NUTRITION, BEGINNING, Origins.CONNECTOR, zone)), snapshot)
        val rows = table.rows.map { table.columns.map { c -> c.header }.zip(it).toMap() }
        assertEquals("100", rows.first()["daily [kcal]"])
        assertEquals("true", rows.first()["partial"])
        assertNull(rows.first()["rolling_partial"])
        assertNull(rows.last()["daily [kcal]"])
        assertEquals("100", rows.last()["rolling_7d [kcal]"])
        assertEquals("3", rows.last()["coverage [days]"])
        assertEquals("true", rows.last()["rolling_partial"])
        assertEquals(Origins.HEALTH_CONNECT, rows.last()["origin"])
        assertEquals(zone.id, rows.last()["zone"])
        assertEquals("1970-01-01T00:00:01Z", rows.last()["updated_utc"])
        assertTrue("2026-12-17" in TableCsv.write(table))
    }

    @Test fun rawValuesAreExportedOnceIncludingExcludedAttemptsButNoDraftOrRemovedSessions() {
        val site = Site("Fold, right")
        val kept = Attempt(10.5, note = "+check again")
        val excluded = Attempt(10.0, included = false)
        val time = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val entry = BodySession(time, zone.id, listOf(Trials(site, listOf(kept, excluded), kept.id)))
        val log = BodyLog().save(entry).save(entry.copy(id = "draft", draft = true))
            .save(entry.copy(id = "deleted")).save(entry.copy(id = "deleted", deleted = true))
        val table = attemptsTable(log)
        assertEquals(2, table.rows.size)
        val text = TableCsv.write(table)
        assertTrue("\"Fold, right\"" in text && "'+check again" in text)
        assertTrue("10.5,true,true,one,10.5" in text && "10.0,false,false,one,10.5" in text)
        assertTrue("2026-12-14T00:00+01:00" in text)
    }
}
