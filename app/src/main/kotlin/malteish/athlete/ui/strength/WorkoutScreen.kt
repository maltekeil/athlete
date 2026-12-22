package malteish.athlete.ui.strength

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import malteish.athlete.strength.beatsMaxWeight
import malteish.athlete.strength.liveEntries
import malteish.athlete.strength.restMs
import malteish.athlete.strength.loadUnit
import malteish.athlete.strength.setsOf
import malteish.athlete.R
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.toTemplate
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveEntry
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LastTime
import malteish.athlete.strength.StrengthCorrection
import malteish.athlete.strength.StrengthCorrections
import malteish.athlete.strength.StrengthField
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.comparison
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.strength.latestPerformed
import malteish.athlete.strength.asRoutine
import malteish.athlete.strength.asTemplate
import malteish.athlete.strength.parseMilli
import malteish.athlete.strength.prefill
import malteish.athlete.strength.rating
import malteish.athlete.strength.rpe
import malteish.athlete.strength.sinceLastSetMs
import malteish.athlete.strength.suggestedFlags
import malteish.athlete.training.SubjectiveLoads
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.MetricRow
import malteish.athlete.ui.Muted
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.RpeChooser
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.SectionHeading
import malteish.athlete.ui.Signal
import malteish.athlete.ui.SignalLabel
import malteish.athlete.ui.plan.PlanLinkCard
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.rememberKeepAboveKeyboard
import malteish.athlete.ui.tabular

/**
 * A strength workout focuses on the selected exercise, with last time's sets, a prefilled input and a one-tap
 * confirmation while active. The last set can be taken back and
 * every set can be corrected. After it is finished the same page corrects it and adds forgotten sets (spec 3.3).
 */
