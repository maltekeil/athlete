package malteish.athlete.ui.morning

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import malteish.athlete.hrv.RrNotification
import malteish.athlete.hrv.analyseMorning
import malteish.athlete.plan.TableCsv
import org.junit.Test

class MorningValuesTest {
    @Test
    fun onlyRawContainsSettlingAndNoContactAndTheCorrectionPreservesGaps() {
        val samples = (0..70).map { beat ->
            RrNotification(beat * 1000L, intArrayOf(if (beat == 0) 1023 else 1024), contact = beat != 35)
        }
        val result = analyseMorning(samples, 1000, 71_000, completed = true)
        val raw = morningValues(result, 0, 4, raw = true).table { "metadata" }
        val nn = morningValues(result, 0, 4, raw = false).table { "metadata" }
        assertEquals("rr [ms]", raw.columns[1].header)
        assertEquals("nn [ms]", nn.columns[1].header)
        assertEquals(71, raw.rows.size)
        assertEquals(listOf("0", "999.0234375", "inactive", null), raw.rows.first().take(4))
        assertEquals("no_contact", raw.rows[35][2])
        assertEquals(69, nn.rows.size)
        assertEquals(listOf("1", "2"), nn.rows.map { it[3] }.distinct())
        assertFalse(nn.rows.any { it[0] == "35000" })
        val csv = TableCsv.write(raw.select(listOf(35)))
        assertTrue(csv.contains("protocol 4"))
        assertTrue(csv.contains("35000,1000,no_contact,,1970-01-01T00:00:35Z"))
    }

    @Test
    fun rejectedSingleBeatCanStillBeExportedAndDoesNotMakeAnNnRow() {
        val result = analyseMorning(listOf(RrNotification(100, intArrayOf(800))), 0, 60_000, completed = true)
        assertEquals("short_segment", morningValues(result, 0, 1, raw = true).rows.single()[2])
        assertTrue(morningValues(result, 0, 1, raw = false).rows.isEmpty())
    }
}
