package malteish.athlete.ui

import kotlin.test.assertEquals
import kotlin.test.assertNull
import malteish.athlete.R
import malteish.athlete.sensor.MachinePhase
import malteish.athlete.sensor.MachineState
import malteish.athlete.sensor.NearbyMachine
import malteish.athlete.sensor.bleUuid
import org.junit.Test

class TreadmillScanResultTest {
    private val console = NearbyMachine("console", "Console", -55, listOf(bleUuid("1826"), bleUuid("fe13")), true)
    private val strap = console.copy(address = "strap", advertised = listOf(bleUuid("180d")))

    private fun scan(vararg devices: NearbyMachine) =
        MachineState(phase = MachinePhase.FOUND, results = devices.toList()).treadmillScanResult()

    @Test fun emptyScanShowsOnlyTheEmptyMessage() {
        assertEquals(TreadmillScanResult(R.string.machine_empty), scan())
    }

    @Test fun visibleDevicesWithoutConnectableFtmsShowNoMatch() {
        assertEquals(TreadmillScanResult(R.string.treadmill_no_match), scan(strap, console.copy(connectable = false)))
    }

    @Test fun multipleCandidatesOfferOnlyConnectableFtmsDevices() {
        val other = console.copy(address = "other", rssi = -85)
        assertEquals(TreadmillScanResult(R.string.treadmill_choose, choices = listOf(console, other)), scan(console, strap, other))
    }

    @Test fun singleWeakCandidateStillNeedsSelection() {
        val weak = console.copy(rssi = -85)
        assertEquals(TreadmillScanResult(R.string.treadmill_choose, choices = listOf(weak)), scan(weak))
    }

    @Test fun singleMatchingConsoleConnectsOnlyAfterScanFinishes() {
        assertNull(MachineState(phase = MachinePhase.SCANNING, results = listOf(console)).treadmillScanResult())
        assertEquals(TreadmillScanResult(R.string.machine_connecting, automatic = console), scan(strap, console))
    }
}
