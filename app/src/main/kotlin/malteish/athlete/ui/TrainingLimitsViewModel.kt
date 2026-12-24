package malteish.athlete.ui

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room3.withWriteTransaction
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import malteish.athlete.R
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.COMPARISON_KEY
import malteish.athlete.data.LIMITS_KEY
import malteish.athlete.data.SettingEntity
import malteish.athlete.data.TrainingExtras
import malteish.athlete.data.coverageKey
import malteish.athlete.data.decodeLimits
import malteish.athlete.data.encodeLimits
import malteish.athlete.data.trainingExtrasKey
import malteish.athlete.recording.MachineSample
import malteish.athlete.recording.SessionState
import malteish.athlete.strength.WorkoutState
import malteish.athlete.training.TrainingLimit

/** Null content signals a damaged setting. Never overwrite one when an editor opens. */
internal data class ReadSetting<T>(val content: T?)

@HiltViewModel
internal class TrainingLimitsViewModel @Inject constructor(
    private val db: AppDatabase,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {
    private val settings = db.settingDao()
    private val sharing = SharingStarted.WhileSubscribed(5_000)
    val limits = settings.observe(LIMITS_KEY).distinctUntilChanged().map {
        ReadSetting(runCatching { decodeLimits(it) }.getOrNull())
    }.stateIn(viewModelScope, sharing, null)
    val enabled = settings.observe(COMPARISON_KEY).map { it == null || it == "true" }.stateIn(viewModelScope, sharing, null)
    val estimates = db.sessionDao().speedEntriesWithoutDistance().map { rows ->
        rows.filter { MachineSample.decode(it.machine)?.distanceM == null }.map { it.id }.toSet()
    }.stateIn(viewModelScope, sharing, null)

    fun coverage(date: LocalDate) = settings.observe(coverageKey(date)).map { it.orEmpty() }
    fun extras(id: String, strength: Boolean) = settings.observe(trainingExtrasKey(id, strength)).distinctUntilChanged().map {
        ReadSetting(runCatching { TrainingExtras.decode(it) }.getOrNull())
    }

    private fun write(saved: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                db.withWriteTransaction { block() }
                saved()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(context, R.string.tl_save_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun saveLimit(previous: TrainingLimit?, next: TrainingLimit?, saved: () -> Unit) = write(saved) {
        val all = decodeLimits(settings.get(LIMITS_KEY))
        val id = requireNotNull(next ?: previous).id
        check(all.find { it.id == id } == previous)
        val changed = all.filterNot { it.id == id } + listOfNotNull(next)
        if (changed.isEmpty()) settings.remove(LIMITS_KEY) else settings.put(SettingEntity(LIMITS_KEY, encodeLimits(changed)))
    }

    fun setEnabled(show: Boolean) = write { settings.put(SettingEntity(COMPARISON_KEY, show.toString())) }

    fun confirm(date: LocalDate, fingerprint: String?) = write {
        val key = coverageKey(date)
        if (fingerprint == null) settings.remove(key) else settings.put(SettingEntity(key, fingerprint))
    }

    fun saveExtras(id: String, strength: Boolean, previous: TrainingExtras, next: TrainingExtras, saved: () -> Unit) = write(saved) {
        // Check the owner in the very transaction inserting the setting, also if deletion raced an open editor.
        if (strength) check(db.strengthDao().workout(id)?.state == WorkoutState.FINISHED.id)
        else check(db.sessionDao().session(id)?.state == SessionState.FINISHED.name && db.unifiedDao().part(id) == null)
        val key = trainingExtrasKey(id, strength)
        check(TrainingExtras.decode(settings.get(key)) == previous)
        val value = next.encode()
        if (value == null) settings.remove(key) else settings.put(SettingEntity(key, value))
    }
}
