package malteish.athlete.sensor

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.ui.report
import malteish.athlete.ui.visitReport
import org.junit.Test

class LifeFitnessGuestTest {
    @Test fun cancellingStopsOutstandingWritesAndLateEvents() {
        for (confirmed in listOf(false, true)) {
            val session = LifeFitnessGuest(true)
            session.start()
            session.written(true)
            if (confirmed) session.event(byteArrayOf(7))
            session.cancel()
            assertEquals(GuestStatus.FAILED, session.status)
            assertNull(session.pending)
            assertNull(session.event(byteArrayOf(7)))
            assertNull(session.written(true))
        }
    }

    @Test fun onlyConfirmedConsoleGetsTheChosenConstants() {
        for (test in listOf(false, true)) {
            val session = LifeFitnessGuest(test)
            assertNull(session.event(byteArrayOf(7)))
            assertEquals(GuestWrite.REQUEST, session.start())
            assertNull(session.start())
            assertNull(session.written(true))
            assertNull(session.event(byteArrayOf(4, 1)))
            assertEquals(GuestStatus.REQUESTED, session.status)
            var step = session.event(byteArrayOf(7))
            val writes = mutableListOf<String>()
            while (step != null) {
                assertTrue(step.service == lfProfile || step.service == lfControl)
                writes.add(step.bytes().toHexString())
                step = session.written(true)
            }
            val profile = if (test) listOf("2300", "00", "b036", "af00") else emptyList()
            assertEquals(listOf("4174686c657465", "47617374") + profile + listOf("01", "02"), writes)
            assertEquals(GuestStatus.SENDING, session.status)
            session.event(byteArrayOf(4, 1))
            assertEquals(GuestStatus.ACCEPTED, session.status)
            assertNull(session.start())
        }
    }

    @Test fun earlyResponsesAreSerializedAndFailureStopsAllWrites() {
        val session = LifeFitnessGuest(true)
        session.start()
        assertNull(session.event(byteArrayOf(7)))
        assertEquals(GuestWrite.FIRST, session.written(true))
        assertNull(session.written(false))
        assertEquals(GuestStatus.FAILED, session.status)
        assertNull(session.event(byteArrayOf(7)))
        assertNull(session.written(true))
        val denied = LifeFitnessGuest(false)
        denied.start()
        denied.event(byteArrayOf(4, 0))
        assertEquals(GuestStatus.DECLINED, denied.status)
        assertNull(denied.written(true))
    }

    @Test fun summaryKeepsShapesAndCountsButNoRawValuesOrDeviceInformation() {
        val info = MachineDiagnostics(replies = mapOf(MachineProbe.MODEL to "private"))
            .measurement(byteArrayOf(1, 0), false, false)
            .measurement(byteArrayOf(0, 0, 23), true, false)
        val state = MachineState(channel = MachineChannel.TREADMILL, packets = 3, diagnostics = info)
        assertTrue("notifications=5 fragments=1 invalid=1" in state.report())
        assertFalse("private" in state.report())
        assertFalse("000017" in state.report())
        val history = listOf(state to "raw-data")
        assertFalse("raw-data" in history.visitReport(false))
        assertTrue("raw-data" in history.visitReport(true))
        assertEquals("03", MachineProbe.TRAINING.describe(byteArrayOf(1, 3, 32, 99)))
        assertEquals("04", MachineProbe.LF_EVENT.describe(byteArrayOf(4, 1, 32)))
    }

    @Test fun traceRetainsStartAndEndWithFixedBudget() {
        val trace = MachineTrace(10)
        repeat(2000) { trace.add(it + 10L, "event") }
        val text = trace.render()
        assertTrue(text.startsWith("+0ms event"))
        assertTrue(text.endsWith("+1999ms event\n"))
        assertTrue("1640 omitted" in text)
    }
}