@Composable
fun WorkoutScreen(workoutId: String, vm: StrengthViewModel, navigator: Navigator, unified: UnifiedViewModel = viewModel()) {
    val log by unified.log.collectAsStateWithLifecycle()
    val routines by unified.routines.collectAsStateWithLifecycle()
    val capture by unified.live.collectAsStateWithLifecycle()
    val routine = routines.firstOrNull { it.owner == workoutId }?.routine
    val windows = log.spans.filter { it.workoutId == workoutId }
    val active = windows.filter { it.endMs == null }
    val activeIds = active.mapNotNull { it.entryId }
    val paused = active.any { it.entryId == null }
    val hasRecordings = log.parts.any { it.workoutId == workoutId }
    val data by vm.data.collectAsStateWithLifecycle()
    val showRir by vm.showRir.collectAsStateWithLifecycle()
    val d = data ?: run { Muted("…", Modifier.padding(16.dp)); return }
    val workout = d.workouts.firstOrNull { it.id == workoutId } ?: run { Muted(stringResource(R.string.strength_workout_gone), Modifier.padding(16.dp)); return }
    val catalogue = vm.catalogue(d)
    val lang = catalogueLanguage()
    val live = workout.state == WorkoutState.ACTIVE
    val entries = workout.effectiveEntries()
    var currentId by rememberSaveable(workoutId) { mutableStateOf<String?>(null) }
    var chooseExercise by rememberSaveable(workoutId) { mutableStateOf(false) }
    var parallelId by rememberSaveable(workoutId) { mutableStateOf<String?>(null) }
    var chooseParallel by rememberSaveable(workoutId) { mutableStateOf(false) }
    var addParallel by rememberSaveable(workoutId) { mutableStateOf(false) }
    val defaults = entries.zip(routine?.exercises.orEmpty().filter { it.exercise != null }).associate { it.first.entry.id to it.second.pulse }
    val visible = if (live) liveEntries(entries, currentId ?: activeIds.firstOrNull(), if (currentId == null) activeIds.getOrNull(1) else parallelId) else entries
    val current = visible.firstOrNull()
    val paired = live && visible.size == 2
    val zone = runCatching { ZoneId.of(workout.timeZone) }.getOrDefault(ZoneId.systemDefault())
    var now by remember { mutableLongStateOf(vm.now()) }
    if (live) LaunchedEffect(Unit) { while (true) { now = vm.now(); delay(1_000) } }

    val drafts = remember(workoutId) { mutableStateMapOf<String, SetDraft>() }
    // Keep edited rows across exercise switches. Only confirmed sets enter the workout.
    val copies = remember(workoutId) { mutableStateMapOf<Pair<String, String>, List<SetDraft>>() }
    var addingLater by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pair<EffectiveEntry, EffectiveSet>?>(null) }
    var askFinish by rememberSaveable { mutableStateOf(false) }
    var askDelete by rememberSaveable { mutableStateOf(false) }
    var askTemplate by rememberSaveable { mutableStateOf(false) }
    val template = workout.templateId?.let { id -> d.templates.firstOrNull { it.id == id } }
    // A workout started from a planned session prefills from the target pinned at its start (spec 3.4).
    val planVm: PlanViewModel = viewModel()
    val planData by planVm.data.collectAsStateWithLifecycle()
    val planTarget = planData?.link(KIND_STRENGTH, workout.id)?.target
    val activities by planVm.activities.collectAsStateWithLifecycle()
    val activity = activities?.firstOrNull { it.workout?.id == workoutId }
    val prefillTemplate = routine?.asTemplate() ?: template ?: remember(planTarget) { planTarget?.session?.toTemplate("plan", 0) }
    // The set that was confirmed last in this screen: it gets a prominent "take back" (spec 3.3).
    var lastConfirmed by rememberSaveable { mutableStateOf<String?>(null) }
    val loc = locale()

    var candidate by remember(workoutId) { mutableStateOf<WeightCandidate?>(null) }
    var record by remember(workoutId) { mutableStateOf<WeightCandidate?>(null) }
    LaunchedEffect(candidate, live) {
        val saved = candidate ?: return@LaunchedEffect
        if (!live) return@LaunchedEffect
        val improved = withContext(Dispatchers.Default) {
            beatsMaxWeight(setsOf(saved.exercise.ref, saved.history), saved.values, saved.flags)
        }
        candidate = null
        if (improved) record = saved.copy(history = emptyList())
    }
    val receipts = remember(workoutId) { mutableStateMapOf<String, SetReceipt>() }
    for (saved in receipts.values.toList()) {
        val logged = entries.any { it.entry.id == saved.entryId && it.sets.any { set -> set.set.id == saved.id } }
        androidx.compose.runtime.key(saved.id) {
            LaunchedEffect(logged) {
                if (logged) {
                    delay(650)
                    receipts.remove(saved.entryId)
                }
            }
        }
    }

    fun draftFor(entry: EffectiveEntry, last: LastTime?, index: Int): SetDraft {
        val n = entry.sets.count { it.counts }
        val templateItem = prefillTemplate?.items?.getOrNull(index)?.takeIf { it.exerciseRef == entry.entry.exerciseRef }
        return copies[entry.entry.id to entry.exerciseRef]?.getOrNull(n) ?: drafts[entry.entry.id] ?: SetDraft.of(
            prefill(n, last, templateItem, entry.sets), loc, flags = last.suggestedFlags(n),
        )
    }

    fun confirm(entry: EffectiveEntry, exercise: Exercise, draft: SetDraft) {
        val values = draft.values()
        val number = entry.sets.count { it.counts } + 1
        vm.confirm(workout.id, entry.entry.id, values, if (showRir) draft.rirValue() else null, draft.flags, addedLater = !live) { id ->
            lastConfirmed = id
            if (live) {
                receipts[entry.entry.id] = SetReceipt(id, entry.entry.id, number)
                if (loadUnit(exercise.profile) == "kg" && values.loadMilli != null) {
                    candidate = WeightCandidate(id, exercise, values, draft.flags, d.workouts)
                }
            }
            drafts.remove(entry.entry.id)
            if (!live && addingLater == entry.entry.id) addingLater = null
        }
    }

    val comparisons = remember(d, currentId, parallelId, activeIds, live) {
        if (live) visible.associate { it.entry.id to it.comparison(d.workouts, workout) } else emptyMap()
    }
    WorkoutFrame(if (live) record else null, onDismiss = { record = null }) {
        LazyColumn(
            Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (live) item {
                TrainingControls(unified, workout, catalogue, active, now, routine, log, navigator) { id -> currentId = id; parallelId = null }
            }
            if (activity != null && (!live || activity.movements.isNotEmpty())) item {
                TrainingSummary(activity, unified, log, catalogue, navigator, live)
            }
            item {
                if (live) {
                    if (entries.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                SectionHeading(stringResource(R.string.ux_exercise_position, entries.indexOfFirst { it.entry.id == current?.entry?.id } + 1, entries.size))
                                Text(
                                    routine?.name ?: template?.name ?: stringResource(R.string.unified_title),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (entries.size > 1) Box {
                                TextButton(onClick = { chooseExercise = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.unified_choose))
                                }
                                DropdownMenu(expanded = chooseExercise, onDismissRequest = { chooseExercise = false }) {
                                    entries.forEach { entry ->
                                        DropdownMenuItem(
                                            text = { Text(catalogue[entry.exerciseRef]?.name(lang) ?: entry.exerciseRef) },
                                            onClick = { currentId = entry.entry.id; parallelId = null; chooseExercise = false },
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        SignalLabel(Signal.READY, stringResource(R.string.unified_title), Format.dateTime(workout.startUtcMs, zone))
                    }
                    if (current != null && !paused) {
                        Box {
                            OutlinedButton(
                                onClick = { chooseParallel = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(if (paired) R.string.ux_manage_pair else R.string.ux_pair))
                            }
                            DropdownMenu(expanded = chooseParallel, onDismissRequest = { chooseParallel = false }) {
                                if (paired) DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ux_unpair)) },
                                    onClick = {
                                        currentId = current.entry.id
                                        parallelId = null
                                        chooseParallel = false
                                        unified.select(workoutId, listOf(current.entry.id), defaults)
                                    },
                                )
                                entries.forEachIndexed { index, other ->
                                    if (other != current && other.entry.id != parallelId) DropdownMenuItem(
                                        text = { Text("${index + 1}. " + (catalogue[other.exerciseRef]?.name(lang) ?: other.exerciseRef)) },
                                        onClick = {
                                            currentId = current.entry.id
                                            parallelId = other.entry.id
                                            unified.select(workoutId, listOf(current.entry.id, other.entry.id), defaults)
                                            chooseParallel = false
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.strength_add_exercise)) },
                                    onClick = { chooseParallel = false; addParallel = true; picking = true },
                                )
                            }
                        }
                    }
                    val rest = if (paired) null else sinceLastSetMs(workout, now)
                    if (rest != null) SectionCard(stringResource(R.string.ux_set_pause)) {
                        Text(Format.duration(rest), style = MaterialTheme.typography.headlineMedium.tabular())
                    }
                } else {
                    SignalLabel(
                        Signal.READY, stringResource(R.string.unified_summary), Format.dateTime(workout.startUtcMs, zone),
                        prominent = true,
                    )
                    if (workout.manual) Muted(stringResource(R.string.strength_manual_workout))
                    workout.endUtcMs?.let { MetricRow(stringResource(R.string.strength_duration), Format.duration(it - workout.startUtcMs)) }
                }
            }
            items(visible, key = { it.entry.id }) { e ->
                val index = entries.indexOf(e)
                val exercise = catalogue[e.exerciseRef]
                if (exercise == null) {
                    SectionCard(e.exerciseRef) { Muted(stringResource(R.string.strength_unknown_exercise)) }
                    return@items
                }
                val last = if (live) comparisons[e.entry.id] else remember(d, e.entry.id) { e.comparison(d.workouts, workout) }
                val counted = e.sets.filter { it.counts }
                val copyKey = e.entry.id to e.exerciseRef
                val source = remember(d.workouts, e.exerciseRef, live) {
                    if (live) latestPerformed(e.exerciseRef, d.workouts, workout) else null
                }
                val rows = copies[copyKey].orEmpty()
                val pending = rows.drop(counted.size)
                val draft = draftFor(e, last, index)
                val inputOpen = live || addingLater == e.entry.id
                if (live && !paused) ExerciseTimeControls(unified, workoutId, e.entry.id, active, defaults)
                EntryCard(
                    index = index,
                    workout = workout,
                    entry = e,
                    exercise = exercise,
                    last = last,
                    showRir = showRir,
                    draft = draft,
                    source = source,
                    pending = pending,
                    onCopy = {
                        if (source != null) {
                            copies[copyKey] = source.sets.map { set ->
                                SetDraft.of(set.values, loc, flags = set.flags.copy(failure = false))
                            }
                        }
                    },
                    onChangeCopies = { updated ->
                        if (updated.isEmpty()) copies.remove(copyKey)
                        else copies[copyKey] = rows.take(counted.size) + updated
                    },
                    inputOpen = inputOpen,
                    lastConfirmed = lastConfirmed,
                    onDraft = { drafts[e.entry.id] = it },
                    onConfirm = { confirm(e, exercise, draft) },
                    onUndo = { s ->
                        vm.withdraw(workout.id, s.set.id)
                        // The values go back into the input row, so nothing typed is lost.
                        val restored = SetDraft.of(s.values, loc, s.rir, s.flags)
                        if (counted.size in 1..rows.size) {
                            copies[copyKey] = rows.toMutableList().apply { set(counted.lastIndex, restored) }
                        } else drafts[e.entry.id] = restored
                        if (candidate?.id == s.set.id) candidate = null
                        if (record?.id == s.set.id) record = null
                        receipts.remove(e.entry.id)
                        lastConfirmed = null
                    },
                    onRestore = { s -> vm.restore(workout.id, s.set.id) },
                    onEdit = { s -> editing = e to s },
                    onOpenExercise = { navigator.push(Route.ExerciseDetail(e.exerciseRef)) },
                    onSuperset = { linked -> vm.setSuperset(workout, index, linked) },
                    onChange = { changing = e.entry.id },
                    onRemove = if (windows.none { it.entryId == e.entry.id } && routine == null) ({ vm.removeEmptyEntry(e.entry.id) }) else null,
                    onAddLater = { addingLater = e.entry.id },
                    onNote = { vm.setEntryNote(e.entry.id, it) },
                )
            }
            if (!paused) item {
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.strength_add_exercise))
                }
            }
            item {
                Disclosure(stringResource(R.string.strength_workout_notes), summary = workout.note?.takeIf { it.isNotBlank() }, icon = R.drawable.ic_note) {
                    NoteField(workout.note.orEmpty(), stringResource(R.string.strength_workout_note)) { vm.setWorkoutNote(workout.id, it) }
                    BodyWeightField(workout) { vm.setBodyWeight(workout.id, it) }
                }
            }
            if (!live && activity != null && (hasRecordings || routine != null)) item {
                OutlinedButton(onClick = {
                    unified.start(activity.asRoutine(routine?.name ?: workout.localDate, log)) { navigator.push(Route.Workout(it)) }
                }) { Text(stringResource(R.string.unified_repeat)) }
            }
            if (!live) item { RatingCard(workout, activity?.loadDurationMs, zone, loc) { vm.setRating(workout.id, it) } }
            item {
                Disclosure(stringResource(R.string.ux_other_options), icon = R.drawable.ic_sliders) {
                    if (live) {
                        MetricRow(stringResource(R.string.strength_elapsed), Format.duration(now - workout.startUtcMs))
                        MetricRow(
                            stringResource(R.string.strength_since_last_set),
                            sinceLastSetMs(workout, now)?.let { Format.duration(it) } ?: "–",
                            explanation = stringResource(R.string.strength_since_last_set_info),
                        )
                    } else {
                        OutlinedButton(onClick = { askTemplate = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.strength_save_as_template)) }
                    }
                    if (!hasRecordings) runCatching { java.time.LocalDate.parse(workout.localDate) }.getOrNull()?.let { date ->
                        PlanLinkCard(workout.id, KIND_STRENGTH, date, planVm, navigator)
                    }
                    if (capture.part?.workoutId != workoutId) TextButton(onClick = { askDelete = true }) { Text(stringResource(R.string.strength_delete_workout), color = MaterialTheme.colorScheme.error) }
                }
            }
            val layer = StrengthCorrections(workout.corrections)
            if (layer.history.isNotEmpty()) {
                item { CorrectionHistory(layer.history, workout, catalogue, lang, zone) { vm.revoke(it) } }
            }
            if (live) item {
                OutlinedButton(onClick = { askFinish = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                    Text(stringResource(R.string.unified_training_stop))
                }
            }
        }
        if (live) visible.forEach { entry ->
            val id = entry.entry.id
            val exercise = catalogue[entry.exerciseRef] ?: return@forEach
            val index = entries.indexOf(entry)
            val draft = draftFor(entry, comparisons[id], index)
            val count = entry.sets.count { it.counts }
            androidx.compose.runtime.key(id, entry.exerciseRef) {
                if (paired) {
                    ParallelSetBar(
                        title = "${index + 1}. " + exercise.name(lang),
                        exercise = exercise, draft = draft, showRir = showRir,
                        rest = entry.restMs(now)?.let { Format.duration(it) },
                        number = count + 1, confirmed = receipts[id]?.number,
                        onEdit = { updated ->
                            val key = id to entry.exerciseRef
                            val rows = copies[key]
                            if (rows != null && count < rows.size) {
                                copies[key] = rows.toMutableList().apply { set(count, updated) }
                            } else drafts[id] = updated
                        },
                        onConfirm = { confirm(entry, exercise, draft) },
                    )
                } else {
                    ConfirmSetBar(
                        number = count + 1, confirmed = receipts[id]?.number,
                        enabled = draft.valid(exercise.profile),
                        onConfirm = { confirm(entry, exercise, draft) },
                    )
                }
            }
        }
        if (!live) Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                BigButton(stringResource(R.string.ux_done), onClick = { navigator.back() })
            }
        }
    }

    if (picking) {
        ExercisePicker(
            catalogue, onDismiss = { picking = false; addParallel = false },
            onPick = {
                val partner = current?.entry?.id?.takeIf { addParallel }
                picking = false
                addParallel = false
                vm.addExercise(workout.id, it.ref) { id ->
                    currentId = partner ?: id
                    parallelId = if (partner == null) null else id
                    if (live) unified.select(workoutId, listOfNotNull(partner, id), defaults)
                }
            },
            onCreate = { vm.saveExercise(it) }, createdUtcMs = vm::createdNow,
        )
    }
    changing?.let { entryId ->
        val e = entries.firstOrNull { it.entry.id == entryId }
        val profile = e?.let { catalogue[it.exerciseRef]?.profile }
        ExercisePicker(
            catalogue, onDismiss = { changing = null },
            onPick = { changing = null; if (e != null && it.ref != e.exerciseRef) vm.changeExercise(workout.id, entryId, it.ref) },
            onCreate = { vm.saveExercise(it) }, createdUtcMs = vm::createdNow, profile = profile,
        )
    }
    editing?.let { (e, s) ->
        val exercise = catalogue[e.exerciseRef]
        if (exercise != null) {
            EditSetDialog(
                stringResource(R.string.strength_edit_set, s.position + 1), SetDraft.of(s.values, loc, s.rir, s.flags), exercise, showRir,
                onDismiss = { editing = null },
                onSave = { draft ->
                    vm.correct(workout.id, s, draft.values(), if (showRir) draft.rirValue() else s.rir, draft.flags)
                    editing = null
                },
            )
        }
    }
    if (askFinish) {
        AlertDialog(
            onDismissRequest = { askFinish = false },
            title = { Text(stringResource(R.string.unified_training_stop)) },
            text = { Text(stringResource(R.string.unified_stop_text)) },
            confirmButton = { TextButton(onClick = { askFinish = false; unified.stop(workoutId, true) {} }) { Text(stringResource(R.string.unified_training_stop)) } },
            dismissButton = { TextButton(onClick = { askFinish = false }) { Text(stringResource(R.string.strength_keep_training)) } },
        )
    }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(stringResource(R.string.strength_delete_title)) },
            text = { Text(if (hasRecordings) stringResource(R.string.unified_delete) else stringResource(R.string.strength_delete_text, malteish.athlete.ui.plan.deletedAssignmentText(KIND_STRENGTH, workout.id, planVm))) },
            confirmButton = { TextButton(onClick = { askDelete = false; vm.delete(workout.id) { navigator.back() } }) { Text(stringResource(R.string.action_delete_confirm)) } },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (askTemplate) {
        var name by rememberSaveable { mutableStateOf(template?.name ?: "") }
        AlertDialog(
            onDismissRequest = { askTemplate = false },
            title = { Text(stringResource(R.string.strength_save_as_template)) },
            text = { OutlinedTextField(name, { name = it.take(200) }, label = { Text(stringResource(R.string.strength_template_name)) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    askTemplate = false
                    if (activity != null && (hasRecordings || routine != null)) {
                        unified.save(listOf(activity.asRoutine(name.trim(), log))) { navigator.push(Route.Routines) }
                    } else vm.templateFromWorkout(workout, name.trim()) { navigator.push(Route.TemplateEdit(it)) }
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { askTemplate = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun EntryCard(
    index: Int,
    workout: Workout,
    entry: EffectiveEntry,
    exercise: Exercise,
    last: LastTime?,
    showRir: Boolean,
    draft: SetDraft,
    source: LastTime?,
    pending: List<SetDraft>,
    onCopy: () -> Unit,
    onChangeCopies: (List<SetDraft>) -> Unit,
    inputOpen: Boolean,
    lastConfirmed: String?,
    onDraft: (SetDraft) -> Unit,
    onConfirm: () -> Unit,
    onUndo: (EffectiveSet) -> Unit,
    onRestore: (EffectiveSet) -> Unit,
    onEdit: (EffectiveSet) -> Unit,
    onOpenExercise: () -> Unit,
    onSuperset: (Boolean) -> Unit,
    onChange: () -> Unit,
    onRemove: (() -> Unit)?,
    onAddLater: () -> Unit,
    onNote: (String) -> Unit,
) {
    val lang = catalogueLanguage()
    val live = workout.state == WorkoutState.ACTIVE
    val group = entry.entry.supersetGroup
    SectionCard(null) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpenExercise).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("${index + 1}. ${exercise.name(lang)}", style = MaterialTheme.typography.titleLarge)
                if (group != null) Text(stringResource(R.string.strength_superset_label, group), style = MaterialTheme.typography.labelLarge)
                if (entry.exerciseCorrected) Muted(stringResource(R.string.strength_exercise_corrected))
            }
            Text(stringResource(R.string.strength_history_short), style = MaterialTheme.typography.labelLarge)
        }
        val counted = entry.sets.filter { it.counts }
        val comparisonLabel = if (last?.selected == true) R.string.strength_repeat_value else R.string.strength_last_time_short
        if (last?.selected == true) {
            Muted(stringResource(R.string.strength_repeat_source, last.localDate, counted.size, last.sets.size))
            last.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        } else if (last != null) {
            Muted(stringResource(R.string.strength_last_time, last.localDate, last.sets.map { setText(it.values, exercise.profile) }.joinToString("; ").ifEmpty { "–" }))
            last.note?.let { Text(stringResource(R.string.strength_last_note, it), style = MaterialTheme.typography.bodyMedium) }
        }
        entry.sets.forEach { s ->
            SetRow(s, exercise, last?.sets?.getOrNull(counted.indexOf(s)), live && s.set.id == lastConfirmed && s.counts, comparisonLabel,
                onUndo = { onUndo(s) }, onRestore = { onRestore(s) }, onEdit = { onEdit(s) })
        }
        if (inputOpen && pending.isNotEmpty()) {
            HorizontalDivider()
            PendingSets(pending, counted.size, exercise, showRir, onChangeCopies)
        } else if (inputOpen) {
            HorizontalDivider()
            val n = counted.size + 1
            if (source != null && source.sets.size > counted.size) {
                OutlinedButton(onClick = onCopy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(
                        if (counted.isEmpty()) R.string.ux_copy_sets else R.string.ux_copy_remaining,
                        source.localDate,
                    ))
                }
            }
            val previous = last?.sets?.getOrNull(n - 1)
            val nextLabel = if (last?.selected == true && previous == null) R.string.strength_repeat_extra else R.string.strength_next_set
            Text(
                stringResource(nextLabel, n) + (previous?.let { " · " + stringResource(comparisonLabel, setText(it.values, exercise.profile)) } ?: ""),
                style = MaterialTheme.typography.titleSmall,
            )
            SetFields(draft, exercise, showRir, onDraft)
            if (!live) BigButton(
                stringResource(R.string.strength_add_set_later),
                onClick = onConfirm,
                enabled = draft.valid(exercise.profile),
            )
        } else {
            OutlinedButton(onClick = onAddLater) { Text(stringResource(R.string.strength_add_forgotten_set)) }
        }
        Disclosure(stringResource(R.string.strength_exercise_note), summary = entry.entry.note?.takeIf { it.isNotBlank() }, icon = R.drawable.ic_note) {
            NoteField(entry.entry.note.orEmpty(), stringResource(R.string.strength_exercise_note), onNote)
        }
        Disclosure(stringResource(R.string.ux_other_options), icon = R.drawable.ic_sliders) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (index > 0) {
                    val linked = group != null && workout.entries[index - 1].supersetGroup == group
                    TextButton(onClick = { onSuperset(!linked) }) {
                        Text(stringResource(if (linked) R.string.strength_superset_unlink else R.string.strength_superset_link))
                    }
                } else if (group != null) {
                    TextButton(onClick = { onSuperset(false) }) { Text(stringResource(R.string.strength_superset_unlink)) }
                }
                TextButton(onClick = onChange) { Text(stringResource(R.string.strength_change_exercise)) }
                if (entry.sets.isEmpty() && onRemove != null) TextButton(onClick = onRemove) { Text(stringResource(R.string.action_remove)) }
            }
        }
    }
}

