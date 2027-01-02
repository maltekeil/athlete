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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import malteish.athlete.R
import malteish.athlete.plan.TrainingRow
import malteish.athlete.plan.performed
import malteish.athlete.plan.recentExercises
import malteish.athlete.plan.toMove
import malteish.athlete.plan.trainingRows
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveEntry
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LastTime
import malteish.athlete.strength.StrengthCorrection
import malteish.athlete.strength.StrengthCorrections
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.StrengthField
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.canRevoke
import malteish.athlete.strength.comparison
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.strength.parseMilli
import malteish.athlete.strength.rating
import malteish.athlete.strength.rpe
import malteish.athlete.training.SubjectiveLoads
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.MetricRow
import malteish.athlete.ui.Muted
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.Signal
import malteish.athlete.ui.SignalLabel
import malteish.athlete.ui.dayLabel
import malteish.athlete.ui.likeLabel
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.rememberKeepAboveKeyboard
import malteish.athlete.ui.rpeAnchor
import malteish.athlete.ui.tabular

/** A training: the list to work through while it runs, afterwards the page to look at and correct it (spec 3.3). */
@Composable
fun WorkoutScreen(workoutId: String, vm: StrengthViewModel, navigator: Navigator, unified: UnifiedViewModel = viewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    val d = data ?: run { Muted("…", Modifier.padding(16.dp)); return }
    val workout = d.workouts.firstOrNull { it.id == workoutId } ?: run { Muted(stringResource(R.string.strength_workout_gone), Modifier.padding(16.dp)); return }
    if (workout.state == WorkoutState.ACTIVE) TrainingList(workout, d, vm, unified, navigator)
    else FinishedTraining(workout, d, vm, unified, navigator)
}

/** The name of the saved routine or template a training came from; a repeated training has none of its own. */
internal fun sourceName(workout: Workout, d: StrengthData, routines: List<SavedRoutine>): String? =
    routines.firstOrNull { it.owner == workout.id }?.routine?.name?.takeIf { name -> routines.any { it.owner == null && it.routine.name == name } }
        ?: workout.templateId?.let { id -> d.templates.firstOrNull { it.id == id }?.name }

