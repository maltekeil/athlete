package malteish.athlete.ui.strength

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room3.withWriteTransaction
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.RoutineRow
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingSpan
import malteish.athlete.data.UnifiedDao
import malteish.athlete.plan.Activity
import malteish.athlete.plan.Routine
import malteish.athlete.plan.TrainingRow
import malteish.athlete.plan.awaitSet
import malteish.athlete.plan.reorderTraining
import malteish.athlete.strength.asRoutine
import malteish.athlete.strength.asStep
import malteish.athlete.plan.RoutineExchange
import malteish.athlete.recording.RecordingEngine
import malteish.athlete.recording.RecordingService
import malteish.athlete.recording.Sport
import malteish.athlete.recording.StartRequest
import malteish.athlete.recording.StrengthPulseChoice
import malteish.athlete.recording.Uuid7
import malteish.athlete.recording.afterSummary
import malteish.athlete.recording.forWorkout
import malteish.athlete.recording.wantsStrengthPulse
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.StrengthRepository
import malteish.athlete.strength.checkCatalogue

data class SavedRoutine(val id: String, val owner: String?, val routine: Routine)

/** For each imported template the stored one of the same name it may replace: the newest, and none twice. */
internal fun replaceable(imported: List<Routine>, stored: List<SavedRoutine>): List<SavedRoutine?> {
    val free = stored.filterTo(mutableListOf()) { it.owner == null }
    return imported.map { new -> free.lastOrNull { it.routine.name.trim() == new.name.trim() }?.also(free::remove) }
}

/** The new version of a template. Days chosen in the app stay if the file names none. */
internal fun Routine.replacing(old: Routine): Routine = if (dates.isEmpty()) copy(dates = old.dates) else this

/** Adds new templates and rewrites stored ones in place. Copies pinned to trainings are rows of their own and stay. */
internal suspend fun UnifiedDao.saveTemplates(rows: List<RoutineRow>) {
    for (row in rows) if (routine(row.id) == null) save(listOf(row)) else rewriteRoutine(row.id, row.content)
}

