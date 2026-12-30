package malteish.athlete.ui.strength

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.Collator
import java.util.Locale
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.MOVEMENTS
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.plan.RecentUse
import malteish.athlete.plan.recentExercises
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Exercise
import malteish.athlete.ui.ActivityTypeDialog
import malteish.athlete.ui.AppViewModel
import malteish.athlete.ui.Format
import malteish.athlete.ui.LocalActivityTypes
import malteish.athlete.ui.Muted
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionHeading
import malteish.athlete.ui.dayLabel
import malteish.athlete.ui.movementName
import malteish.athlete.ui.plan.PlanViewModel

/** An exercise of the catalogue or, without [exercise], a movement. */
internal data class Choice(val key: String, val name: String, val exercise: Exercise? = null)

/** Movements and exercises together, by name; [query] also finds an exercise by its name in the other language. */
internal fun choices(exercises: List<Exercise>, movements: List<Choice>, query: String, language: String): List<Choice> {
    val q = query.trim().lowercase()
    val order = Collator.getInstance(Locale.forLanguageTag(language))
    return (movements.filter { it.name.lowercase().contains(q) } + exercises.map { Choice(it.ref, it.name(language), it) })
        .sortedWith { a, b -> order.compare(a.name, b.name) }
}

/** Duration and, if known, distance of a recorded movement. */
@Composable
fun movementText(movement: Activity): String = listOfNotNull(
    movement.activeMs?.let(Format::duration),
    movement.distanceM?.takeIf { it > 0 }?.let { Format.distanceKm(it, locale()) + " km" },
).joinToString(" · ")

@Composable
private fun RecentUse.text(exercise: Exercise?): String = listOfNotNull(
    dayLabel(date),
    movement?.let { movementText(it) } ?: exercise?.let { e -> values?.let { setText(it, e.profile) } },
).filter { it.isNotEmpty() }.joinToString(" · ")

/** One list for everything that can be trained, with the exercises used last on top. */
@Composable
private fun PickerList(
    catalogue: Catalogue, recent: List<RecentUse>, profile: MeasurementProfile?, createdUtcMs: () -> Long,
    onPick: (Exercise) -> Unit, onMove: ((String) -> Unit)?, onCreate: ((Exercise) -> Unit)?, modifier: Modifier = Modifier,
) {
    val lang = catalogueLanguage()
    var query by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    val movements = if (onMove == null) emptyList() else {
        // An activity that is also an own exercise is logged in sets, so the list keeps that one line.
        MOVEMENTS.map { Choice(it, stringResource(movementName(it))) } +
            LocalActivityTypes.current.values.filter { catalogue[it.ref] == null }.map { Choice(it.ref, it.name) }
    }
    val list = remember(catalogue, movements, query, lang, profile) {
        choices(catalogue.search(query, lang).filter { profile == null || it.profile == profile }, movements, query, lang)
    }
    val latest = if (query.isNotBlank()) emptyList() else recent.mapNotNull { use ->
        list.firstOrNull { it.key == use.key }?.let { it to use }
    }
    @Composable fun row(choice: Choice, detail: String) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { choice.exercise?.let(onPick) ?: onMove?.invoke(choice.key) }
                .heightIn(min = 60.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                painterResource(if (choice.exercise == null) R.drawable.ic_endurance else R.drawable.ic_dumbbell), null,
                Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.weight(1f)) {
                Text(choice.name, style = MaterialTheme.typography.titleMedium)
                Muted(detail)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
    }
    Column(modifier) {
        OutlinedTextField(
            query, { query = it }, label = { Text(stringResource(R.string.strength_search)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (latest.isNotEmpty()) {
                item { SectionHeading(stringResource(R.string.picker_recent)) }
                items(latest, key = { "recent:" + it.first.key }) { (choice, use) -> row(choice, use.text(choice.exercise)) }
                item { SectionHeading(stringResource(R.string.picker_all)) }
            }
            items(list, key = { it.key }) { choice ->
                val exercise = choice.exercise
                row(choice, when {
                    exercise == null -> stringResource(R.string.picker_movement)
                    exercise.custom -> profileName(exercise.profile) + " · " + stringResource(R.string.strength_own_exercise)
                    else -> profileName(exercise.profile)
                })
            }
            if (list.isEmpty()) item { Muted(stringResource(R.string.strength_no_match)) }
            if (onCreate != null) item {
                TextButton(onClick = { creating = true }) { Text(stringResource(R.string.strength_create_exercise)) }
            }
            if (onMove != null) item {
                TextButton(onClick = { naming = true }) { Text(stringResource(R.string.activity_new)) }
            }
        }
    }
    if (naming && onMove != null) ActivityTypeDialog(null, onDismiss = { naming = false }, initialName = query) {
        naming = false
        onMove(it)
    }
    if (creating && onCreate != null) {
        ExerciseEditDialog(
            existing = null, catalogue = catalogue, initialName = query, fixedProfile = profile, createdUtcMs = createdUtcMs,
            onDismiss = { creating = false },
            onSave = { e ->
                creating = false
                onCreate(e)
                onPick(e)
            },
        )
    }
}

/**
 * Full-screen picker. [profile] limits the list (changing the exercise of logged sets keeps the profile); movements are
 * offered only with [onMove]. Own exercises can be created here.
 */
@Composable
fun ExercisePicker(
    catalogue: Catalogue, onDismiss: () -> Unit, onPick: (Exercise) -> Unit, onCreate: ((Exercise) -> Unit)?,
    createdUtcMs: () -> Long, profile: MeasurementProfile? = null, recent: List<RecentUse> = emptyList(),
    onMove: ((String) -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(if (onMove != null) R.string.unified_add else R.string.strength_pick_title),
                        Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                }
                PickerList(catalogue, recent, profile, createdUtcMs, onPick, onMove, onCreate, Modifier.weight(1f))
            }
        }
    }
}

/** "Neues Training": the first exercise chosen here starts it. */
@Composable
fun NewTrainingScreen(
    vm: StrengthViewModel, navigator: Navigator, app: AppViewModel = viewModel(), plan: PlanViewModel = viewModel(),
) {
    val data by vm.data.collectAsStateWithLifecycle()
    val activities by plan.activities.collectAsStateWithLifecycle()
    if (data == null) {
        Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp))
        return
    }
    val catalogue = remember(data) { vm.catalogue(data) }
    PickerList(
        catalogue, remember(activities) { recentExercises(activities.orEmpty()) }, null, vm::createdNow,
        onPick = { exercise ->
            if (app.morningLive.value.measurementId == null) vm.start(null, first = exercise.ref) { navigator.training(it) }
        },
        onMove = { navigator.push(Route.Movement(it)) },
        onCreate = { vm.saveExercise(it) },
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
    )
}