@Composable
private fun PendingSets(
    rows: List<SetDraft>,
    completed: Int,
    exercise: Exercise,
    showRir: Boolean,
    onChange: (List<SetDraft>) -> Unit,
) {
    var editing by remember(completed) { mutableStateOf<Int?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.ux_pending_sets), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { onChange(emptyList()) }) { Text(stringResource(R.string.ux_clear_sets)) }
    }
    rows.forEachIndexed { index, row ->
        val number = completed + index + 1
        val label = stringResource(R.string.strength_set_n, number)
        val details = buildList {
            add(setText(row.values(), exercise.profile))
            if (row.flags.warmup) add(stringResource(R.string.strength_flag_warmup))
            if (row.flags.drop) add(stringResource(R.string.strength_flag_drop))
            if (row.flags.failure) add(stringResource(R.string.strength_flag_failure))
            if (showRir) row.rirValue()?.let { add(stringResource(R.string.strength_rir_value, malteish.athlete.strength.formatRir(it))) }
        }
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { editing = index }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label + " · " + details.joinToString(" · "), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            TextButton(onClick = { editing = index }) { Text(stringResource(R.string.ux_edit_draft)) }
        }
    }
    editing?.let { index ->
        EditSetDialog(
            stringResource(R.string.strength_edit_set, completed + index + 1), rows[index], exercise, showRir,
            onDismiss = { editing = null },
            onSave = { updated ->
                onChange(rows.toMutableList().apply { set(index, updated) })
                editing = null
            },
        )
    }
}