@HiltViewModel
class UnifiedViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val strength: StrengthRepository,
    private val engine: RecordingEngine,
) : ViewModel() {
    private val timeline = db.unifiedDao()
    private val lock = Mutex()
    private val subscribed = SharingStarted.WhileSubscribed(5_000)
    val log = db.planDao().observeLog().stateIn(viewModelScope, subscribed, TrainingLog())
    val routines = timeline.routines().map { rows ->
        rows.map { SavedRoutine(it.id, it.workoutId, Routine.decode(it.content)) }
    }.stateIn(viewModelScope, subscribed, emptyList())
    val live = engine.live
    internal val strengthPulse = engine.strengthPulse.asStateFlow()
    fun samples(id: String) = timeline.pulse(id)

    internal fun reorder(id: String, rows: List<TrainingRow>, reset: () -> Unit) = runAction(reset) { db.reorderTraining(id, rows) }

    private fun runAction(onFailure: () -> Unit = {}, block: suspend () -> Unit) = viewModelScope.launch {
        try {
            lock.withLock { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure()
            android.util.Log.e("Training", "Action failed", e)
            Toast.makeText(context, R.string.unified_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun id() = Uuid7.generate(engine.clock.nowUtcMs())

    /** Starts or stops the strap recording between sets so that it matches the pulse choice of this training. */
    private suspend fun reconcile(owner: String) {
        strengthPulse.value.forWorkout(owner)?.let { timeline.setOpenPulse(owner, it) }
        val active = live.value
        if (active.sessionId == null && wantsStrengthPulse(owner, timeline.open(owner), strengthPulse.value)) {
            engine.clearStartError()
            RecordingService.start(context, StartRequest(Sport.OTHER, false, unified = true, workoutId = owner, pulseOnly = true))
        } else if (active.part?.workoutId == owner) engine.refreshPulse(owner)
    }

    fun setStrengthPulse(owner: String, enabled: Boolean) = runAction {
        engine.strengthPulse.value = StrengthPulseChoice(owner, enabled)
        reconcile(owner)
    }

    fun pause(owner: String) = runAction {
        db.withWriteTransaction {
            check(db.strengthDao().activeWorkout()?.id == owner)
            if (timeline.open(owner).any { it.entryId == null }) return@withWriteTransaction
            val now = engine.clock.nowUtcMs()
            timeline.close(owner, now)
            timeline.saveSpans(listOf(TrainingSpan(id(), owner, null, now)))
        }
        engine.trainingPause(owner, true)
        reconcile(owner)
    }

    fun resume(owner: String) = runAction {
        db.withWriteTransaction {
            check(db.strengthDao().activeWorkout()?.id == owner)
            val now = engine.clock.nowUtcMs()
            timeline.endPauses(owner, now)
            db.awaitSet(owner, now)
        }
        engine.trainingPause(owner, false)
        reconcile(owner)
    }

    fun movementPulse(owner: String, enabled: Boolean) = runAction { engine.refreshPulse(owner, enabled) }

    fun stop(owner: String, finish: Boolean, done: () -> Unit) = runAction {
        if (finish) timeline.partsOf(owner).filter { it.sessionId != live.value.sessionId }.forEach { engine.finishInterrupted(it.sessionId) }
        val recording = live.value.part?.workoutId == owner
        if (recording) check(engine.stop(finishOwner = finish) != null)
        if (finish && !recording) strength.finish(owner) else if (!finish) reconcile(owner)
        done()
    }

    /** Back from the summary into the same training. */
    fun continueTraining(owner: String, done: () -> Unit) = runAction {
        if (strength.resume(owner)) {
            reconcile(owner)
            done()
        } else Toast.makeText(context, R.string.training_resume_blocked, Toast.LENGTH_LONG).show()
    }

    /** Closing the summary ends the pulse choice with the training. Exercises without a set stay for the next round. */
    fun closeSummary(owner: String) = runAction {
        engine.strengthPulse.value = strengthPulse.value.afterSummary(owner)
    }

    fun start(routine: Routine, done: (String) -> Unit) = runAction {
        routine.checkCatalogue(Catalogue(strength.snapshot().exercises))
        started(strength.start(null, routine = routine), done)
    }

    /** The same exercises again with last time's values, and the same movements between them. */
    fun repeat(activity: Activity, name: String, done: (String) -> Unit) = runAction {
        val source = activity.workout
        val routine = when {
            source == null -> Routine(name, listOf(activity.asStep()))
            activity.movements.isEmpty() -> null
            else -> activity.asRoutine(name, TrainingLog(spans = timeline.history(activity.id)))
        }
        routine?.validate()
        started(strength.start(null, repeat = source, routine = routine), done)
    }

    private suspend fun started(id: String?, done: (String) -> Unit) {
        if (id == null) Toast.makeText(context, R.string.restore_pending_blocks_recording, Toast.LENGTH_LONG).show()
        else {
            reconcile(id)
            done(id)
        }
    }

    fun save(items: List<Routine>, replace: String? = null, done: () -> Unit = {}) = save(items.map { replace to it }, done)

    /** Each template with the ID of the stored one it replaces, or null to add it. */
    fun save(items: List<Pair<String?, Routine>>, done: () -> Unit) = runAction {
        val catalogue = Catalogue(strength.snapshot().exercises)
        items.forEach { (_, routine) -> routine.checkCatalogue(catalogue) }
        val rows = items.map { (replace, routine) -> RoutineRow(replace ?: id(), null, routine.encode()) }
        db.withWriteTransaction { timeline.saveTemplates(rows) }
        done()
    }

    fun delete(id: String) = runAction { timeline.deleteRoutine(id) }

    fun preview(uri: Uri, done: (List<Routine>) -> Unit) = runAction {
        val catalogue = Catalogue(strength.snapshot().exercises)
        val items = withContext(Dispatchers.IO) {
            val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readNBytes(RoutineExchange.MAX_BYTES + 1) }
            require(bytes.size <= RoutineExchange.MAX_BYTES)
            RoutineExchange.parse(bytes.decodeToString(throwOnInvalidSequence = true)).routines.also { list ->
                list.forEach { it.checkCatalogue(catalogue) }
            }
        }
        done(items)
    }

    fun export(uri: Uri, items: List<Routine>) = runAction {
        withContext(Dispatchers.IO) {
            val bytes = RoutineExchange.of(items).encode().toByteArray()
            require(bytes.size <= RoutineExchange.MAX_BYTES)
            requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        }
        Toast.makeText(context, R.string.unified_exported, Toast.LENGTH_SHORT).show()
    }
}
