package malteish.athlete.ui

import kotlin.test.assertEquals
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.EventType
import malteish.athlete.recording.MachineSample
import malteish.athlete.recording.MachineSource
import org.junit.Test

class MachineSampleTableTest {
    @Test
    fun includesEndAndRepeatedTimestampsButNeverExportsOtherEventsOrTruncatedReadings() {
        val run = MachineSample(MachineSource.TREADMILL, 2.5, 321.234, gradePercent = -1.5)
        val sensor = MachineSample(MachineSource.RUN_SENSOR, 0.0)
        fun event(seq: Long, utcMs: Long, detail: String = run.encode()) =
            SessionEventEntity("sample", seq, EventType.MACHINE_SAMPLE.name, utcMs, 0L, detail)
        val events = listOf(
            event(1, 999), event(2, 1000), event(3, 1500, "bad"),
            event(4, 1700).copy(type = EventType.PRESSURE_SAMPLE.name),
            event(5, 2345), event(6, 2345, sensor.encode()), event(7, 2346),
        )
        val csv = TableCsv.write(machineSampleTable(events, 1000, 2345))
        assertEquals(
            listOf(
                "elapsed [ms],speed [km/h],grade [%],distance [m],source,time_utc",
                "0,9,-1.5,321.234,TREADMILL,1970-01-01T00:00:01Z",
                "1345,9,-1.5,321.234,TREADMILL,1970-01-01T00:00:02.345Z",
                "1345,0,,,RUN_SENSOR,1970-01-01T00:00:02.345Z",
            ),
            csv.lines().filter { it.isNotBlank() && !it.startsWith("#") },
        )
    }
}