@Composable
private fun SetRow(s: EffectiveSet, exercise: Exercise, previous: EffectiveSet?, undoable: Boolean, comparisonLabel: Int, onUndo: () -> Unit, onRestore: () -> Unit, onEdit: () -> Unit) {
    val flags = buildList {
        if (s.flags.warmup) add(stringResource(R.string.strength_flag_warmup))
        if (s.flags.drop) add(stringResource(R.string.strength_flag_drop))
        if (s.flags.failure) add(stringResource(R.string.strength_flag_failure))
        s.rir?.let { add(stringResource(R.string.strength_rir_value, malteish.athlete.strength.formatRir(it))) }
        if (s.set.addedLater) add(stringResource(R.string.strength_added_later))
        if (s.corrected.any { it != StrengthField.WITHDRAWN }) add(stringResource(R.string.strength_corrected))
    }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onEdit).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.strength_set_n, s.position + 1) + ": " + setText(s.values, exercise.profile),
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Medium,
                textDecoration = if (s.withdrawn) TextDecoration.LineThrough else null,
            )
            if (s.withdrawn) Muted(stringResource(R.string.strength_withdrawn))
            if (flags.isNotEmpty()) Muted(flags.joinToString(" · "))
            previous?.let { Muted(stringResource(comparisonLabel, setText(it.values, exercise.profile))) }
        }
        when {
            s.withdrawn -> TextButton(onClick = onRestore) { Text(stringResource(R.string.strength_restore)) }
            undoable -> OutlinedButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.strength_undo)) }
        }
    }
}

