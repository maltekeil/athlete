package malteish.athlete.ui.strength

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.plan.Move
import malteish.athlete.plan.Prefill
import malteish.athlete.plan.ROWING
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.plan.TrainingRow
import malteish.athlete.plan.movement
import malteish.athlete.plan.movementKey
import malteish.athlete.plan.movementSport
import malteish.athlete.plan.ownActivity
import malteish.athlete.plan.recentExercises
import malteish.athlete.plan.toMove
import malteish.athlete.plan.toTemplate
import malteish.athlete.plan.trainingRows
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Sport
import malteish.athlete.recording.StartRequest
import malteish.athlete.recording.wantsStrengthPulse
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveEntry
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LastTime
import malteish.athlete.strength.StrengthCorrections
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.TemplateItem
import malteish.athlete.strength.Workout
import malteish.athlete.strength.asTemplate
import malteish.athlete.strength.canReassign
import malteish.athlete.strength.comparison
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.strength.fromTemplate
import malteish.athlete.strength.lastLiveSet
import malteish.athlete.strength.latestPerformed
import malteish.athlete.strength.liveRecord
import malteish.athlete.strength.loadUnit
import malteish.athlete.strength.prescriptions
import malteish.athlete.strength.restMs
import malteish.athlete.strength.setsOf
import malteish.athlete.strength.suggestedFlags
import malteish.athlete.ui.AppViewModel
import malteish.athlete.ui.Format
import malteish.athlete.ui.InterruptedCard
import malteish.athlete.ui.Muted
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.dayLabel
import malteish.athlete.ui.movementTitle
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.rememberKeepAboveKeyboard
import malteish.athlete.ui.rememberMovementStart
import malteish.athlete.ui.tabular

/** The exercise worked on last, or the first one: what is open when the training comes up again. */
internal fun initiallyOpen(entries: List<EffectiveEntry>): List<String> = listOfNotNull(
    (entries.filter { it.sets.isNotEmpty() }.maxByOrNull { e -> e.sets.maxOf { it.set.confirmedUtcMs } } ?: entries.firstOrNull())?.entry?.id,
)

/** What was typed belongs to an exercise in its place in the list, so changing the exercise never confirms it for another one. */
internal typealias DraftKey = Pair<String, String>
internal val EffectiveEntry.draftKey: DraftKey get() = entry.id to exerciseRef

/** A quick undo returns the exact set to the front of the queue, preserving other, even half-typed, input. */
internal data class PendingSet(val draft: SetDraft, val undoneId: String? = null, val copied: Boolean = false)

internal data class SetInput(val rows: List<PendingSet> = emptyList()) {
    val showList: Boolean get() = rows.size > 1 || rows.firstOrNull()?.copied == true
    fun edit(index: Int, draft: SetDraft): SetInput {
        if (rows.isEmpty()) return SetInput(listOf(PendingSet(draft)))
        return SetInput(rows.toMutableList().apply { set(index, rows[index].copy(draft = draft)) })
    }
    fun remove(index: Int) = SetInput(rows.filterIndexed { i, _ -> i != index })
    fun undo(id: String, draft: SetDraft) = SetInput(listOf(PendingSet(draft, id)) + restore(id).rows)
    fun restore(id: String) = SetInput(rows.filterNot { it.undoneId == id })
}

/**
 * Whether a card drawn with [drawn] is still current. For a moment after a save it is not: a tap would then store the
 * confirmed values again and use up the next copied row. [stored] is the last set saved from this card.
 */
internal fun EffectiveEntry.upToDate(drawn: SetInput, current: SetInput, stored: String?): Boolean =
    drawn == current && (stored == null || sets.any { it.set.id == stored })

/** Only exercises measured alike can replace each other, also before the first set: the change can be revoked later. */
internal fun EffectiveEntry.exchangeProfile(catalogue: Catalogue): MeasurementProfile? = catalogue[exerciseRef]?.profile

/** Whether the logged sets keep their values as sets of [exercise]. Withdrawn sets and original values can come back. */
internal fun EffectiveEntry.canBecome(exercise: Exercise, catalogue: Catalogue): Boolean {
    val profile = exchangeProfile(catalogue) ?: return true
    return canReassign(profile, exercise.profile, loaded = sets.any { it.values.loadMilli != null || it.set.values.loadMilli != null })
}

