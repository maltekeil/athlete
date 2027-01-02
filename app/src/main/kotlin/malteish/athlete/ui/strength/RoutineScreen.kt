package malteish.athlete.ui.strength

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.text.KeyboardOptions
import java.time.LocalDate
import malteish.athlete.ui.LocalActivityTypes
import malteish.athlete.ui.movementTitle
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.MOVEMENTS
import malteish.athlete.plan.ROWING
import malteish.athlete.plan.movementSport
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.plan.Step
import malteish.athlete.plan.recentExercises
import malteish.athlete.recording.Movement
import malteish.athlete.recording.Sport
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Template
import malteish.athlete.strength.prescription
import malteish.athlete.strength.values
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Muted
import malteish.athlete.ui.NavigationRow
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.health.rememberToday
import malteish.athlete.ui.plan.DayPicker
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.PlannedSteps
import malteish.athlete.ui.plan.dueTemplates
import malteish.athlete.ui.plan.nextDays
import malteish.athlete.ui.plan.program
import malteish.athlete.ui.plan.stepsDescription
import malteish.athlete.ui.plan.stepsFromText
import malteish.athlete.ui.rememberKeepAboveKeyboard

/** Templates due on [day] in the calendar; one already trained that day is shown by its training alone. */
@Composable
fun RoutineAppointments(navigator: Navigator, routines: List<SavedRoutine>, activities: List<Activity>, day: LocalDate) {
    for (row in remember(routines, activities, day) { dueTemplates(routines, activities, day) }) {
        NavigationRow(row.routine.name, icon = R.drawable.ic_plan) { navigator.push(Route.RoutineEdit(row.id)) }
    }
}