/** A note field that saves shortly after typing stops, and at once when the screen is left. */
@Composable
fun NoteField(stored: String, label: String, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(stored) }
    val latest = rememberUpdatedState(Triple(text, stored, onSave))
    LaunchedEffect(text) {
        if (text != stored) {
            delay(700)
            onSave(text)
        }
    }
    DisposableEffect(Unit) {
        onDispose { latest.value.let { (now, was, save) -> if (now != was) save(now) } }
    }
    OutlinedTextField(text, { text = it.take(10_000) }, label = { Text(label) }, modifier = Modifier.fillMaxWidth().then(rememberKeepAboveKeyboard()), minLines = 1)
}

@Composable
private fun BodyWeightField(workout: Workout, onSave: (Long?) -> Unit) {
    val loc = locale()
    var text by rememberSaveable(workout.id) { mutableStateOf(workout.bodyWeightG?.let { decimal(it, loc) }.orEmpty()) }
    val parsed = parseMilli(text)
    val grams = if (text.isBlank()) null else parsed?.takeIf { it > 0 }
    val pending = (text.isBlank() || grams != null) && grams != workout.bodyWeightG
    val flush by rememberUpdatedState { if (pending) onSave(grams) }
    LaunchedEffect(text) {
        delay(700)
        flush()
    }
    // A quick collapse also disposes the editor. Save the last valid edit before the debounce expires.
    DisposableEffect(workout.id) { onDispose { flush() } }
    OutlinedTextField(
        text, { text = it.take(10) },
        label = { Text(stringResource(R.string.strength_body_weight)) },
        supportingText = { Text(stringResource(R.string.strength_body_weight_hint)) },
        isError = text.isNotBlank() && (parsed == null || parsed <= 0),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().then(rememberKeepAboveKeyboard()),
    )
    if (text.isBlank() && workout.bodyWeightG == null) {
        malteish.athlete.ui.health.WeightSuggestion(workout.localDate, workout.startUtcMs) { weight ->
            text = decimal(weight, loc)
        }
    }
}