/** Everything a card needs besides the exercise itself. */
private class CardActions(
    val toggle: () -> Unit, val confirm: (Float?, Offset?) -> Unit, val draft: (SetDraft) -> Unit, val undo: (EffectiveSet) -> Unit,
    val restore: (EffectiveSet) -> Unit, val edit: (EffectiveSet) -> Unit, val note: () -> Unit, val history: () -> Unit,
    val change: () -> Unit, val remove: (() -> Unit)?, val copy: (() -> Unit)?, val superset: Pair<Int, () -> Unit>?,
    val up: (() -> Unit)?, val down: (() -> Unit)?,
)

/** After a set has been logged, only an explicit circuit shortcut can confirm another from a folded card. */
internal fun EffectiveEntry.foldedReceipt(quickSets: Boolean): EffectiveSet? =
    if (quickSets) null else sets.lastOrNull { it.counts }

/** Exercises fold independently, with movements between them (spec 6). */
@Composable
internal fun TrainingList(
    workout: Workout, d: StrengthData, vm: StrengthViewModel, unified: UnifiedViewModel, navigator: Navigator,
    app: AppViewModel = viewModel(), planVm: PlanViewModel = viewModel(),
) {
    val id = workout.id
    val log by unified.log.collectAsStateWithLifecycle()
    val routines by unified.routines.collectAsStateWithLifecycle()
    val capture by unified.live.collectAsStateWithLifecycle()
    val interrupted by app.interrupted.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    val showRir by vm.showRir.collectAsStateWithLifecycle()
    val planData by planVm.data.collectAsStateWithLifecycle()
    val activities by planVm.activities.collectAsStateWithLifecycle()
    val routine = routines.firstOrNull { it.owner == id }?.routine
    val paused = log.spans.any { it.workoutId == id && it.endMs == null && it.entryId == null }
    val catalogue = remember(d.exercises) { vm.catalogue(d) }
    val lang = catalogueLanguage()
    val loc = locale()
    val entries = workout.effectiveEntries()
    val byId = entries.associateBy { it.entry.id }
    var now by remember { mutableLongStateOf(vm.now()) }
    LaunchedEffect(Unit) { while (true) { now = vm.now(); delay(1_000) } }

    // Keep edited rows when a card is folded. Only confirmed sets enter the workout.
    val inputs = remember(id) { mutableStateMapOf<DraftKey, SetInput>() }
    var openIds by rememberSaveable(id) { mutableStateOf<List<String>?>(null) }
    val open = openIds ?: initiallyOpen(entries)
    var picking by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf<String?>(null) }
    var noting by rememberSaveable { mutableStateOf<String?>(null) }
    var options by rememberSaveable { mutableStateOf(false) }
    var quickSets by rememberSaveable(id) { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pair<EffectiveEntry, EffectiveSet>?>(null) }
    var ending by remember { mutableStateOf(false) }
    // The bottom shortcut is for the last folded card. Each open card has its own persistent undo.
    var lastConfirmed by rememberSaveable(id) { mutableStateOf<String?>(null) }

    val template = workout.templateId?.let { t -> d.templates.firstOrNull { it.id == t } }
    // A workout started from a planned session prefills from the target pinned at its start (spec 3.4).
    val planTarget = planData?.link(KIND_STRENGTH, id)?.target
    val source = routine?.asTemplate() ?: template ?: remember(planTarget) { planTarget?.session?.toTemplate("plan", 0) }
    val prescriptions = remember(workout.entries, source) { workout.prescriptions(source?.items.orEmpty().map { it.exerciseRef }) }
    val comparisons = remember(d) { entries.associate { it.entry.id to it.comparison(d.workouts, workout) } }

    var candidate by remember(id) { mutableStateOf<WeightCandidate?>(null) }
    var record by remember(id) { mutableStateOf<RecordNotice?>(null) }
    LaunchedEffect(candidate) {
        val saved = candidate ?: return@LaunchedEffect
        val improved = withContext(Dispatchers.Default) {
            val history = saved.history.filter { it.id == id || it.startUtcMs < workout.startUtcMs }
            liveRecord(setsOf(saved.exercise.ref, history), id, saved.values, saved.flags)
        }
        candidate = null
        if (improved != null) record = RecordNotice(saved.id, saved.exercise, improved)
    }
    var savedMark by remember(id) { mutableStateOf<SavedMark?>(null) }
    val receipts = remember(id) { mutableStateMapOf<String, SetReceipt>() }
    for (saved in receipts.values.toList()) {
        val logged = byId[saved.entryId]?.sets?.any { it.set.id == saved.id } == true
        key(saved.id) {
            LaunchedEffect(logged) {
                if (logged) {
                    delay(650)
                    receipts.remove(saved.entryId)
                }
            }
        }
    }

    // An imported plan is trained as written; own templates keep suggesting what was done the last time.
    val coached = routine?.prefill == Prefill.PLAN
    fun target(entry: EffectiveEntry): TemplateItem? = prescriptions[entry.entry.id]?.let { source?.items?.getOrNull(it) }
        ?.takeIf { it.exerciseRef == entry.exerciseRef && (!coached || entry.entry.fromTemplate) }

    fun suggestedDraft(entry: EffectiveEntry, exercise: Exercise): SetDraft {
        val n = entry.sets.count { it.counts }
        val last = comparisons[entry.entry.id]
        return SetDraft.of(
            exercise.suggestedValues(last, target(entry), entry.sets, coached), loc, flags = last.suggestedFlags(n), exercise = exercise,
        )
    }

    fun setInput(key: DraftKey, input: SetInput) {
        if (input.rows.isEmpty()) inputs.remove(key) else inputs[key] = input
    }

    fun confirm(entry: EffectiveEntry, exercise: Exercise, draft: SetDraft, buttonTop: Float?, center: Offset?) {
        val values = draft.values()
        val number = entry.sets.count { it.counts } + 1
        vm.confirm(id, entry.entry.id, values, if (showRir) draft.rirValue() else null, draft.flags, addedLater = false) { set ->
            lastConfirmed = set
            receipts[entry.entry.id] = SetReceipt(set, entry.entry.id, number, buttonTop)
            if (center != null) savedMark = SavedMark(set, number, center)
            if (loadUnit(exercise.profile) == "kg" && values.loadMilli != null) {
                candidate = WeightCandidate(set, exercise, values, draft.flags, d.workouts)
            }
            inputs[entry.draftKey]?.let { setInput(entry.draftKey, it.remove(0)) }
        }
    }

    fun withdraw(entry: EffectiveEntry, set: EffectiveSet, returnToInput: Boolean) {
        vm.withdraw(id, set.set.id)
        // Only quick undo puts the values back into the input. Deleting an earlier set preserves the next draft.
        if (returnToInput) {
            val restored = SetDraft.of(set.values, loc, set.rir, set.flags, catalogue[entry.exerciseRef])
            val key = entry.draftKey
            setInput(key, (inputs[key] ?: SetInput()).undo(set.set.id, restored))
        }
        if (candidate?.id == set.set.id) candidate = null
        if (record?.id == set.set.id) record = null
        if (savedMark?.id == set.set.id) savedMark = null
        if (receipts[entry.entry.id]?.id == set.set.id) receipts.remove(entry.entry.id)
        if (lastConfirmed == set.set.id) lastConfirmed = null
    }

    val list = rememberLazyListState()
    val position = remember(id) { SetButtonPosition(list) }
    val extraBottom = with(LocalDensity.current) { position.extraBottomPx.toDp() }
    val movements = activities?.firstOrNull { it.workout?.id == id }?.movements.orEmpty()
    val running = capture.part?.takeIf { it.workoutId == id && !it.pulseOnly }
    val moves = movements.map { it.toMove() } +
        listOfNotNull(running?.takeIf { r -> movements.none { it.id == r.sessionId } }?.let { Move(it.sessionId, capture.startUtcMs, it.step) })
    val rows = trainingRows(workout.entries, moves, routine?.exercises.orEmpty(), prescriptions, log.orders[id].orEmpty())
    val cards = trainingCards(list, id, rows, unified)
    val start = rememberMovementStart(app, navigator)

    WorkoutFrame(record, onDismiss = { record = null }, saved = savedMark, onSavedShown = { savedMark = null }) {
        LazyColumn(
            Modifier.weight(1f), state = list, contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 16.dp + extraBottom),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Format.duration((now - workout.startUtcMs).coerceAtLeast(0)), style = MaterialTheme.typography.headlineSmall.tabular())
                        (routine?.name ?: template?.name ?: planTarget?.session?.title)?.let { Muted(it) }
                    }
                    IconButton(onClick = { options = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.ux_other_options)) }
                }
            }
            if (paused) item(key = "paused") {
                SectionCard(stringResource(R.string.live_paused)) {
                    BigButton(stringResource(R.string.unified_resume), onClick = { unified.resume(id) })
                }
            }
            if (rows.isEmpty()) item(key = "empty") { Muted(stringResource(R.string.training_empty)) }
            items(cards, key = { it.row.key }) { card ->
                when (val row = card.row) {
                    is TrainingRow.Moved -> {
                        val done = movements.firstOrNull { it.id == row.session }
                        val broken = interrupted.firstOrNull { it.id == row.session }
                        if (broken != null) InterruptedCard(
                            broken, app, navigator, canContinue = capture.sessionId == null && morning.measurementId == null,
                            note = stringResource(R.string.interrupted_untimed),
                        )
                        else if (done != null) DoneMovement(done, card) { navigator.push(Route.Detail(done.id)) }
                        else RunningMovement(
                            card, movementTitle(movementKey(capture.sport, running?.rowing == true, capture.activity?.ref)),
                            Format.duration(capture.activeMs(now)), onOpen = { navigator.push(Route.Live) },
                        ) { unified.stop(id, finish = false) {} }
                    }
                    is TrainingRow.Planned -> routine?.exercises?.getOrNull(row.step)?.let { step ->
                        PlannedMovement(
                            card, step, enabled = !paused && running == null && !start.starting,
                            onOpen = { navigator.push(Route.GuidedMovement(id, row.step)) },
                        ) { start.start(step.request(id, row.step)) }
                    }
                    is TrainingRow.Sets -> {
                        val entry = byId[row.entry] ?: return@items
                        val exercise = catalogue[entry.exerciseRef]
                        if (exercise == null) {
                            SectionCard(entry.exerciseRef) {
                                Muted(stringResource(R.string.strength_unknown_exercise))
                                if (entry.sets.isEmpty()) TextButton(onClick = { vm.removeEmptyEntry(row.entry) }) { Text(stringResource(R.string.action_remove)) }
                            }
                            return@items
                        }
                        val inputKey = entry.draftKey
                        val input = inputs[inputKey] ?: SetInput()
                        val draft = input.rows.firstOrNull()?.draft ?: suggestedDraft(entry, exercise)
                        val counted = entry.sets.count { it.counts }
                        val previous = remember(d.workouts, entry.exerciseRef) { latestPerformed(entry.exerciseRef, d.workouts, workout) }
                        val name = exercise.name(lang)
                        val storedIndex = workout.entries.indexOfFirst { it.id == row.entry }
                        val group = entry.entry.supersetGroup
                        val linked = group != null && storedIndex > 0 && workout.entries[storedIndex - 1].supersetGroup == group
                        ExerciseCard(
                            entry, exercise, name, target(entry)?.takeIf { entry.entry.fromTemplate }, plan = coached || (routine == null && template == null),
                            comparisons[row.entry], draft, showRir,
                            open = row.entry in open, quickSets = quickSets, input = input, onInput = { setInput(inputKey, it) },
                            rest = entry.restMs(now), receipt = receipts[row.entry], position = position,
                            card = card,
                            actions = CardActions(
                                toggle = { openIds = if (row.entry in open) open - row.entry else open + row.entry },
                                confirm = { top, center ->
                                    if (entry.upToDate(input, inputs[inputKey] ?: SetInput(), receipts[row.entry]?.id)) confirm(entry, exercise, draft, top, center)
                                },
                                draft = { setInput(inputKey, input.edit(0, it)) },
                                undo = { withdraw(entry, it, true) }, edit = { editing = entry to it },
                                restore = { set ->
                                    vm.restore(id, set.set.id)
                                    setInput(inputKey, input.restore(set.set.id))
                                },
                                note = { noting = row.entry }, history = { navigator.push(Route.ExerciseDetail(entry.exerciseRef)) },
                                change = { changing = row.entry },
                                remove = if (entry.sets.isEmpty()) ({ vm.removeEmptyEntry(row.entry) }) else null,
                                copy = previous?.takeIf { it.sets.size > counted }?.let { p ->
                                    {
                                        setInput(inputKey, SetInput(p.sets.drop(counted).map {
                                            PendingSet(SetDraft.of(it.values, loc, flags = it.flags.copy(failure = false), exercise = exercise), copied = true)
                                        }))
                                        if (row.entry !in open) openIds = open + row.entry
                                    }
                                },
                                superset = when {
                                    storedIndex > 0 -> (if (linked) R.string.strength_superset_unlink else R.string.strength_superset_link) to
                                        { vm.setSuperset(workout, storedIndex, !linked) }
                                    group != null -> R.string.strength_superset_unlink to { vm.setSuperset(workout, storedIndex, false) }
                                    else -> null
                                },
                                up = card.up, down = card.down,
                            ),
                        )
                    }
                }
            }
            item(key = "add") {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (entries.size > 1 && open.any { it in byId }) OutlinedButton(
                        onClick = { openIds = emptyList() }, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    ) { Text(stringResource(R.string.training_fold_all)) }
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.training_add))
                    }
                }
            }
            item(key = "finish") {
                OutlinedButton(
                    onClick = {
                        ending = true
                        unified.stop(id, finish = true) { navigator.summary(id) }.invokeOnCompletion { ending = false }
                    },
                    enabled = !ending, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.unified_training_stop)) }
            }
        }
        // The undo of a folded card. An open card offers it next to its sets.
        val undoable = lastConfirmed?.let { id ->
            entries.firstNotNullOfOrNull { entry -> entry.lastLiveSet?.takeIf { it.set.id == id }?.let { entry to it } }
        }
        if (undoable != null && undoable.first.entry.id !in open) {
            val (entry, set) = undoable
            val exercise = catalogue[entry.exerciseRef]
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "✓ " + (exercise?.name(lang) ?: entry.exerciseRef) + (exercise?.let { " · " + setText(set.values, it.profile) } ?: ""),
                        Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { withdraw(entry, set, true) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.strength_undo)) }
                }
            }
        }
    }

    if (picking) ExercisePicker(
        catalogue, onDismiss = { picking = false },
        onPick = {
            picking = false
            vm.addExercise(id, it.ref) { added -> openIds = open + added }
        },
        onCreate = { vm.saveExercise(it) }, createdUtcMs = vm::createdNow,
        recent = remember(activities) { recentExercises(activities.orEmpty()) },
        onMove = if (running != null || paused) null else ({ picking = false; navigator.push(Route.Movement(it)) }),
    )
    changing?.let { entryId ->
        val entry = byId[entryId]
        ExercisePicker(
            catalogue, onDismiss = { changing = null },
            onPick = { changing = null; if (entry != null && it.ref != entry.exerciseRef) vm.changeExercise(id, entryId, it.ref) },
            onCreate = { vm.saveExercise(it) }, createdUtcMs = vm::createdNow,
            profile = entry?.exchangeProfile(catalogue), accept = { entry?.canBecome(it, catalogue) ?: true },
        )
    }
    noting?.let { entryId ->
        val entry = byId[entryId]
        AlertDialog(
            onDismissRequest = { noting = null },
            title = { Text(entry?.let { catalogue[it.exerciseRef]?.name(lang) }.orEmpty()) },
            text = { NoteField(entry?.entry?.note.orEmpty(), stringResource(R.string.strength_exercise_note)) { vm.setEntryNote(entryId, it) } },
            confirmButton = { TextButton(onClick = { noting = null }) { Text(stringResource(R.string.ux_done)) } },
        )
    }
    editing?.let { (entry, set) ->
        catalogue[entry.exerciseRef]?.let { exercise ->
            EditSetDialog(
                stringResource(R.string.strength_edit_set, entry.visibleNumber(set)), SetDraft.of(set.values, loc, set.rir, set.flags, exercise), exercise, showRir,
                onDismiss = { editing = null },
                onDelete = { withdraw(entry, set, false); editing = null },
                onSave = { draft ->
                    vm.correct(id, set, draft.values(), if (showRir) draft.rirValue() else set.rir, draft.flags)
                    editing = null
                },
            )
        }
    }
    if (options) TrainingOptions(
        workout, catalogue, paused, running != null, vm, unified, planVm, navigator,
        quickSets = quickSets, onQuickSets = { quickSets = it }, onDismiss = { options = false },
    )
}

