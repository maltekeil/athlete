package malteish.athlete.ui.strength

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.StrengthImport
import malteish.athlete.strength.StrengthRepository
import malteish.athlete.strength.Template
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.errorReport

/** Outcome of an import as the data screen shows it. */
sealed interface ImportUi {
    data object Idle : ImportUi
    data object Working : ImportUi
    data class Done(val added: Int, val unchanged: Int) : ImportUi
    data class Rejected(val report: String, val count: Int) : ImportUi
    data class Failed(val message: String?) : ImportUi
}

@HiltViewModel
class StrengthViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: StrengthRepository,
    private val database: malteish.athlete.data.AppDatabase,
) : ViewModel() {
    val data: StateFlow<StrengthData?> = repository.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val showRir: StateFlow<Boolean> = repository.showRir

    private val _import = MutableStateFlow<ImportUi>(ImportUi.Idle)
    val import: StateFlow<ImportUi> = _import.asStateFlow()

    init {
        viewModelScope.launch { repository.loadSettings() }
    }

    fun now(): Long = repository.now()

    fun catalogue(data: StrengthData?): Catalogue = Catalogue(data?.exercises.orEmpty())

    fun active(data: StrengthData?): Workout? = data?.workouts?.firstOrNull { it.state == WorkoutState.ACTIVE }

    fun start(template: Template?, repeat: Workout? = null, first: String? = null, onStarted: (String) -> Unit) {
        viewModelScope.launch {
            val id = repository.start(template, repeat = repeat, first = first)
            if (id == null) {
                Toast.makeText(context, R.string.restore_pending_blocks_recording, Toast.LENGTH_LONG).show()
            } else {
                onStarted(id)
            }
        }
    }

    fun createManual(date: LocalDate, time: LocalTime, minutes: Int, first: String? = null, onCreated: (String) -> Unit) {
        viewModelScope.launch { onCreated(repository.createManual(date, time, minutes, first = first)) }
    }

    fun finish(id: String) = launch { repository.finish(id) }
    fun delete(id: String, onDone: () -> Unit) = viewModelScope.launch {
        repository.delete(id)
        onDone()
    }

    fun addExercise(workoutId: String, ref: String, onAdded: (String) -> Unit = {}) = launch {
        onAdded(repository.addExercise(workoutId, ref))
    }
    fun removeEmptyEntry(entryId: String) = launch { repository.removeEmptyEntry(entryId) }

    /** Workout entries with a set save in progress. Accessed on the ViewModel's main dispatcher. */
    private val confirming = mutableSetOf<String>()

    /** Confirms a set; [onSaved] gets its id once it is stored, so the screen can offer to take it back. */
    fun confirm(workoutId: String, entryId: String, values: SetValues, rir: Double?, flags: SetFlags, addedLater: Boolean, onSaved: (String) -> Unit) {
        viewModelScope.launch {
            if (!confirming.add(entryId)) return@launch
            val id = try {
                repository.confirmSet(workoutId, entryId, values, rir, flags, addedLater)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("StrengthViewModel", "Could not save set", e)
                Toast.makeText(context, R.string.strength_confirm_failed, Toast.LENGTH_LONG).show()
                return@launch
            } finally {
                confirming.remove(entryId)
            }
            onSaved(id)
        }
    }

    fun withdraw(workoutId: String, setId: String) = launch { repository.withdraw(workoutId, setId) }
    fun restore(workoutId: String, setId: String) = launch { repository.restore(workoutId, setId) }
    fun correct(workoutId: String, current: EffectiveSet, values: SetValues, rir: Double?, flags: SetFlags) =
        launch { repository.correctSet(workoutId, current, values, rir, flags) }
    fun changeExercise(workoutId: String, entryId: String, ref: String) = launch { repository.changeExercise(workoutId, entryId, ref) }
    fun revoke(correctionId: String) = launch { repository.revoke(correctionId) }
    fun setRating(workoutId: String, rpe: Int?) = launch { repository.setRating(workoutId, rpe) }
    fun setEntryNote(entryId: String, note: String) = launch { repository.setEntryNote(entryId, note) }
    fun setWorkoutNote(workoutId: String, note: String) = launch { repository.setWorkoutNote(workoutId, note) }
    fun setBodyWeight(workoutId: String, grams: Long?) = launch { repository.setBodyWeight(workoutId, grams) }
    fun setSuperset(workout: Workout, index: Int, linked: Boolean, previous: Int = index - 1) =
        launch { repository.setSuperset(workout, index, linked, previous) }

    fun saveTemplate(template: Template) = launch { repository.saveTemplate(template) }
    fun deleteTemplate(id: String) = launch { repository.deleteTemplate(id) }

    fun saveExercise(exercise: Exercise) = launch { repository.saveExercise(exercise) }

    /** Moves all logged with [from] to [to]; [onDone] gets false if a plan still schedules [from]. */
    fun mergeExercise(from: Exercise, to: Exercise, onDone: (Boolean) -> Unit) = launch { onDone(repository.mergeExercise(from, to)) }
    fun createdNow(): Long = repository.newExerciseCreatedUtcMs()

    fun setShowRir(on: Boolean) = launch { repository.setShowRir(on) }

    // ------------------------------------------------------------ files

    fun exportJson(uri: Uri, onDone: (Boolean) -> Unit) = write(uri, onDone) { repository.exportJson() }
    fun exportCsv(uri: Uri, language: String, onDone: (Boolean) -> Unit) = write(uri, onDone) { repository.exportCsv(language) }

    // Retain the reviewed snapshot while the system document picker is open, including rotation.
    internal val coachPreview = androidx.compose.runtime.mutableStateOf<CoachExport?>(null)
    internal val coachBusy = androidx.compose.runtime.mutableStateOf(false)
    internal val coachWritten = androidx.compose.runtime.mutableStateOf<Boolean?>(null)

    override fun onCleared() {
        coachPreview.value?.discard()
    }

    private val profiles = context.getSharedPreferences("coach_profiles", Context.MODE_PRIVATE)

    internal fun coachProfiles() = profiles.all.mapNotNull { (name, value) ->
        runCatching { name to CoachProfile.decode(value as String) }.getOrNull()
    }.toMap().toSortedMap()

    internal fun storeProfile(previous: String?, name: String, profile: CoachProfile?) {
        val change = profiles.edit()
        if (previous != null) change.remove(previous)
        if (profile != null) change.putString(name, profile.encode())
        change.apply()
    }

    internal suspend fun coachDates() = database.healthDao().coachDates()

    internal suspend fun prepareCoach(data: StrengthData, from: LocalDate, to: LocalDate, profile: CoachProfile, lang: String) =
        withContext(Dispatchers.IO) { CoachBuilder(context, database, data, from, to, profile, lang).build() }

    internal fun exportCoach(uri: Uri, report: CoachExport, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = runCatching {
            withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use(report::write)
            }
        }.isSuccess
        onDone(ok)
    }

    private fun write(uri: Uri, onDone: (Boolean) -> Unit, content: suspend () -> String) {
        viewModelScope.launch {
            val ok = runCatching {
                val text = content()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.isSuccess
            onDone(ok)
        }
    }

    fun importFrom(uri: Uri) {
        _import.value = ImportUi.Working
        viewModelScope.launch {
            _import.value = try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        // Exchange files are small; refuse anything absurdly large instead of reading it into memory.
                        val bytes = input.readNBytes(MAX_IMPORT_BYTES + 1)
                        require(bytes.size <= MAX_IMPORT_BYTES) { "file larger than ${MAX_IMPORT_BYTES / 1_000_000} MB" }
                        bytes.toString(Charsets.UTF_8)
                    }
                }
                when (val r = repository.import(text)) {
                    is StrengthImport.Invalid -> ImportUi.Rejected(errorReport(r.errors), r.errors.size)
                    is StrengthImport.Ready -> ImportUi.Done(r.toAdd.exercises.size + r.toAdd.templates.size + r.toAdd.workouts.size, r.unchanged)
                }
            } catch (e: Exception) {
                ImportUi.Failed(e.message)
            }
        }
    }

    fun clearImport() {
        _import.value = ImportUi.Idle
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        const val MAX_IMPORT_BYTES = 10_000_000
    }
}
