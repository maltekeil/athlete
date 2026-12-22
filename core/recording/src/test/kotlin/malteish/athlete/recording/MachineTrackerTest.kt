package malteish.athlete.recording

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MachineTrackerTest {
    private val running = MachineSample(MachineSource.TREADMILL, 2.0, 2050.0, 86, -0.5, 100.0)
    @Test fun preExistingTotalsPausesResetsAndReconnectsNeverCount() {
        val tracker = MachineTracker()
        assertEquals(0.0, tracker.add(running, 0, 1).distanceM)
        val second = tracker.add(running.copy(distanceM = 2052.0, energyKj = 104.0), 1000, 1)
        assertEquals(2.0, second.distanceM)
        assertEquals(4.0, second.energyKj)
        tracker.breakSegment()
        assertEquals(2.0, tracker.add(running.copy(distanceM = 2059.0), 2300, 1).distanceM)
        assertEquals(2.0, tracker.add(running.copy(distanceM = 0.0), 3000, 1).distanceM)
        assertEquals(2.0, tracker.add(running.copy(distanceM = 10.0), 4000, 2).distanceM)
        assertEquals(2.0, tracker.add(running.copy(distanceM = 22.0), 9000, 2).distanceM)
        val continued = MachineTracker(MachineSample.decode(second.encode()))
        assertEquals(2.0, continued.add(running, 100, 1).distanceM)
        assertEquals(5.0, continued.add(running.copy(distanceM = 2053.0), 1600, 1).distanceM)
    }

    @Test fun integratesAdjacentSpeedReadingsWithoutCounter() {
        val tracker = MachineTracker()
        val speed = MachineSample(MachineSource.RUN_SENSOR, 2.0)
        tracker.add(speed, 0, 1)
        assertEquals(3.0, tracker.add(speed.copy(speedMps = 4.0), 1000, 1).distanceM)
        assertEquals(3.0, tracker.add(speed, 7000, 1).distanceM)
        tracker.breakSegment()
        assertEquals(3.0, tracker.add(speed, 8000, 1).distanceM)
    }

    @Test fun versionedMeasurementsRoundTripAndRejectCorruption() {
        assertEquals(running, MachineSample.decode(running.encode()))
        val minimal = MachineSample(MachineSource.BIKE, 0.0)
        assertEquals(minimal, MachineSample.decode(minimal.encode()))
        for (bad in listOf("1|X", "2|BIKE|1|||||", "1|BIKE|NaN|||||", "1|BIKE|1|-4||||", null)) {
            assertNull(MachineSample.decode(bad))
        }
    }
}
