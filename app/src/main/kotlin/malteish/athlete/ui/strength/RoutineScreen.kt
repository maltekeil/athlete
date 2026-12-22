package malteish.athlete.ui.strength

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Sport
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Template
import malteish.athlete.strength.prescription
import malteish.athlete.strength.values
import malteish.athlete.ui.AppViewModel
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.Muted
import malteish.athlete.ui.NavigationRow
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard

private fun begin(row: SavedRoutine, vm: UnifiedViewModel, navigator: Navigator) {
    if (row.routine.exercises.first().sport != null) navigator.push(Route.GuidedMovement(row.id, 0))
    else vm.start(row.routine) { navigator.push(Route.Workout(it)) }
}

@Composable
fun RoutineAppointments(
    navigator: Navigator, day: LocalDate, vm: UnifiedViewModel = viewModel(), strength: StrengthViewModel = viewModel(),
    app: AppViewModel = viewModel(),
) {
    val routines by vm.routines.collectAsStateWithLifecycle()
    val data by strength.data.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    for (row in routines.filter { it.owner == null && day.toString() in it.routine.dates }) {
        NavigationRow(row.routine.name, day.toString(), R.drawable.ic_plan) {
            if (data != null && strength.active(data) == null && live.sessionId == null && morning.measurementId == null) begin(row, vm, navigator)
            else navigator.push(Route.Routines)
        }
    }
}