@Composable
private fun CorrectionHistory(history: List<StrengthCorrection>, workout: Workout, catalogue: Catalogue, lang: String, zone: ZoneId, onRevoke: (String) -> Unit) {
    val setNumbers = workout.entries.flatMap { e -> e.sets.mapIndexed { i, s -> s.id to (catalogue[e.exerciseRef]?.name(lang).orEmpty() + " · " + (i + 1)) } }.toMap()
    val entryNames = workout.entries.associate { it.id to (catalogue[it.exerciseRef]?.name(lang) ?: it.exerciseRef) }
    Disclosure(stringResource(R.string.strength_corrections)) {
        Muted(stringResource(R.string.strength_corrections_hint))
        history.asReversed().forEach { c ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val target = setNumbers[c.targetId] ?: entryNames[c.targetId]
                        ?: if (c.targetId == workout.id) stringResource(R.string.strength_this_workout) else c.targetId
                    val value = when (c.field) {
                        StrengthField.EXERCISE -> c.value?.let { catalogue[it]?.name(lang) ?: it }
                        StrengthField.WITHDRAWN -> stringResource(if (c.value == "true") R.string.strength_withdrawn else R.string.strength_restored)
                        else -> c.value ?: "–"
                    }
                    Text("$target · ${fieldName(c.field)}: $value", style = MaterialTheme.typography.bodyMedium)
                    Muted(Format.dateTime(c.createdUtcMs, zone) + (c.revokedUtcMs?.let { " · " + stringResource(R.string.strength_revoked) } ?: ""))
                }
                if (c.revokedUtcMs == null) TextButton(onClick = { onRevoke(c.id) }) { Text(stringResource(R.string.action_revoke)) }
            }
        }
    }
}

