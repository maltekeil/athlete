package malteish.athlete.ui

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.HrPoint
import malteish.athlete.recording.Interval
import malteish.athlete.recording.MachineSample
import malteish.athlete.recording.MachineSource
import malteish.athlete.ui.chart.select
import org.junit.Test

class TreadmillComparisonTest {
    private fun event(time: Long, speed: Double?, grade: Double? = null, source: MachineSource = MachineSource.TREADMILL) =
        SessionEventEntity("run", 1, "MACHINE_SAMPLE", time, 0, MachineSample(source, speed, gradePercent = grade).encode())

    @Test
    fun alignsByElapsedSecondAndOnlyAveragesMatchedReadingsPerMetric() {
        val later = 8_000_000_123L
        val a = TreadmillTrace(0, 130000, listOf(Interval(0, 130000)),
            listOf(event(0, 1.0, -1.0), event(900, 3.0), event(1000, 0.0), event(2000, 5.0),
                event(120000, 2.5), event(121900, 3.0)), listOf(HrPoint(1000, 118), HrPoint(2000, 124)))
        val b = TreadmillTrace(later, later + 121100, listOf(Interval(later, later + 121100)),
            listOf(event(later + 499, 3.0, 1.0), event(later + 1999, 2.0), event(later + 120999, 2.5),
                event(later + 121050, 2.0)), listOf(HrPoint(later + 2400, 122)))
        val pair = TreadmillPair(a, b)
        assertEquals(130000L, pair.duration)
        assertNull(select(pair.charts.getValue(RunMetric.SPEED), 2000).hit(1))
        assertEquals(listOf("0", "120000", "3.6", "9", "2", "-1", "1", "1", "124", "122", "1"), pair.windows.rows[0])
        assertEquals(listOf("120000", "121000", "9", "9", "1", null, null, null, null, null, null), pair.windows.rows[1])
        assertTrue(TableCsv.write(pair.windows).contains("speed_coverage [s]"))
    }

    @Test
    fun excludesPausesOtherSensorsInvalidPulseAndDisjointWindows() {
        val a = TreadmillTrace(0, 6000, listOf(Interval(0, 1000), Interval(1500, 6000)),
            listOf(event(0, 1.0), event(1000, 5.0), event(1600, 2.0), event(2000, 9.0, source = MachineSource.RUN_SENSOR),
                event(6000, 4.0)), listOf(HrPoint(0, 140, contact = false), HrPoint(1700, 99, valid = false)))
        val b = TreadmillTrace(0, 6000, listOf(Interval(0, 6000)), listOf(event(2100, 2.0)), emptyList())
        val speed = a.values.getValue(RunMetric.SPEED)
        assertEquals(listOf(3.6, 7.2), speed.map { it.y })
        assertTrue(speed.last().gapBefore)
        assertTrue(a.values.getValue(RunMetric.PULSE).isEmpty())
        assertTrue(TreadmillPair(a, b).windows.rows.isEmpty())
    }

    @Test
    fun pickerSkipsCurrentUnfinishedAndMissingBeltSpeeds() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO).build()
        try {
            val dao = db.sessionDao()
            suspend fun record(id: String, sample: SessionEventEntity, state: String = "FINISHED") {
                dao.insertSession(SessionEntity(id, "RUNNING", false, state, 0, 5000, "UTC", "1970-01-01", 1, null, null, null))
                dao.insertEvents(listOf(sample.copy(sessionId = id)))
            }
            record("a", event(0, 2.0))
            record("sensor", event(0, 1.0, source = MachineSource.RUN_SENSOR))
            record("grade", event(0, null, 2.0))
            record("trimmed", event(5001, 2.0))
            record("live", event(0, 2.0), "ACTIVE")
            assertTrue(dao.observeOtherTreadmillRuns("a").first().isEmpty())
            record("b", event(50, 2.5))
            assertEquals(listOf("b"), dao.observeOtherTreadmillRuns("a").first().map { it.id })
        } finally {
            db.close()
        }
    }
}