/** The recording a routine step asks for. */
private fun RoutineExercise.request(owner: String, step: Int) = StartRequest(
    movementSport(requireNotNull(sport)), outdoor, program?.let { IntervalProgram.decode(it) },
    unified = true, workoutId = owner, pulse = pulse, role = role, rowing = sport == ROWING, step = step,
    activity = ownActivity(requireNotNull(sport)),
)

@Composable
private fun DoneMovement(movement: Activity, card: TrainingCard, onOpen: () -> Unit) = MovementCard(
    card, movementTitle(requireNotNull(movement.movement)),
    if (movement.finished) movementText(movement) else stringResource(R.string.state_interrupted), onOpen,
) {
    if (movement.finished) {
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.training_done), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun RunningMovement(card: TrainingCard, name: String, time: String, onOpen: () -> Unit, onStop: () -> Unit) = MovementCard(card, name, time, onOpen) {
    Button(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_stop)) }
}

@Composable
private fun PlannedMovement(card: TrainingCard, step: RoutineExercise, enabled: Boolean, onOpen: () -> Unit, onStart: () -> Unit) {
    val program = remember(step.program) { step.program?.let { text -> runCatching { IntervalProgram.decode(text) }.getOrNull() } }
    val place = if (step.sport == ROWING) null else stringResource(if (step.outdoor) R.string.movement_outdoor else R.string.movement_indoor)
    MovementCard(
        card, movementTitle(requireNotNull(step.sport)),
        listOfNotNull(place, program?.let { malteish.athlete.ui.programExtent(it) }, step.note).joinToString(" · "), if (enabled) onOpen else null,
    ) { Button(onClick = onStart, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ux_attempt_start)) } }
}