@Composable
private fun FinishedTraining(workout: Workout, d: StrengthData, vm: StrengthViewModel, unified: UnifiedViewModel, navigator: Navigator) {
    val log by unified.log.collectAsStateWithLifecycle()
    val routines by unified.routines.collectAsStateWithLifecycle()
    val showRir by vm.showRir.collectAsStateWithLifecycle()
    val planVm: PlanViewModel = viewModel()
    val activities by planVm.activities.collectAsStateWithLifecycle()
    val activity = activities?.firstOrNull { it.workout?.id == workout.id }
    val hasRecordings = log.parts.any { it.workoutId == workout.id }
    val catalogue = remember(d.exercises) { vm.catalogue(d) }
    val lang = catalogueLanguage()
    val loc = locale()
    val zone = runCatching { ZoneId.of(workout.timeZone) }.getOrDefault(ZoneId.systemDefault())
    val drafts = remember(workout.id) { mutableStateMapOf<DraftKey, SetDraft>() }
    // Exercises that were not done are left out, unless they were added here to enter their sets.
    var added by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val entries = workout.effectiveEntries().filter { it.sets.isNotEmpty() || workout.manual || it.entry.id in added }
    var addingLater by rememberSaveable(workout.id) {
        mutableStateOf(entries.singleOrNull()?.takeIf { workout.manual && it.sets.isEmpty() }?.entry?.id)
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pair<EffectiveEntry, EffectiveSet>?>(null) }
    var askDelete by rememberSaveable { mutableStateOf(false) }
    var askTemplate by rememberSaveable { mutableStateOf(false) }
    val name = sourceName(workout, d, routines)
    val repeated = name ?: runCatching { LocalDate.parse(workout.localDate) }.getOrNull()?.let { likeLabel(it) }.orEmpty()
    val list = rememberLazyListState()
    val byId = entries.associateBy { it.entry.id }
    val moves = activity?.movements.orEmpty().associateBy { it.id }
    val rows = trainingRows(
        entries.map { it.entry }, moves.values.map { it.toMove() }, order = log.orders[workout.id].orEmpty(),
    )
    val cards = trainingCards(list, workout.id, rows, unified)

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SignalLabel(
                    Signal.READY, name ?: stringResource(R.string.unified_summary), if (workout.startKnown) Format.dateTime(workout.startUtcMs, zone) else workout.localDate, prominent = true,
                )
                if (workout.manual) Muted(stringResource(R.string.strength_manual_workout))
                workout.endUtcMs?.let { MetricRow(stringResource(R.string.strength_duration), Format.duration(it - workout.startUtcMs)) }
                if (workout.startKnown && workout.endUtcMs != null) malteish.athlete.ui.TrainingTimeEditor(workout.id, strength = true)
            }
            if (activity != null && activity.performed) item {
                OutlinedButton(
                    onClick = { unified.repeat(activity, repeated) { navigator.training(it) } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(stringResource(R.string.unified_repeat)) }
            }
            if (activity != null) item { TrainingSummary(activity, unified, log, catalogue) }
            if (activity != null && activity.performed) item { PlanAgainstTraining(activity, unified, planVm, catalogue, navigator) }
            items(cards, key = { it.row.key }) { card ->
                val id = when (val row = card.row) {
                    is TrainingRow.Moved -> {
                        FinishedMovement(moves.getValue(row.session), card, zone, navigator)
                        return@items
                    }
                    is TrainingRow.Sets -> row.entry
                    is TrainingRow.Planned -> return@items
                }
                val e = byId.getValue(id)
                val exercise = catalogue[e.exerciseRef]
                if (exercise == null) {
                    SectionCard(e.exerciseRef) { Muted(stringResource(R.string.strength_unknown_exercise)) }
                    return@items
                }
                val last = remember(d, id) { e.comparison(d.workouts, workout) }
                // Supersets join what is on screen, not an exercise left out in between.
                val previous = entries.getOrNull(entries.indexOf(e) - 1)
                val draft = drafts[e.draftKey] ?: SetDraft.of(exercise.suggestedValues(last, null, e.sets), loc, exercise = exercise)
                FinishedExercise(
                    card, e, previous, exercise, last, showRir, draft, inputOpen = addingLater == id,
                    onDraft = { drafts[e.draftKey] = it },
                    onConfirm = {
                        vm.confirm(workout.id, id, draft.values(), if (showRir) draft.rirValue() else null, draft.flags, addedLater = true) {
                            drafts.remove(e.draftKey)
                            if (addingLater == id) addingLater = null
                        }
                    },
                    onRestore = { vm.restore(workout.id, it.set.id) }, onEdit = { editing = e to it },
                    onOpenExercise = { navigator.push(Route.ExerciseDetail(e.exerciseRef)) },
                    onSuperset = { linked ->
                        vm.setSuperset(workout, workout.entries.indexOf(e.entry), linked, workout.entries.indexOf(previous?.entry))
                    },
                    onChange = { changing = id },
                    onRemove = { vm.removeEmptyEntry(id) }, onAddLater = { addingLater = id }, onNote = { vm.setEntryNote(id, it) },
                )
            }
            item {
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
            item { RatingCard(workout, activity?.loadDurationMs, zone, loc) { vm.setRating(workout.id, it) } }
            item { malteish.athlete.ui.TrainingContext(workout.id, strength = true) }
            if (activity != null && activity.hasStrength) item { malteish.athlete.ui.WorkoutValues(activity) }
            item {
                Disclosure(stringResource(R.string.ux_other_options), icon = R.drawable.ic_sliders) {
                    OutlinedButton(onClick = { askTemplate = true }, enabled = activity?.performed == true, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.strength_save_as_template)) }
                    TrainingAssignment(workout, planVm, navigator)
                    if (workout.startKnown && workout.endUtcMs != null) malteish.athlete.ui.TrainingStructureEditor(workout.id, strength = true) { navigator.back() }
                    TextButton(onClick = { askDelete = true }) { Text(stringResource(R.string.strength_delete_workout), color = MaterialTheme.colorScheme.error) }
                }
            }
            val layer = StrengthCorrections(workout.corrections)
            if (layer.history.isNotEmpty()) {
                item { CorrectionHistory(layer.history, workout, catalogue, lang, zone) { vm.revoke(it) } }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                BigButton(stringResource(R.string.ux_done), onClick = { navigator.back() })
            }
        }
    }

    if (picking) ExercisePicker(
        catalogue, onDismiss = { picking = false },
        onPick = {
            picking = false
            fun enter(id: String) {
                added = added + id
                addingLater = id
            }
            // An exercise left out in the training gets its forgotten sets itself, not a second card.
            val untouched = workout.effectiveEntries().firstOrNull { e -> e.exerciseRef == it.ref && e.sets.isEmpty() && e !in entries }
            if (untouched != null) enter(untouched.entry.id) else vm.addExercise(workout.id, it.ref, ::enter)
        },
        onCreate = { vm.saveExercise(it) }, createdUtcMs = vm::createdNow,
        recent = remember(activities) { recentExercises(activities.orEmpty()) },
    )
    changing?.let { entryId ->
        val e = entries.firstOrNull { it.entry.id == entryId }
        ExercisePicker(
            catalogue, onDismiss = { changing = null },
            onPick = { changing = null; if (e != null && it.ref != e.exerciseRef) vm.changeExercise(workout.id, entryId, it.ref) },
            onCreate = { vm.saveExercise(it) }, createdUtcMs = vm::createdNow, profile = e?.exchangeProfile(catalogue),
            accept = { e?.canBecome(it, catalogue) ?: true },
        )
    }
    editing?.let { (e, s) ->
        catalogue[e.exerciseRef]?.let { exercise ->
            EditSetDialog(
                stringResource(R.string.strength_edit_set, e.visibleNumber(s)), SetDraft.of(s.values, loc, s.rir, s.flags, exercise), exercise, showRir,
                onDismiss = { editing = null },
                onDelete = { vm.withdraw(workout.id, s.set.id); editing = null },
                onSave = { draft ->
                    vm.correct(workout.id, s, draft.values(), if (showRir) draft.rirValue() else s.rir, draft.flags)
                    editing = null
                },
            )
        }
    }
    if (askDelete) DeleteTrainingDialog(workout.id, hasRecordings, planVm, { askDelete = false }) { vm.delete(workout.id) { navigator.back() } }
    if (askTemplate && activity != null) SaveAsTemplateDialog(activity, name.orEmpty(), log, unified, { askTemplate = false }) {
        navigator.push(Route.StrengthStart)
    }
}