@Composable
private fun fieldName(f: StrengthField): String = stringResource(
    when (f) {
        StrengthField.LOAD -> R.string.strength_field_load
        StrengthField.REPS -> R.string.strength_field_reps
        StrengthField.DURATION -> R.string.strength_field_duration
        StrengthField.DISTANCE -> R.string.strength_field_distance
        StrengthField.RIR -> R.string.strength_field_rir
        StrengthField.FLAGS -> R.string.strength_field_flags
        StrengthField.WITHDRAWN -> R.string.strength_field_withdrawn
        StrengthField.EXERCISE -> R.string.strength_field_exercise
        StrengthField.RPE -> R.string.edit_rpe
    },
)

/**
 * Effort rating of the finished workout (spec 3.1, 3.9), entered after the workout or later, and the subjective load
 * it gives: rating × minutes from start to end, rests between sets included. Saved as a correction on the workout,
 * so the time of rating is kept and a change can be revoked.
 */
@Composable
private fun RatingCard(workout: Workout, duration: Long?, zone: ZoneId, locale: java.util.Locale, onSave: (Int?) -> Unit) {
    val stored = workout.rpe()
    var rpe by rememberSaveable(stored) { mutableStateOf(stored) }
    SectionCard(stringResource(R.string.edit_rpe)) {
        RpeChooser(rpe) { rpe = it }
        Button(enabled = rpe != stored, onClick = { onSave(rpe) }) { Text(stringResource(R.string.action_save)) }
        val load = duration?.let { SubjectiveLoads.of(stored, it, workout.rating()?.createdUtcMs) }
        MetricRow(
            stringResource(R.string.load_subjective),
            load?.let { stringResource(R.string.load_subjective_value, it.rpe, String.format(locale, "%.1f", it.minutes), String.format(locale, "%.0f", it.au)) }
                ?: stringResource(R.string.load_no_rating),
            load?.ratedUtcMs?.let { stringResource(R.string.load_rated_at, Format.dateTime(it, zone)) } ?: stringResource(R.string.origin_calculated),
            stringResource(R.string.unified_rpe_info),
        )
    }
}