@Composable
internal fun MovementCard(
    card: TrainingCard, name: String, summary: String, onOpen: (() -> Unit)?, action: @Composable () -> Unit,
) = SectionCard(null, card.modifier, inset = 0.dp) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        card.Handle(name)
        Row(
            Modifier.weight(1f).then(if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpen))
                .heightIn(min = 64.dp).padding(top = 8.dp, bottom = 8.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodyMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            action()
        }
    }
}

@Composable
private fun ExerciseCard(
    entry: EffectiveEntry, exercise: Exercise, name: String, target: TemplateItem?, plan: Boolean,
    last: LastTime?, draft: SetDraft, showRir: Boolean, open: Boolean, quickSets: Boolean,
    input: SetInput, onInput: (SetInput) -> Unit, rest: Long?,
    receipt: SetReceipt?, position: SetButtonPosition, card: TrainingCard, actions: CardActions,
) {
    val colors = MaterialTheme.colorScheme
    val number = entry.sets.count { it.counts } + 1
    val valid = draft.valid(exercise.profile)
    val logged = entry.foldedReceipt(quickSets)
    val next = listOfNotNull(
        stringResource(R.string.strength_next_set, number),
        setText(draft.values(), exercise.profile).takeIf { valid && it.isNotEmpty() },
        *setKinds(draft.flags).filter { it.second }.map { stringResource(it.first) }.toTypedArray(),
    ).joinToString(" · ")
    SectionCard(null, card.modifier, inset = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            card.Handle(name)
            val state = stringResource(if (open) R.string.ux_expanded else R.string.ux_collapsed)
            Column(
                Modifier.weight(1f).clickable(
                    role = Role.Button, onClickLabel = stringResource(if (open) R.string.ux_collapse else R.string.ux_expand), onClick = actions.toggle,
                ).semantics { stateDescription = state }.heightIn(min = 64.dp).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (target != null) Text(
                    stringResource(if (plan) R.string.target_plan else R.string.target_template, targetText(target, exercise)),
                    style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.primary,
                )
                if (!open) {
                    val summary = if (logged == null) next else stringResource(
                        R.string.training_logged_set, number - 1, setText(logged.values, exercise.profile),
                    )
                    Text(summary, style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.onSurfaceVariant)
                }
                entry.entry.supersetGroup?.let { Text(stringResource(R.string.strength_superset_label, it), style = MaterialTheme.typography.labelMedium) }
            }
            if (open) {
                CardMenu(name, draft, last, actions)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.padding(end = 8.dp).size(20.dp).rotate(-90f), tint = colors.onSurfaceVariant)
            } else if (logged != null) {
                IconButton(onClick = actions.toggle, modifier = Modifier.size(56.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_check), stringResource(R.string.ux_expand) + ", " + name,
                        Modifier.size(20.dp), tint = colors.primary,
                    )
                }
            } else {
                val label = if (valid) stringResource(R.string.ux_next_set, number) + ", " + name + ", " + setText(draft.values(), exercise.profile)
                else stringResource(R.string.ux_expand) + ", " + name
                var center by remember { mutableStateOf<Offset?>(null) }
                FilledIconButton(
                    // Missing or invalid values open the card instead of storing something unintended.
                    onClick = { if (valid) actions.confirm(null, center) else actions.toggle() },
                    modifier = Modifier.size(56.dp).onGloballyPositioned { center = it.centerInRoot() }.semantics { contentDescription = label },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (valid) colors.primary else colors.surfaceContainerHighest,
                        contentColor = if (valid) colors.onPrimary else colors.onSurfaceVariant,
                    ),
                ) { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(28.dp)) }
            }
        }
        if (open) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            target?.note?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.target_note, it), style = MaterialTheme.typography.bodyMedium) }
            if (last != null && last.sets.isNotEmpty()) {
                Muted(dayLabel(last.localDate) + ": " + setsText(last.sets.map { it.values }, exercise.profile))
            }
            last?.note?.let { Muted(stringResource(R.string.strength_last_note, it)) }
            entry.entry.note?.let { Muted(stringResource(R.string.strength_note_line, it)) }
            LoggedSets(entry, exercise, actions)
            if (input.showList) PendingSets(input, number - 1, exercise, showRir, onInput) {
                InlineSetButton(number, receipt, valid, position, onConfirm = actions.confirm)
            } else Column(Modifier.then(rememberKeepAboveKeyboard()).focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val kinds = setKinds(draft.flags).filter { it.second }.map { stringResource(it.first) }
                if (kinds.isNotEmpty()) Text(kinds.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = colors.tertiary)
                SetFields(draft, exercise, showRir, kind = false, onChange = actions.draft)
                InlineSetButton(number, receipt, valid, position, onConfirm = actions.confirm)
            }
            val undoable = entry.lastLiveSet
            if (rest != null) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.training_rest, Format.duration(rest)), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.tabular(), color = colors.onSurfaceVariant,
                )
                if (undoable != null) TextButton(onClick = { actions.undo(undoable) }) { Text(stringResource(R.string.strength_undo)) }
            }
            RemovedSets(entry, exercise, actions.restore)
        }
    }
}