@Composable
private fun FinishedExercise(
    card: TrainingCard, entry: EffectiveEntry, previous: EffectiveEntry?, exercise: Exercise, last: LastTime?, showRir: Boolean, draft: SetDraft, inputOpen: Boolean,
    onDraft: (SetDraft) -> Unit, onConfirm: () -> Unit, onRestore: (EffectiveSet) -> Unit, onEdit: (EffectiveSet) -> Unit,
    onOpenExercise: () -> Unit, onSuperset: (Boolean) -> Unit, onChange: () -> Unit, onRemove: () -> Unit, onAddLater: () -> Unit, onNote: (String) -> Unit,
) {
    val group = entry.entry.supersetGroup
    val name = exercise.name(catalogueLanguage())
    SectionCard(null, card.modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            card.Handle(name)
            Row(
                Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpenExercise).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleLarge)
                    if (group != null) Text(stringResource(R.string.strength_superset_label, group), style = MaterialTheme.typography.labelLarge)
                    if (entry.exerciseCorrected) Muted(stringResource(R.string.strength_exercise_corrected))
                }
                Text(stringResource(R.string.strength_history_short), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (last != null && last.sets.isNotEmpty()) {
            Muted(dayLabel(last.localDate) + ": " + setsText(last.sets.map { it.values }, exercise.profile))
            last.note?.let { Muted(stringResource(R.string.strength_last_note, it)) }
        }
        entry.sets.filter { it.counts }.forEachIndexed { index, s -> SetRow(s, index + 1, exercise) { onEdit(s) } }
        RemovedSets(entry, exercise, onRestore)
        if (inputOpen) Column(Modifier.then(rememberKeepAboveKeyboard()).focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HorizontalDivider()
            SetFields(draft, exercise, showRir, onChange = onDraft)
            BigButton(stringResource(R.string.strength_add_set_later), onClick = onConfirm, enabled = draft.valid(exercise.profile))
        } else OutlinedButton(onClick = onAddLater) { Text(stringResource(R.string.strength_add_forgotten_set)) }
        Disclosure(stringResource(R.string.strength_exercise_note), summary = entry.entry.note?.takeIf { it.isNotBlank() }, icon = R.drawable.ic_note) {
            NoteField(entry.entry.note.orEmpty(), stringResource(R.string.strength_exercise_note), onNote)
        }
        Disclosure(stringResource(R.string.ux_other_options), icon = R.drawable.ic_sliders) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                card.up?.let { TextButton(onClick = it) { Text(stringResource(R.string.strength_move_up)) } }
                card.down?.let { TextButton(onClick = it) { Text(stringResource(R.string.training_move_down)) } }
                val linked = group != null && (previous == null || previous.entry.supersetGroup == group)
                if (previous != null || linked) TextButton(onClick = { onSuperset(!linked) }) {
                    Text(stringResource(if (linked) R.string.strength_superset_unlink else R.string.strength_superset_link))
                }
                TextButton(onClick = onChange) { Text(stringResource(R.string.strength_change_exercise)) }
                if (entry.sets.isEmpty()) TextButton(onClick = onRemove) { Text(stringResource(R.string.action_remove)) }
            }
        }
    }
}

@Composable
internal fun PendingSets(
    input: SetInput,
    completed: Int,
    exercise: Exercise,
    showRir: Boolean,
    onChange: (SetInput) -> Unit,
    confirmation: @Composable () -> Unit,
) {
    var editing by remember(completed) { mutableStateOf<Int?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.ux_pending_sets), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { onChange(SetInput()) }) { Text(stringResource(R.string.ux_clear_sets)) }
    }
    input.rows.forEachIndexed { index, pending ->
        val row = pending.draft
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
        if (index == 0) confirmation()
    }
    editing?.let { index ->
        EditSetDialog(
            stringResource(R.string.strength_edit_set, completed + index + 1), input.rows[index].draft, exercise, showRir,
            onDismiss = { editing = null },
            onDelete = { onChange(input.remove(index)); editing = null },
            onSave = { updated ->
                onChange(input.edit(index, updated))
                editing = null
            },
        )
    }
}

