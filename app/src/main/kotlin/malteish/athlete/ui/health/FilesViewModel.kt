package malteish.athlete.ui.health

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.*
import malteish.athlete.R
import malteish.athlete.backup.BackupManager
import malteish.athlete.data.AppDatabase
import malteish.athlete.health.*
import malteish.athlete.recording.MorningGate
import malteish.athlete.recording.RecordingEngine
import malteish.waistline.InvalidBackup

private class Occupied : IllegalStateException()

@HiltViewModel
class FilesViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val backups: BackupManager,
    private val engine: RecordingEngine,
    private val morning: MorningGate,
) : ViewModel() {
    private val dao = db.healthDao()
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var status by mutableStateOf<List<FileStatus>>(emptyList())
        private set
    var review by mutableStateOf<FileReview?>(null)
        private set
    var notice by mutableIntStateOf(0)
        private set
    var editing by mutableStateOf<HealthDocument?>(null)
        private set
    private var editVersion: Long? = null
    var export by mutableStateOf<FileStatus?>(null)
    var includeOwn by mutableStateOf(false)
    var picking by mutableStateOf(TransferKind.DAY_TOTALS)
    var zone by mutableStateOf(ZoneId.systemDefault().id)

    private suspend fun checkIdle() {
        if (engine.live.value.sessionId != null || morning.running || backups.restoreReady() ||
            backups.status.value.running || db.strengthDao().activeWorkout() != null) throw Occupied()
    }

    private fun <T> work(failure: Int, action: suspend () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        error = null
        notice = 0
        viewModelScope.launch {
            try {
                done(withContext(Dispatchers.IO) { checkIdle(); action() })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Occupied) {
                error = context.getString(R.string.hc_files_busy)
            } catch (e: InvalidBackup) {
                error = context.getString(R.string.hc_bad_field, e.field)
            } catch (_: Exception) {
                error = context.getString(failure)
            } finally { busy = false }
        }
    }

    private suspend fun readStatus() = listOf(Origins.OPEN_SCALE, Origins.WAISTLINE).map { dao.fileStatus(it) }
    fun refresh() = work(R.string.hc_files_error, ::readStatus) { status = it }

    fun clear() {
        review = null
        export = null
        editing = null
        includeOwn = false
        error = null
        notice = 0
    }

    fun inspect(uri: Uri) {
        val kind = picking
        val selected = zone
        work(R.string.hc_invalid_file, {
            dao.reviewFile(context.cacheDir, context.contentResolver, uri, kind, ZoneId.of(selected))
        }) { review = it }
    }

    fun accept(file: FileReview, profileId: Long, activate: Boolean) {
        work(R.string.hc_import_failed, {
            dao.acceptFile(context.cacheDir, context.contentResolver, file, profileId, activate, ::checkIdle)
            readStatus()
        }) {
            status = it
            review = null
            notice = R.string.hc_import_done
        }
    }

    fun write(uri: Uri) {
        val selected = export ?: return
        val own = includeOwn
        work(R.string.hc_export_failed, {
            dao.exportFile(context.cacheDir, context.contentResolver, uri, selected, own)
        }) {
            notice = if (it) R.string.hc_export_done else R.string.hc_export_unverified
            export = null
            includeOwn = false
        }
    }

    fun erase(file: FileStatus) {
        work(R.string.hc_files_error, {
            dao.eraseFile(file.origin, file.version)
            readStatus()
        }) { status = it; notice = R.string.hc_erased }
    }

    fun edit(file: FileStatus) {
        work(R.string.hc_files_error, {
            check(dao.fileVersion(file.origin) == file.version)
            checkNotNull(dao.document(file.origin))
        }) {
            editVersion = file.version
            editing = it
        }
    }

    fun update(operation: (HealthDocument) -> HealthDocument) {
        val old = editing ?: return
        val version = editVersion
        work(R.string.hc_import_failed, {
            val revised = operation(old)
            check(revised.origin == old.origin)
            checkIdle()
            dao.storeDocument(revised, version, false)
            readStatus()
        }) {
            editing = null
            status = it
            notice = R.string.hc_updated
        }
    }
}