@Composable
internal fun DragHandle(name: String, handle: Modifier, up: (() -> Unit)?, down: (() -> Unit)?) {
    val label = stringResource(R.string.training_move, name)
    val upLabel = stringResource(R.string.strength_move_up)
    val downLabel = stringResource(R.string.training_move_down)
    Box(
        handle.size(width = 48.dp, height = 64.dp).semantics {
            contentDescription = label
            customActions = listOfNotNull(
                up?.let { CustomAccessibilityAction(upLabel) { it(); true } }, down?.let { CustomAccessibilityAction(downLabel) { it(); true } },
            )
        },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_drag), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun CardMenu(name: String, draft: SetDraft, last: LastTime?, actions: CardActions) {
    var expanded by remember { mutableStateOf(false) }
    @Composable fun entry(label: String, checked: Boolean = false, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(label) }, onClick = { expanded = false; onClick() },
        trailingIcon = if (checked) ({ Icon(painterResource(R.drawable.ic_check), stringResource(R.string.training_selected)) }) else null,
    )
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.training_exercise_options, name))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for ((label, on, flags) in setKinds(draft.flags)) entry(stringResource(label), on) { actions.draft(draft.copy(flags = flags)) }
            HorizontalDivider()
            entry(stringResource(R.string.strength_exercise_note), onClick = actions.note)
            entry(stringResource(R.string.strength_history_short), onClick = actions.history)
            actions.copy?.let { entry(stringResource(R.string.training_copy_sets), onClick = it) }
            actions.up?.let { entry(stringResource(R.string.strength_move_up), onClick = it) }
            actions.down?.let { entry(stringResource(R.string.training_move_down), onClick = it) }
            actions.superset?.let { (label, act) -> entry(stringResource(label), onClick = act) }
            entry(stringResource(R.string.strength_change_exercise), onClick = actions.change)
            actions.remove?.let { entry(stringResource(R.string.action_remove), onClick = it) }
        }
    }
}

