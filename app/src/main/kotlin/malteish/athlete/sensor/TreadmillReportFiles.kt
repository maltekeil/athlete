package malteish.athlete.sensor

import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class ReportStatus(val busy: Boolean = false) {
    IDLE, WRITING(true), WRITTEN, FAILED, CLEARING(true)
}

/** Commands start on the main looper. The machine owns the work even when the screen disappears. */
internal class TreadmillReportFiles(private val archiveScope: CoroutineScope) {
    private val current = MutableStateFlow(ReportStatus.IDLE)
    val status = current.asStateFlow()

    fun preparePicker(): Boolean {
        if (current.value.busy) return false
        // Cancelling the picker must not bring back a previous success message.
        current.value = ReportStatus.IDLE
        return true
    }

    fun export(report: () -> String, open: () -> OutputStream) {
        if (current.value.busy) return
        current.value = ReportStatus.WRITING
        archiveScope.launch {
            val written = runCatching {
                val text = report()
                check(text.isNotEmpty())
                // A slow document provider must not block new BLE checkpoints.
                withContext(Dispatchers.IO) {
                    open().bufferedWriter().use { it.write(text) }
                }
            }.isSuccess
            current.value = if (written) ReportStatus.WRITTEN else ReportStatus.FAILED
        }
    }

    fun clear(reset: () -> Unit, delete: () -> Unit) {
        if (current.value.busy) return
        current.value = ReportStatus.CLEARING
        reset()
        archiveScope.launch {
            try {
                delete()
            } finally {
                current.value = ReportStatus.IDLE
            }
        }
    }
}
