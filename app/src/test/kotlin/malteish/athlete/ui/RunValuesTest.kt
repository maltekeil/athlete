package malteish.athlete.ui

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.HeightSource
import malteish.athlete.recording.Lap
import malteish.athlete.recording.RunValue
import org.junit.Test

class RunValuesTest {
    @Test fun rawBarometerTablePreservesZeroAndTheHardwareClock() {
        val sample = SessionEventEntity("run", 2, "PRESSURE_SAMPLE", 3_900, 12_345_600_700L, "0.0")
        val row = rawPressureValues(listOf(sample), 1_000).rows.single()
        assertEquals(listOf("2900", "0.0", "12345600700"), row)
    }

    @Test fun selectedSeriesKeepsGapsUnitAndOriginInCsv() {
        val points = listOf(RunValue(1_100, 0.0, true), RunValue(2_100, -1.237), RunValue(20_000, 0.0, true))
        val table = runValues(RunChannel.HEIGHT, points, 1_000L, HeightSource.PRESSURE).table { "metadata" }
        assertEquals("height [m]", table.columns[1].header)
        assertEquals(listOf("100", "0", "true"), table.rows.first())
        assertEquals(listOf("1100", "-1.237", "false"), table.rows[1])
        assertTrue("19000,0,true" in TableCsv.write(table.select(listOf(2))))
        assertTrue("PRESSURE" in table.filter)
    }

    @Test fun remainderHasNoLapNumberOrInventedDistance() {
        val rows = lapValues(listOf(Lap(1, 25_000, 100.0, 140), Lap(2, 1_000, null, tail = true))).rows
        assertEquals(listOf("1", "25000", "100", "250", "140"), rows.first())
        assertEquals(listOf(null, "1000", null, null, null), rows.last())
    }
}