/** Counted sets in order. A tap opens the correction for that exact set, even if several values are identical. */
@Composable
private fun LoggedSets(entry: EffectiveEntry, exercise: Exercise, actions: CardActions) {
    val colors = MaterialTheme.colorScheme
    val counted = entry.sets.filter { it.counts }
    if (counted.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        counted.forEachIndexed { index, set ->
            val edit = stringResource(R.string.strength_edit_set, index + 1)
            Box(
                Modifier.clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHigh)
                    .clickable(role = Role.Button, onClickLabel = edit) { actions.edit(set) }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                val kinds = setKinds(set.flags).filter { it.second }.map { stringResource(it.first) }
                Text(
                    (listOf(setText(set.values, exercise.profile)) + kinds).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                )
            }
        }
    }
}

/** Everything that concerns the whole training and is not needed between two sets. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrainingOptions(
    workout: Workout, catalogue: Catalogue, paused: Boolean, moving: Boolean, vm: StrengthViewModel, unified: UnifiedViewModel,
    planVm: PlanViewModel, navigator: Navigator, quickSets: Boolean, onQuickSets: (Boolean) -> Unit, onDismiss: () -> Unit,
) {
    val log by unified.log.collectAsStateWithLifecycle()
    val live by unified.live.collectAsStateWithLifecycle()
    val choice by unified.strengthPulse.collectAsStateWithLifecycle()
    var askDelete by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { onDismiss(); if (paused) unified.resume(workout.id) else unified.pause(workout.id) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(if (paused) R.string.unified_resume else R.string.unified_pause)) }
            if (!paused && !moving) {
                val open = log.spans.filter { it.workoutId == workout.id && it.endMs == null }
                val enabled = wantsStrengthPulse(workout.id, open, choice)
                ToggleRow(stringResource(R.string.training_pulse), enabled) { unified.setStrengthPulse(workout.id, it) }
                if (enabled) live.startError?.let { Muted(it) }
            }
            ToggleRow(stringResource(R.string.training_quick_sets), quickSets, onQuickSets)
            NoteField(workout.note.orEmpty(), stringResource(R.string.strength_workout_note)) { vm.setWorkoutNote(workout.id, it) }
            BodyWeightField(workout) { vm.setBodyWeight(workout.id, it) }
            TrainingAssignment(workout, planVm, navigator)
            val history = StrengthCorrections(workout.corrections).history
            if (history.isNotEmpty()) {
                val zone = runCatching { ZoneId.of(workout.timeZone) }.getOrDefault(ZoneId.systemDefault())
                CorrectionHistory(history, workout, catalogue, catalogueLanguage(), zone) { vm.revoke(it) }
            }
            // The recording in progress belongs to the training, so it has to end first.
            if (live.part?.workoutId != workout.id) TextButton(onClick = { askDelete = true }) {
                Text(stringResource(R.string.strength_delete_workout), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (askDelete) DeleteTrainingDialog(workout.id, log.parts.any { it.workoutId == workout.id }, planVm, { askDelete = false }) {
        vm.delete(workout.id) { navigator.back() }
    }
}

@Composable
internal fun DeleteTrainingDialog(id: String, recordings: Boolean, planVm: PlanViewModel, onDismiss: () -> Unit, onDelete: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.strength_delete_title)) },
    text = { Text(if (recordings) stringResource(R.string.unified_delete) else stringResource(R.string.strength_delete_text, malteish.athlete.ui.plan.deletedAssignmentText(KIND_STRENGTH, id, planVm))) },
    confirmButton = { TextButton(onClick = { onDismiss(); onDelete() }) { Text(stringResource(R.string.action_delete_confirm)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
)
