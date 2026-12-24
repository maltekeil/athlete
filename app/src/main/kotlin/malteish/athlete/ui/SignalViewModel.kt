package malteish.athlete.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.backup.BackupManager
import malteish.athlete.backup.RestoreSwitch
import malteish.athlete.data.SessionDao
import malteish.athlete.recording.RawSignalCsv
import malteish.athlete.recording.RawSignalFile
import malteish.athlete.recording.RecordingEngine
import malteish.athlete.recording.SessionDetails
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.SignalSeries
import malteish.athlete.recording.SignalTable
import malteish.athlete.recording.toFix

internal data class RawInventory(val hasRr: Boolean, val files: List<RawSignalFile>)

internal sealed interface SignalExport {
    data class Table(val table: SignalTable, val selected: Set<Int>) : SignalExport
    data object Rr : SignalExport
    data class File(val file: RawSignalFile) : SignalExport
}

@HiltViewModel
internal class SignalViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dao: SessionDao,
    private val backups: BackupManager,
    private val engine: RecordingEngine,
) : ViewModel() {
    var busy by mutableStateOf(false)
        private set
    var rawMessage by mutableIntStateOf(0)
        private set
    var tableMessage by mutableIntStateOf(0)
        private set
    var revision by mutableIntStateOf(0)
        private set

    suspend fun table(d: SessionDetails, series: SignalSeries, filtered: Boolean, gaps: Boolean) = withContext(Dispatchers.IO) {
        val fixes = if (series == SignalSeries.GPS && !filtered) {
            dao.fixesThrough(d.session.id, d.endUtcMs).map { it.toFix() }
        } else emptyList()
        SignalTable.build(d, series, filtered, gaps, fixes)
    }

    suspend fun inventory(id: String) = withContext(Dispatchers.IO) {
        RawInventory(dao.rrPackets(id, Long.MIN_VALUE, 1).isNotEmpty(), RawSignalFile.list(context.filesDir, id))
    }

    // Snapshot the selection and cut-off before opening the picker. Never substitute a different selection on return.
    private class Pending(val id: String, val endMs: Long, val request: SignalExport)
    private var pending: Pending? = null

    fun prepare(d: SessionDetails, request: SignalExport) {
        busy = true
        pending = Pending(d.session.id, d.endUtcMs, request)
        if (request is SignalExport.Table) tableMessage = 0 else rawMessage = 0
    }

    fun picked(uri: Uri?, failed: Boolean = false) {
        val job = pending
        pending = null
        if (job != null && uri == null) busy = false
        if (uri == null && !failed) return
        if (job == null) {
            tableMessage = R.string.signals_retry
            rawMessage = R.string.signals_retry
            return
        }
        val table = job.request is SignalExport.Table
        fun feedback(message: Int) {
            if (table) tableMessage = message else rawMessage = message
        }
        if (uri == null) return feedback(R.string.signals_failed)
        feedback(R.string.signals_writing)
        viewModelScope.launch {
            try {
                val complete = withContext(Dispatchers.IO) {
                    val session = checkNotNull(dao.session(job.id))
                    check(session.state == SessionState.FINISHED.name)
                    check((session.endUtcMs ?: session.lastPersistedUtcMs ?: session.startUtcMs) == job.endMs)
                    val stream = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                    stream.bufferedWriter(Charsets.UTF_8).use { out ->
                        when (val request = job.request) {
                            is SignalExport.Table -> {
                                request.table.write(out, request.selected)
                                true
                            }
                            SignalExport.Rr -> {
                                RawSignalCsv.rr(out, job.endMs) { after, size -> dao.rrPackets(job.id, after, size) }
                                check(dao.session(job.id) != null)
                                true
                            }
                            is SignalExport.File -> request.file.open(context.filesDir).use { input ->
                                val committed = dao.rawStreams(job.id).singleOrNull { it.fileName == request.file.path }
                                RawSignalCsv.frames(out, input, request.file, job.endMs, committed?.byteCount ?: 0L)
                            }
                        }
                    }
                }
                feedback(if (complete) R.string.signals_saved else R.string.signals_torn)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback(R.string.signals_failed)
            } finally {
                busy = false
            }
        }
    }

    fun remove(file: RawSignalFile, onChanged: () -> Unit) {
        if (busy) return
        busy = true
        rawMessage = 0
        viewModelScope.launch {
            try {
                rawMessage = withContext(Dispatchers.IO) {
                    // A running backup may still open captured files after releasing recordingStart.
                    // A new one cannot capture its snapshot until we have removed both row and file.
                    RestoreSwitch.recordingStart.withLock {
                        if (backups.status.value.running || RestoreSwitch.pending(context.filesDir) ||
                            engine.live.value.sessionId == file.id
                        ) return@withLock R.string.signals_blocked
                        withContext(NonCancellable) {
                            file.remove(context.filesDir, dao::detachRawChannel)
                        }
                        R.string.signals_removed
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                rawMessage = R.string.signals_remove_failed
            } finally {
                busy = false
                revision++
                onChanged()
            }
        }
    }
}