@Composable
private fun SetRow(s: EffectiveSet, number: Int, exercise: Exercise, onEdit: () -> Unit) {
    val flags = buildList {
        if (s.flags.warmup) add(stringResource(R.string.strength_flag_warmup))
        if (s.flags.drop) add(stringResource(R.string.strength_flag_drop))
        if (s.flags.failure) add(stringResource(R.string.strength_flag_failure))
        s.rir?.let { add(stringResource(R.string.strength_rir_value, malteish.athlete.strength.formatRir(it))) }
        if (s.set.addedLater) add(stringResource(R.string.strength_added_later))
        if (s.corrected.any { it != StrengthField.WITHDRAWN }) add(stringResource(R.string.strength_corrected))
    }
    Column(
        Modifier.fillMaxWidth().clickable(
            role = Role.Button, onClickLabel = stringResource(R.string.strength_edit_set, number), onClick = onEdit,
        ).heightIn(min = 48.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(setText(s.values, exercise.profile), style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.Medium)
        if (flags.isNotEmpty()) Muted(flags.joinToString(" · "))
    }
}

/** A note field that saves shortly after typing stops, and at once when the screen is left. */
@Composable
fun NoteField(stored: String, label: String, onSave: (String) -> Unit) {
    // Null until something is typed here: the field then follows the stored note, which another page may have changed.
    // Not saveable, because leaving stores what was typed and an old text must not come back later.
    var typed by remember { mutableStateOf<String?>(null) }
    val latest = rememberUpdatedState(Triple(typed, stored, onSave))
    LaunchedEffect(typed) {
        typed?.let {
            delay(700)
            // The callback of now, not of the last keystroke: it may store more than the note.
            latest.value.third(it)
        }
    }
    DisposableEffect(Unit) {
        onDispose { latest.value.let { (now, was, save) -> if (now != null && now.trim() != was.trim()) save(now) } }
    }
    OutlinedTextField(typed ?: stored, { typed = it.take(10_000) }, label = { Text(label) }, modifier = Modifier.fillMaxWidth().then(rememberKeepAboveKeyboard()), minLines = 1)
}

@Composable
internal fun BodyWeightField(workout: Workout, onSave: (Long?) -> Unit) {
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
internal fun CorrectionHistory(history: List<StrengthCorrection>, workout: Workout, catalogue: Catalogue, lang: String, zone: ZoneId, onRevoke: (String) -> Unit) {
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
                    if (c.revokedUtcMs == null && !workout.canRevoke(c.id, catalogue)) Muted(stringResource(if (c.field == StrengthField.EXERCISE) R.string.strength_revoke_exercise else R.string.strength_revoke_load))
                    Muted(Format.dateTime(c.createdUtcMs, zone) + (c.revokedUtcMs?.let { " · " + stringResource(R.string.strength_revoked) } ?: ""))
                }
                if (c.revokedUtcMs == null) TextButton(onClick = { onRevoke(c.id) }, enabled = workout.canRevoke(c.id, catalogue)) { Text(stringResource(R.string.action_revoke)) }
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

/** Exertion 0–10 in one line; a second tap on the same number takes it back. */
@Composable
internal fun RpeRow(selected: Int?, onSelect: (Int?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (value in 0..10) {
            val on = value == selected
            val meaning = rpeAnchor(value)?.let { stringResource(it) }
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(MaterialTheme.shapes.small)
                    .background(if (on) colors.primary else colors.surfaceContainerHighest)
                    .selectable(on, role = Role.RadioButton) { onSelect(value.takeIf { !on }) }
                    .semantics { if (meaning != null) contentDescription = "$value, $meaning" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$value", style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false,
                    color = if (on) colors.onPrimary else colors.onSurface,
                )
            }
        }
    }
    selected?.let(::rpeAnchor)?.let { Muted(stringResource(it)) }
}

/**
 * Effort rating of the finished workout (spec 3.1, 3.9) and the subjective load it gives: rating × minutes from start
 * to end, rests between sets included. Saved at once as a correction on the workout, so the time of rating is kept and
 * a change can be revoked.
 */
@Composable
private fun RatingCard(workout: Workout, duration: Long?, zone: ZoneId, locale: java.util.Locale, onSave: (Int?) -> Unit) {
    val stored = workout.rpe()
    SectionCard(stringResource(R.string.edit_rpe)) {
        RpeRow(stored, onSave)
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
