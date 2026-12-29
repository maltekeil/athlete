package malteish.athlete.sensor

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class TreadmillTest {
    private val console = NearbyMachine("AA:BB:CC:DD:EE:FF", "Private name", -55, listOf(bleUuid("1826"), bleUuid("fe13")), true)
    private val found = MachineState(phase = MachinePhase.FOUND, results = listOf(console))

    @Test fun waitForFullScanAndNeverBreakTiesByRssi() {
        assertEquals(console, found.soleConsole())
        assertNull(found.copy(results = listOf(console.copy(rssi = -90))).soleConsole())
        assertNull(found.copy(phase = MachinePhase.SCANNING).soleConsole())
        val other = console.copy(address = "other", rssi = -90, advertised = listOf(bleUuid("1826")))
        assertNull(found.copy(results = listOf(other)).soleConsole())
        assertNull(found.copy(results = listOf(console, other)).soleConsole())
        assertNull(found.copy(results = listOf(console.copy(connectable = false))).soleConsole())
    }

    @Test fun reportExcludesNamesAddressesAndNonFitnessPayloads() {
        val scan = found.copy(results = listOf(console, console.copy(advertised = listOf(bleUuid("180d")))))
        val report = scan.treadmillScanReport()
        assertTrue("devices=2 FTMS=1" in report)
        assertFalse("Private" in report || console.address in report || "180d" in report)
    }

    @Test fun onlyRequestOnceAndRecordEvenIfTheConsoleDeclines() {
        val waiting = MachineState(phase = MachinePhase.WAITING, selected = console, channel = MachineChannel.TREADMILL)
        for (status in GuestStatus.entries) {
            val state = waiting.copy(guestStatus = status)
            val expected = when (status) {
                GuestStatus.READY -> TreadmillAction.GUEST
                GuestStatus.ACCEPTED, GuestStatus.FAILED, GuestStatus.DECLINED -> TreadmillAction.RECORD
                else -> TreadmillAction.WAIT
            }
            assertEquals(expected, state.treadmillAction())
            assertEquals(TreadmillAction.FALLBACK, state.copy(channel = MachineChannel.BIKE).treadmillAction())
            assertEquals(TreadmillAction.RECORD, state.copy(phase = MachinePhase.LIVE).treadmillAction())
        }
    }
}