/** Edits the template [id], or a new one if empty, then with [day] as its first day. Nothing is stored before "Speichern". */
@Composable
fun RoutineEditScreen(
    id: String, day: String, navigator: Navigator, vm: UnifiedViewModel = viewModel(), strength: StrengthViewModel = viewModel(),
    plan: PlanViewModel = viewModel(),
) {
    val rows by vm.routines.collectAsStateWithLifecycle()
    val data by strength.data.collectAsStateWithLifecycle()
    val activities by plan.activities.collectAsStateWithLifecycle()
    val row = rows.firstOrNull { it.id == id && it.owner == null }
    val stored = data
    if (stored == null || (id.isNotEmpty() && row == null)) {
        Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp))
        return
    }
    var removing by rememberSaveable { mutableStateOf(false) }
    RoutineEditor(
        row?.routine, listOf(day).filter { it.isNotEmpty() }, strength, strength.catalogue(stored), stored.templates.filterNot { it.archived }, activities.orEmpty(),
        onDismiss = { navigator.back() }, onRemove = if (row == null) null else ({ removing = true }),
    ) { vm.save(listOf(it), row?.id) { navigator.back() } }
    if (removing && row != null) AlertDialog(
        onDismissRequest = { removing = false }, title = { Text(row.routine.name) },
        text = { Text(stringResource(R.string.unified_delete_routine)) },
        confirmButton = { TextButton(onClick = { removing = false; vm.delete(row.id); navigator.back() }) { Text(stringResource(R.string.action_delete_confirm)) } },
        dismissButton = { TextButton(onClick = { removing = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun RoutineEditor(
    old: Routine?, firstDays: List<String>, strength: StrengthViewModel, catalogue: Catalogue, templates: List<Template>, activities: List<Activity>,
    onDismiss: () -> Unit, onRemove: (() -> Unit)?, onSave: (Routine) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var dates by rememberSaveable { mutableStateOf(old?.dates ?: firstDays) }
    var encoded by rememberSaveable { mutableStateOf(old?.encode().orEmpty()) }
    val steps = remember(encoded) { if (encoded.isEmpty()) emptyList() else Routine.decode(encoded).exercises }
    // The rows need names of their own while they are dragged; they are not stored.
    var ids by rememberSaveable { mutableStateOf(steps.indices.map { "step-$it" }) }
    var next by rememberSaveable { mutableStateOf(steps.size) }
    fun set(updated: List<Pair<String, RoutineExercise>>) {
        if (updated.size > Routine.MAX_EXERCISES) return
        encoded = if (updated.isEmpty()) "" else Routine("draft", updated.map { it.second }).encode()
        ids = updated.map { it.first }
    }
    val rows = ids.zip(steps)
    fun add(added: List<RoutineExercise>) {
        set(rows + added.map { "step-${next++}" to it })
    }
    fun move(id: String, to: Int) = set(rows.withMoved(id, to))

    var picking by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var discard by rememberSaveable { mutableStateOf(false) }
    val changed = name.trim() != old?.name.orEmpty() || dates != (old?.dates ?: firstDays) || steps != old?.exercises.orEmpty()
    BackHandler(enabled = changed) { discard = true }
    val today = rememberToday()

    val list = rememberLazyListState()
    // The drag outlives a recomposition, so it has to drop into the rows of that moment, not into the first ones.
    val drop = rememberUpdatedState<(String, Int) -> Unit> { id, index -> move(id, index) }
    val reorder = remember { Reorder(list) { id, order, _ -> drop.value(id, order.indexOf(id)) } }
    LaunchedEffect(ids, reorder.dragged) { if (reorder.dragged == null && reorder.order.orEmpty() == ids) reorder.order = null }
    val edge = with(LocalDensity.current) { 88.dp.toPx() }
    LaunchedEffect(reorder.dragged) { reorder.scrollAtEdges(edge) }
    val order = reorder.order?.takeIf { it.toSet() == ids.toSet() } ?: ids
    val latest = rememberUpdatedState(order)
    val byId = rows.toMap()

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "name") {
                OutlinedTextField(
                    name, { name = it.take(200) }, modifier = Modifier.fillMaxWidth().then(rememberKeepAboveKeyboard()),
                    label = { Text(stringResource(R.string.strength_template_name)) }, singleLine = true,
                )
            }
            items(order, key = { it }) { id ->
                val step = byId[id] ?: return@items
                val index = order.indexOf(id)
                StepRow(
                    step, catalogue, reorder.card(id), reorder.handle(id) { latest.value },
                    up = if (index > 0) ({ move(id, index - 1) }) else null, down = if (index < order.lastIndex) ({ move(id, index + 1) }) else null,
                ) { editing = id }
            }
            if (steps.size < Routine.MAX_EXERCISES) item(key = "add") {
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.training_add)) }
            }
            item(key = "days") {
                Disclosure(
                    stringResource(R.string.template_days), summary = nextDays(dates, today) ?: stringResource(R.string.template_days_none),
                    icon = R.drawable.ic_plan,
                ) {
                    DayPicker(dates.map(LocalDate::parse).toSet(), today) { days ->
                        if (days.size <= Routine.MAX_DATES) dates = days.sorted().map { it.toString() }
                    }
                }
            }
            if (templates.isNotEmpty() && steps.size < Routine.MAX_EXERCISES) item(key = "insert") {
                Disclosure(stringResource(R.string.unified_use_template)) {
                    templates.forEach { template ->
                        TextButton(enabled = template.items.size + steps.size <= Routine.MAX_EXERCISES, onClick = {
                            val offset = steps.mapNotNull { it.group }.maxOrNull() ?: 0
                            add(template.items.map { item -> item.prescription().copy(group = item.supersetGroup?.plus(offset)) })
                        }) { Text(template.name) }
                    }
                }
            }
            if (onRemove != null) item(key = "remove") {
                TextButton(onClick = onRemove) { Text(stringResource(R.string.strength_delete_template), color = MaterialTheme.colorScheme.error) }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                BigButton(
                    stringResource(R.string.action_save), onClick = { onSave(Routine(name.trim(), steps, dates.sorted(), old?.prefill)) },
                    enabled = name.isNotBlank() && steps.isNotEmpty(),
                )
            }
        }
    }
    if (picking) ExercisePicker(
        catalogue, onDismiss = { picking = false }, onPick = { exercise ->
            picking = false
            add(listOf(RoutineExercise(exercise = exercise.ref, sets = 3)))
        },
        onCreate = { strength.saveExercise(it) }, createdUtcMs = strength::createdNow, recent = remember(activities) { recentExercises(activities) },
        onMove = { key ->
            picking = false
            add(listOf(RoutineExercise(sport = key)))
        },
    )
    editing?.let { id ->
        val step = byId[id]
        if (step != null) StepEditor(step, catalogue, dismiss = { editing = null }, remove = { editing = null; set(rows.filter { it.first != id }) }) { updated ->
            set(rows.map { if (it.first == id) id to updated else it })
            editing = null
        }
    }
    if (discard) AlertDialog(
        onDismissRequest = { discard = false }, title = { Text(stringResource(R.string.iv_confirm)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.iv_discard)) } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text(stringResource(R.string.iv_keep)) } },
    )
}

