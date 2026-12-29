package malteish.athlete.sensor

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TreadmillArchiveTest {
    @get:Rule val folder = TemporaryFolder()
    private val directory get() = File(folder.root, "logs")
    private fun reopen() = TreadmillArchive(directory)

    @Test fun emptyAndFailedScansSurviveRestartAndClear() {
        val empty = MachineState(phase = MachinePhase.FOUND).treadmillScanReport()
        val failure = MachineState(phase = MachinePhase.SCAN_FAILED, code = 2).treadmillScanReport()
        assertTrue("devices=0" in empty)
        assertTrue("error=2" in failure)
        val archive = reopen()
        assertFalse(archive.available(0))
        archive.write(TreadmillAttempt(true, 9), empty, 9)
        archive.write(TreadmillAttempt(true, 10), failure, 10)
        File(directory, "writing").writeText("incomplete")
        assertEquals("$failure\n---\n$empty", reopen().export(11))
        reopen().clear()
        assertFalse(reopen().available(12))
        assertTrue(directory.listFiles()!!.isEmpty())
    }

    @Test fun snapshotsReplaceOneAttemptWithoutExtendingRetention() {
        val attempt = TreadmillAttempt(false, 1)
        val day = TreadmillArchive.LIFETIME_MS
        reopen().write(attempt, "connecting", 1)
        reopen().write(attempt, "complete", 100)
        assertEquals("complete", reopen().export(day))
        assertEquals("", reopen().export(day + 1))
        assertFalse(reopen().write(attempt, "late update", day + 2))
        assertTrue(directory.listFiles()!!.isEmpty())
    }

    @Test fun limitsAreIndependentAndClockRollbackCannotExtendLifetime() {
        val archive = reopen()
        for (start in 1L..14L) {
            archive.write(TreadmillAttempt(true, start), "s$start", start)
            archive.write(TreadmillAttempt(false, start), "c$start", start)
        }
        val expected = (14 downTo 3).map { "s$it" } + listOf("c14", "c13", "c12")
        assertEquals(expected, reopen().export(15).split("\n---\n"))
        assertFalse(reopen().available(0))
        assertTrue(directory.listFiles()!!.isEmpty())
    }
}
