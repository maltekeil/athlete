package malteish.athlete.sensor

import java.util.UUID
import malteish.athlete.recording.MachineSample
import malteish.athlete.recording.MachineSource
import malteish.athlete.ui.bluetoothLabel
import malteish.athlete.ui.report
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class MachineProtocolTest {
    private val belt = MachineProtocol(MachineChannel.TREADMILL)
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test fun treadmillSpeedDistanceSignedGradeEnergyAndPower() {
        val row = belt.accept(bytes(
            0x8c, 0x10, 0x65, 2, 2, 8, 0, 0xf1, 0xff, 0, 0,
            3, 1, 0, 0, 0, 10, 0, 86, 0,
        ), 300)!!
        assertEquals(6.13, row.speedMps!! * 3.6, 1e-8)
        assertEquals(2050.0, row.distanceM)
        assertEquals(-1.5, row.gradePercent)
        assertEquals(259 * 4.184, row.energyKj)
        assertEquals(86, row.watts)
    }

    @Test fun optionalFieldsDoNotShiftPowerAndMissingDataIsNotZero() {
        for (paceWidth in 1..2) {
            val prefix = bytes(0x7e, 0x1f, 0, 0, 0, 0, 1, 2, 3, 10, 0, 0, 0, 0, 0, 0, 0)
            val payload = prefix + ByteArray(2 * paceWidth) + bytes(153, 7, 0, 0, 0, 0, 0, 0, 0xfd, 0xff)
            val row = belt.accept(payload, 0)!!
            assertEquals(0.0, row.speedMps)
            assertEquals(197121.0, row.distanceM)
            assertEquals(-3, row.watts)
            assertNull(row.energyKj)
        }
    }

    @Test fun moreDataWaitsForFinalSpeedAndNeverRevivesAbandonedFragments() {
        val more = bytes(5, 0, 50, 0, 0)
        val speed = bytes(0, 0, 0x68, 1)
        assertNull(belt.accept(more, 0))
        assertFalse(belt.invalid)
        assertEquals(50.0, belt.accept(speed, 40)!!.distanceM)
        assertNull(belt.accept(speed, 90)!!.distanceM)
        belt.accept(more, 100)
        assertNull(belt.accept(speed, 1800)!!.distanceM)
        belt.accept(more, 1900)
        assertNull(belt.accept(bytes(4, 0, 0, 0, 1), 1950))
        assertTrue(belt.invalid)
        assertNull(belt.accept(speed, 2000)!!.distanceM)
    }

    @Test fun allTruncationsOfFixedWidthMeasurementAreRejected() {
        val packet = bytes(4, 16, 0, 0, 11, 12, 13, 0, 0, 0, 0)
        for (length in packet.indices) {
            assertNull(belt.accept(packet.take(length).toByteArray(), 0))
            assertTrue(belt.invalid)
        }
        assertNotNull(belt.accept(packet, 1))
        assertFalse(belt.invalid)
    }

    @Test fun indoorBikeAndRunningSensorUseTheirOwnScales() {
        val bike = MachineProtocol(MachineChannel.BIKE)
        val row = bike.accept(bytes(0x74, 1, 0xd0, 7, 175, 0, 20, 0, 0, 30, 0, 180, 0, 0xff, 0xff, 0, 0, 0), 0)!!
        assertEquals(20.0, row.speedMps!! * 3.6, 1e-6)
        assertEquals(87.5, row.cadence)
        assertEquals(20.0, row.distanceM)
        assertEquals(180, row.watts)
        assertNull(row.energyKj)
        val foot = MachineProtocol(MachineChannel.RUN_SENSOR)
        val pod = foot.accept(bytes(3, 128, 2, 160, 50, 0, 0xf4, 1, 0, 0), 1)!!
        assertEquals(2.5, pod.speedMps)
        assertEquals(160.0, pod.cadence)
        assertEquals(50.0, pod.distanceM)
    }

    @Test fun diagnosticsShowAllServicesAndPropertiesWithoutIdentifiersOrReadings() {
        val vendor = UUID.fromString("1234abcd-0000-1234-8888-001122334455")
        val device = NearbyMachine("01:02:03:04:05:06", "My console", -65, listOf(vendor), true)
        val state = MachineState(MachinePhase.LIVE, listOf(device), device,
            listOf(GattService(bleUuid("1826"), listOf(GattField(bleUuid("2acd"), 0x10)))),
            MachineChannel.TREADMILL, reading = MachineSample(MachineSource.TREADMILL, 3.453))
        val report = state.report()
        for (s in listOf("0x1826", "0x2ACD", "Notify", vendor.toString())) assertTrue(report.contains(s))
        for (s in listOf(device.address, device.name!!, "3.453")) assertFalse(report.contains(s))
        assertEquals(vendor.toString(), vendor.bluetoothLabel())
    }
}