@Composable
private fun StepRow(
    step: RoutineExercise, catalogue: Catalogue, card: Modifier, handle: Modifier, up: (() -> Unit)?, down: (() -> Unit)?, onEdit: () -> Unit,
) = SectionCard(null, card, inset = 0.dp) {
    val title = step.title(catalogue)
    Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        DragHandle(title, handle, up, down)
        Column(
            Modifier.weight(1f).clickable(role = Role.Button, onClick = onEdit).heightIn(min = 64.dp).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            val exercise = step.exercise?.let { catalogue[it] }
            val detail = if (step.exercise == null) step.program?.let { text -> programSteps(text)?.let { stepsDescription(it) } ?: text }
                else exercise?.let { e -> step.values().takeIf { it.presentFields().isNotEmpty() }?.let { setText(it, e.profile) } }
            if (!detail.isNullOrEmpty()) Muted(detail)
        }
    }
}

/**
 * A stored programme as steps of the plan's editor, empty without one. Null if the editor cannot show it, for example
 * repeats nested deeper than a plan allows: such a programme is still valid and must be kept as it is.
 */
internal fun programSteps(program: String?): List<Step>? =
    if (program == null) emptyList() else stepsFromText(program, emptyList(), "template", mutableSetOf())

private fun motionOf(sport: String?): Movement =
    if (sport == null || sport == ROWING) Movement.OTHER else Activity.sportMovement(movementSport(sport))

@Composable
private fun StepEditor(initial: RoutineExercise, catalogue: Catalogue, dismiss: () -> Unit, remove: () -> Unit, save: (RoutineExercise) -> Unit) {
    var stepText by rememberSaveable { mutableStateOf(Routine("draft", listOf(initial)).encode()) }
    val step = remember(stepText) { Routine.decode(stepText).exercises.single() }
    fun change(updated: RoutineExercise) { stepText = Routine("draft", listOf(updated)).encode() }
    val exercise = step.exercise?.let { catalogue[it] }
    val loc = locale()
    var draft by remember { mutableStateOf(SetDraft.of(step.values(), loc, exercise = exercise)) }
    var sets by rememberSaveable { mutableStateOf(step.sets?.toString().orEmpty()) }
    val program = remember(step.program) { programSteps(step.program) }
    val valid = if (step.exercise == null) true
        else (sets.toIntOrNull() ?: 0) in 1..1000 && (exercise == null || draft.valid(exercise.profile, complete = false))
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(step.title(catalogue)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step.exercise != null) {
                    OutlinedTextField(
                        sets, { sets = it }, label = { Text(stringResource(R.string.unified_set_count)) }, singleLine = true, isError = !valid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    if (exercise != null) SetFields(draft, exercise, showRir = false, kind = false) { draft = it }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (sport in MOVEMENTS + LocalActivityTypes.current.keys) ChoiceChip(
                            step.sport == sport, { change(step.copy(sport = sport, outdoor = sport != ROWING && step.outdoor)) },
                            label = { Text(movementTitle(sport)) },
                        )
                    }
                    if (step.sport != ROWING) ToggleRow(stringResource(R.string.env_outdoor_gps), step.outdoor) { change(step.copy(outdoor = it)) }
                    if (program == null) {
                        Text(step.program.orEmpty())
                        Muted(stringResource(R.string.template_program_kept))
                    } else PlannedSteps(program, "template", emptySet(), motionOf(step.sport)) { change(step.copy(program = it.program()?.encode())) }
                }
                PulseSwitch(step.pulse) { change(step.copy(pulse = it)) }
                OutlinedTextField(
                    step.note.orEmpty(), { change(step.copy(note = it.take(10000).ifBlank { null })) }, label = { Text(stringResource(R.string.edit_note)) },
                )
                TextButton(onClick = remove) { Text(stringResource(R.string.unified_remove), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val values = draft.values()
                save(
                    if (exercise == null) step.copy(sets = sets.toIntOrNull())
                    else step.copy(sets = sets.toIntOrNull(), loadMilli = values.loadMilli, reps = values.reps, durationS = values.durationS, distanceM = values.distanceM),
                )
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