@Composable
fun RoutineScreen(
    navigator: Navigator, vm: UnifiedViewModel = viewModel(), strength: StrengthViewModel = viewModel(), app: AppViewModel = viewModel(),
) {
    val rows by vm.routines.collectAsStateWithLifecycle()
    val data by strength.data.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    val items = rows.filter { it.owner == null }
    val catalogue = strength.catalogue(data)
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<SavedRoutine?>(null) }
    var preview by remember { mutableStateOf<List<Routine>?>(null) }
    val write = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export(uri, items.map { it.routine })
    }
    val read = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.preview(uri) { preview = it }
    }
    val key = editing
    if (key != null) {
        BackHandler { editing = null }
        val row = items.firstOrNull { it.id == key }
        if (key.isNotEmpty() && row == null) return
        RoutineEditor(row?.routine, strength, catalogue, data?.templates.orEmpty().filterNot { it.archived },
            onDismiss = { editing = null }, onSave = { vm.save(listOf(it), row?.id) { editing = null } })
        return
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Muted(stringResource(R.string.unified_plan_hint))
        BigButton(stringResource(R.string.unified_new), onClick = { editing = "" })
        items.forEach { row ->
            SectionCard(row.routine.name) {
                if (row.routine.dates.isNotEmpty()) Muted(row.routine.dates.joinToString(" · "))
                row.routine.exercises.forEachIndexed { index, step ->
                    Text("${index + 1}. " + step.title(catalogue) + " · " + stringResource(roleLabel(step.role)))
                    step.program?.let { Muted(it) }
                    step.exercise?.let { ref -> catalogue[ref]?.let { ex ->
                        if (step.values().presentFields().isNotEmpty()) Muted(setText(step.values(), ex.profile))
                    } }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(enabled = data != null && strength.active(data) == null && live.sessionId == null && morning.measurementId == null,
                        onClick = { begin(row, vm, navigator) }) { Text(stringResource(R.string.unified_start)) }
                    TextButton(onClick = { editing = row.id }) { Text(stringResource(R.string.unified_edit)) }
                    TextButton(onClick = { removing = row }) { Text(stringResource(R.string.unified_remove)) }
                }
            }
        }
        OutlinedButton(onClick = { read.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
            Text(stringResource(R.string.unified_import))
        }
        OutlinedButton(enabled = items.isNotEmpty(), onClick = { write.launch("athlete-training-${LocalDate.now()}.json") }) {
            Text(stringResource(R.string.unified_export))
        }
    }
    preview?.let { candidates ->
        AlertDialog(onDismissRequest = { preview = null }, title = { Text(stringResource(R.string.unified_preview)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    candidates.forEach { routine ->
                        Text(routine.name, style = MaterialTheme.typography.titleMedium)
                        if (routine.dates.isNotEmpty()) Muted(routine.dates.joinToString())
                        routine.exercises.forEach { Text(it.title(catalogue)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.save(candidates) { preview = null } }) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
    removing?.let { row ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text(row.routine.name) },
            text = { Text(stringResource(R.string.unified_delete_routine)) },
            confirmButton = { TextButton(onClick = { vm.delete(row.id); removing = null }) { Text(stringResource(R.string.action_delete_confirm)) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}

@Composable
private fun RoutineEditor(
    old: Routine?, strength: StrengthViewModel, catalogue: Catalogue, templates: List<Template>,
    onDismiss: () -> Unit, onSave: (Routine) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var dates by rememberSaveable { mutableStateOf(old?.dates?.joinToString().orEmpty()) }
    var encoded by rememberSaveable { mutableStateOf(old?.encode().orEmpty()) }
    val steps = remember(encoded) { if (encoded.isEmpty()) emptyList() else Routine.decode(encoded).exercises }
    fun setSteps(updated: List<RoutineExercise>) {
        if (updated.size <= 200) encoded = if (updated.isEmpty()) "" else Routine("draft", updated).encode()
    }
    var pick by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    val dateList = dates.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val valid = dateList.size <= 730 && dateList.distinct().size == dateList.size &&
        dateList.all { runCatching { LocalDate.parse(it).toString() == it }.getOrDefault(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(name, { name = it.take(200) }, modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.strength_template_name)) }, singleLine = true)
        OutlinedTextField(dates, { dates = it }, modifier = Modifier.fillMaxWidth(), isError = !valid,
            label = { Text(stringResource(R.string.unified_dates)) }, supportingText = { Text(stringResource(R.string.unified_dates_hint)) })
        steps.forEachIndexed { i, step ->
            SectionCard("${i + 1}. " + step.title(catalogue)) {
                Muted(stringResource(roleLabel(step.role)) + " · " + stringResource(if (step.pulse) R.string.unified_pulse_on else R.string.unified_pulse_off))
                FlowRow {
                    TextButton(onClick = { editing = i }) { Text(stringResource(R.string.unified_edit)) }
                    fun move(to: Int) = setSteps(steps.toMutableList().apply { add(to, removeAt(i)) })
                    if (i > 0) TextButton(onClick = { move(i - 1) }) { Text(stringResource(R.string.unified_up)) }
                    if (i < steps.lastIndex) TextButton(onClick = { move(i + 1) }) { Text(stringResource(R.string.unified_down)) }
                    TextButton(onClick = { setSteps(steps.filterIndexed { index, _ -> i != index }) }) { Text(stringResource(R.string.unified_remove)) }
                }
            }
        }
        if (steps.size < 200) {
            OutlinedButton(onClick = { editing = steps.size }) { Text(stringResource(R.string.unified_add_move)) }
            OutlinedButton(onClick = { pick = true }) { Text(stringResource(R.string.unified_add_set)) }
            if (templates.isNotEmpty()) Disclosure(stringResource(R.string.unified_use_template)) {
                templates.forEach { template ->
                    TextButton(enabled = template.items.size + steps.size <= 200, onClick = {
                        val offset = steps.mapNotNull { it.group }.maxOrNull() ?: 0
                        setSteps(steps + template.items.map { item -> item.prescription().copy(group = item.supersetGroup?.plus(offset)) })
                    }) { Text(template.name) }
                }
            }
        }
        BigButton(stringResource(R.string.action_save), onClick = { onSave(Routine(name.trim(), steps, dateList.sorted())) },
            enabled = name.isNotBlank() && valid && steps.isNotEmpty())
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
    }
    if (pick) ExercisePicker(catalogue, onDismiss = { pick = false }, onPick = { exercise ->
        pick = false
        setSteps(steps + RoutineExercise(exercise = exercise.ref, sets = 3))
    }, onCreate = { strength.saveExercise(it) }, createdUtcMs = strength::createdNow)
    editing?.let { index ->
        StepEditor(steps.getOrNull(index) ?: RoutineExercise(sport = "RUNNING"), catalogue, { editing = null }) { step ->
            setSteps(steps.toMutableList().apply { if (index == size) add(step) else set(index, step) })
            editing = null
        }
    }
}

@Composable
private fun StepEditor(initial: RoutineExercise, catalogue: Catalogue, dismiss: () -> Unit, save: (RoutineExercise) -> Unit) {
    var step by remember { mutableStateOf(initial) }
    val exercise = step.exercise?.let { catalogue[it] }
    val loc = locale()
    var draft by remember { mutableStateOf(SetDraft.of(step.values(), loc)) }
    var program by rememberSaveable { mutableStateOf(step.program.orEmpty()) }
    var sets by rememberSaveable { mutableStateOf(step.sets?.toString().orEmpty()) }
    val interval = remember(program, step.sport) {
        val sport = step.sport?.let { if (it == "ROWING") Sport.OTHER else Sport.valueOf(it) }
        val input = if (program.trim().toIntOrNull() != null && sport != null) Activity.sportMovement(sport).code + " " + program.trim() else program
        if (input.isBlank() || input.length > 32000) null else runCatching { IntervalProgram.decode(input).encode() }.getOrNull()
    }
    val valid = if (exercise != null) (sets.toIntOrNull() ?: 0) in 1..1000 && draft.valid(exercise.profile, complete = false)
        else step.sport != null && (program.isBlank() || interval != null)
    AlertDialog(onDismissRequest = dismiss, title = { Text(step.title(catalogue)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RoleSelector(step.role) { step = step.copy(role = it) }
                PulseSwitch(step.pulse) { step = step.copy(pulse = it) }
                if (exercise != null) {
                    OutlinedTextField(sets, { sets = it }, label = { Text(stringResource(R.string.unified_set_count)) })
                    SetFields(draft, exercise, false) { draft = it }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (sport in Sport.entries.map { it.name } + "ROWING") {
                            ChoiceChip(step.sport == sport, { step = step.copy(sport = sport, outdoor = sport != "ROWING" && step.outdoor) },
                                label = { Text(stringResource(if (sport == "ROWING") R.string.unified_row else Format.sportLabel(Sport.valueOf(sport)))) })
                        }
                    }
                    if (step.sport != "ROWING") ToggleRow(stringResource(R.string.env_outdoor_gps), step.outdoor) { step = step.copy(outdoor = it) }
                    OutlinedTextField(program, { program = it.take(32000) }, label = { Text(stringResource(R.string.unified_program)) },
                        placeholder = { Text("1200 · 3x(run 60; walk 30)") })
                }
                OutlinedTextField(step.note.orEmpty(), { step = step.copy(note = it.take(10000).ifBlank { null }) },
                    label = { Text(stringResource(R.string.edit_note)) })
                if (!valid) Muted(stringResource(R.string.unified_invalid))
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = {
            val values = draft.values()
            save(step.copy(program = interval, sets = sets.toIntOrNull(), loadMilli = values.loadMilli,
                reps = values.reps, durationS = values.durationS, distanceM = values.distanceM))
        }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } })
}
