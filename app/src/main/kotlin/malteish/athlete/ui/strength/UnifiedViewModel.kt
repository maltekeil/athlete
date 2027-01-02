package malteish.athlete.ui.strength

import android.content.ClipboardManager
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingSpan
import malteish.athlete.plan.Activity
import malteish.athlete.plan.Routine
import malteish.athlete.plan.TemplateHistory
import malteish.athlete.plan.TrainingRow
import malteish.athlete.plan.awaitSet
import malteish.athlete.plan.removeTemplate
import malteish.athlete.plan.reorderTraining
import malteish.athlete.plan.saveTemplate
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

/** For each imported template the stored one of the same name it may follow as a new version: the newest, and none twice. */
internal fun replaceable(imported: List<Routine>, stored: List<SavedRoutine>): List<SavedRoutine?> {
    val free = stored.filterTo(mutableListOf()) { it.owner == null }
    return imported.map { new -> free.lastOrNull { it.routine.name.trim() == new.name.trim() }?.also(free::remove) }
}

/** The new version of a template. Days chosen in the app stay if the file names none. */
internal fun Routine.replacing(old: Routine): Routine = if (dates.isEmpty()) copy(dates = old.dates) else this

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
    val history = timeline.routineHistory().map(::TemplateHistory).flowOn(Dispatchers.Default).stateIn(viewModelScope, subscribed, null)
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

    fun start(template: SavedRoutine, done: (String) -> Unit) = runAction {
        template.routine.checkCatalogue(Catalogue(strength.snapshot().exercises))
        started(strength.start(null, routine = template.routine, version = template.id), done)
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

    fun save(items: List<Routine>, replace: String? = null, done: () -> Unit = {}) = store(items.map { replace to it }, always = false, done)

    /** Each template with the ID of the version it follows, or null for one of its own. Every one gets a row of its own. */
    fun import(items: List<Pair<String?, Routine>>) = store(items, always = true) {}

    private fun store(items: List<Pair<String?, Routine>>, always: Boolean, done: () -> Unit) = runAction {
        val catalogue = Catalogue(strength.snapshot().exercises)
        items.forEach { (_, routine) -> routine.checkCatalogue(catalogue) }
        db.withWriteTransaction {
            for ((replaces, routine) in items) timeline.saveTemplate(routine, replaces, always, id(), engine.clock.nowUtcMs())
        }
        done()
    }

    fun delete(id: String) = runAction { db.withWriteTransaction { timeline.removeTemplate(id, engine.clock.nowUtcMs()) } }

    fun preview(uri: Uri, done: (List<Routine>) -> Unit) = runAction {
        val catalogue = Catalogue(strength.snapshot().exercises)
        val items = withContext(Dispatchers.IO) {
            val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readNBytes(RoutineExchange.MAX_BYTES + 1) }
            require(bytes.size <= RoutineExchange.MAX_BYTES)
            readPlan(bytes.decodeToString(throwOnInvalidSequence = true), catalogue)
        }
        done(items)
    }

    private var pasting: Job? = null

    /**
     * Reads the clipboard at once, so call it only for a tap on the import. Checking the text may wait for another action,
     * further taps until then do nothing.
     */
    internal fun previewPasted(done: (PastedPlan) -> Unit) {
        if (pasting?.isActive == true) return
        val copied = copiedText()
        pasting = runAction {
            val catalogue = Catalogue(strength.snapshot().exercises)
            done(withContext(Dispatchers.Default) { readPastedPlan(copied, catalogue) })
        }
    }

    /** Empty if nothing was copied, null if it is not text or Android does not hand it over. */
    private fun copiedText(): String? = try {
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
        if (clip == null || clip.itemCount == 0) "" else clip.getItemAt(0).text?.toString()
    } catch (_: RuntimeException) {
        null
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
