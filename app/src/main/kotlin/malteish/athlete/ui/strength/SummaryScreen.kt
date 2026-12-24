package malteish.athlete.ui.strength

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import malteish.athlete.plan.performed
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import malteish.athlete.R
import malteish.athlete.plan.TrainingRow
import malteish.athlete.plan.movement
import malteish.athlete.plan.previousMovement
import malteish.athlete.plan.rows
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.comparison
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.strength.rpe
import malteish.athlete.ui.Format
import malteish.athlete.ui.Muted
import malteish.athlete.ui.TimeEditViewModel
import malteish.athlete.ui.TrainingTimeEditor
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.Tab
import malteish.athlete.ui.dayLabel
import malteish.athlete.ui.movementName
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.tabular

/** What was done, right after "Training beenden". Everything here is optional and stored at once. */
@Composable
fun SummaryScreen(
    id: String, vm: StrengthViewModel, navigator: Navigator, unified: UnifiedViewModel = viewModel(), plan: PlanViewModel = viewModel(),
) {
    fun close() {
        unified.closeSummary(id)
        navigator.selectTab(Tab.START)
    }
    BackHandler { close() }
    val data by vm.data.collectAsStateWithLifecycle()
    val activities by plan.activities.collectAsStateWithLifecycle()
    val d = data
    val all = activities
    if (d == null || all == null) {
        Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp))
        return
    }
    val workout = d.workouts.firstOrNull { it.id == id } ?: run { Muted(stringResource(R.string.strength_workout_gone), Modifier.padding(16.dp)); return }
    val activity = all.firstOrNull { it.workout?.id == id }
    // The end arrives with the next database update.
    if (activity == null || !activity.finished || workout.state != WorkoutState.FINISHED) {
        Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp))
        return
    }
    val log by unified.log.collectAsStateWithLifecycle()
    val timeVm: TimeEditViewModel = viewModel()
    val locked by remember(id) { timeVm.locked(id) }.collectAsStateWithLifecycle(initialValue = false)
    val routines by unified.routines.collectAsStateWithLifecycle()
    var naming by rememberSaveable { mutableStateOf(false) }
    var template by rememberSaveable { mutableStateOf(false) }
    if (naming) SaveAsTemplateDialog(activity, sourceName(workout, d, routines).orEmpty(), log, unified, { naming = false }) { template = true }
    val catalogue = remember(d.exercises) { vm.catalogue(d) }
    val lang = catalogueLanguage()
    val entries = workout.effectiveEntries().associateBy { it.entry.id }
    val moves = activity.movements.associateBy { it.id }
    val rows = activity.rows().filter { row -> row !is TrainingRow.Sets || entries[row.entry]?.sets.orEmpty().any { it.counts } }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(
                    if (activity.timing != null) R.string.summary_exercise_time else R.string.summary_duration,
                    Format.duration(activity.loadDurationMs ?: activity.elapsedMs ?: 0),
                ),
                style = MaterialTheme.typography.headlineSmall.tabular(),
            )
            TrainingTimeEditor(id, strength = true, vm = timeVm)
            if (locked) Muted(stringResource(R.string.time_edit_continue))
            if (rows.isEmpty()) Muted(stringResource(R.string.summary_empty))
            else SectionCard(null) {
                rows.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                    when (row) {
                        is TrainingRow.Sets -> entries[row.entry]?.let { entry ->
                            val exercise = catalogue[entry.exerciseRef]
                            val sets = entry.sets.filter { it.counts }.map { it.values }
                            val last = remember(d, row.entry) { entry.comparison(d.workouts, workout) }?.takeIf { it.sets.isNotEmpty() }
                            SummaryRow(
                                exercise?.name(lang) ?: entry.exerciseRef,
                                pluralStringResource(R.plurals.summary_sets, sets.size, sets.size) +
                                    (exercise?.let { " · " + setsText(sets, it.profile) } ?: ""),
                                exercise?.let { e -> last?.let { dayLabel(it.localDate) + ": " + setsText(it.sets.map { s -> s.values }, e.profile) } },
                            )
                        }
                        is TrainingRow.Moved -> moves[row.session]?.let { move ->
                            val last = remember(all, move) { previousMovement(all, move) }
                            SummaryRow(
                                stringResource(movementName(move.movement.orEmpty())), movementText(move),
                                last?.let { dayLabel(it.localDate) + ": " + movementText(it) },
                                Modifier.clickable(role = Role.Button) { navigator.push(Route.Detail(move.id)) },
                            )
                        }
                        is TrainingRow.Planned -> Unit
                    }
                }
            }
            SectionCard(stringResource(R.string.summary_exertion)) { RpeRow(workout.rpe()) { vm.setRating(id, it) } }
            NoteField(workout.note.orEmpty(), stringResource(R.string.strength_workout_note)) { vm.setWorkoutNote(id, it) }
            TextButton(onClick = { navigator.push(Route.Workout(id)) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.summary_correct))
            }
            if (activity.performed) {
                if (template) Muted(stringResource(R.string.summary_template_saved))
                else TextButton(onClick = { naming = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.strength_save_as_template)) }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(stringResource(R.string.summary_done), onClick = ::close)
                OutlinedButton(
                    onClick = { unified.continueTraining(id) { navigator.training(id) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    enabled = !locked,
                ) { Text(stringResource(R.string.summary_continue)) }
            }
        }
    }
}

@Composable
private fun SummaryRow(name: String, done: String, before: String?, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        Text(done, style = MaterialTheme.typography.bodyLarge.tabular())
        before?.let { Muted(it) }
    }
