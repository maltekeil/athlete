package malteish.athlete.sensor

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TreadmillReportFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun leavingPageAndClearingCannotInterruptExport() = runBlocking {
        val archive = TreadmillArchive(File(folder.root, "logs"))
        archive.write(TreadmillAttempt(true, 1), "devices=0", 1)
        val files = TreadmillReportFiles(this)
        val closing = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val document = object : ByteArrayOutputStream() {
            override fun close() {
                closing.complete(Unit)
                check(release.await(10, TimeUnit.SECONDS))
                super.close()
            }
        }
        var resets = 0
        fun clear() = files.clear(reset = { resets++ }, delete = { archive.clear() })
        val page = launch(start = CoroutineStart.UNDISPATCHED) {
            files.export({ archive.export(1) }, { document })
            awaitCancellation()
        }
        // Both actions happen before the archive job runs or another UI frame can disable the buttons.
        clear()
        page.cancel()
        try {
            withTimeout(5_000) { closing.await() }
            clear()
            assertFalse(files.preparePicker())
            files.export({ "duplicate" }, { document })
            assertEquals(ReportStatus.WRITING, files.status.value)
            assertEquals(0, resets)
            assertTrue(archive.available(1))
        } finally {
            release.countDown()
        }
        withTimeout(5_000) { files.status.first { !it.busy } }
        assertEquals(ReportStatus.WRITTEN, files.status.value)
        assertEquals("devices=0", document.toString("UTF-8"))
        clear()
        clear()
        files.export({ "late" }, { document })
        assertEquals(ReportStatus.CLEARING, files.status.value)
        withTimeout(5_000) { files.status.first { !it.busy } }
        assertEquals(1, resets)
        assertFalse(archive.available(1))
        assertEquals("devices=0", document.toString("UTF-8"))
    }

    @Test fun providerCloseFailureAllowsRetry() = runBlocking {
        val files = TreadmillReportFiles(this)
        files.export({ "scan" }, {
            object : ByteArrayOutputStream() {
                override fun close() = throw IOException("close failed")
            }
        })
        assertEquals(ReportStatus.FAILED, withTimeout(5_000) { files.status.first { !it.busy } })
        val retry = ByteArrayOutputStream()
        files.export({ "scan" }, { retry })
        assertEquals(ReportStatus.WRITTEN, withTimeout(5_000) { files.status.first { !it.busy } })
        assertEquals("scan", retry.toString("UTF-8"))
        assertTrue(files.preparePicker())
        assertEquals(ReportStatus.IDLE, files.status.value)
    }
}
