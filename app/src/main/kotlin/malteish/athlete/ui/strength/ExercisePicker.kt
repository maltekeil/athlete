package malteish.athlete.ui.strength

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import malteish.athlete.R
import malteish.athlete.ui.ListControls
import malteish.athlete.ui.ListOrder
import malteish.athlete.ui.nameOrder
import malteish.athlete.ui.searchTerms
import malteish.athlete.strength.Muscle
import malteish.athlete.plan.Activity
import malteish.athlete.plan.MOVEMENTS
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.plan.RecentUse
import malteish.athlete.plan.recentExercises
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.ExerciseCategory
import malteish.athlete.ui.ActivityTypeDialog
import malteish.athlete.ui.AppViewModel
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Format
import malteish.athlete.ui.BIKE_NAME
import malteish.athlete.ui.BIKE_PRESET
import malteish.athlete.ui.Star
import malteish.athlete.ui.quickFavorites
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

internal val exerciseOrders = listOf(ListOrder.AZ, ListOrder.ZA, ListOrder.CATEGORY, ListOrder.MUSCLE)

internal fun Choice.matches(terms: List<String>): Boolean = terms.all { term ->
    name.contains(term, ignoreCase = true) || key.contains(term, ignoreCase = true) ||
        exercise?.names?.values?.any { it.contains(term, ignoreCase = true) } == true
}

internal fun orderedChoices(
    choices: List<Choice>, language: String, order: ListOrder,
    groups: Map<String, String> = emptyMap(), scores: Map<String, Long> = emptyMap(),
): List<Choice> {
    val names = nameOrder<Choice>(language, order) { it.name }
    val comparator = when (order) {
        ListOrder.OLDEST, ListOrder.RARE -> compareBy<Choice> { scores[it.key] }.then(names)
        ListOrder.NEWEST, ListOrder.FREQUENT -> compareByDescending<Choice> { scores[it.key] }.then(names)
        ListOrder.CATEGORY, ListOrder.MUSCLE -> compareBy<Choice> { it.key !in groups }
            .then(nameOrder<Choice>(language, order) { groups[it.key].orEmpty() }).then(names)
        else -> names
    }
    return choices.sortedWith(comparator)
}

@Composable
internal fun choiceGroups(list: List<Choice>, order: ListOrder): Map<String, String> = when (order) {
    ListOrder.CATEGORY -> {
        val labels = ExerciseCategory.entries.associateWith { categoryName(it) }
        list.associate { it.key to labels.getValue(it.exercise?.category ?: ExerciseCategory.ENDURANCE) }
    }
    ListOrder.MUSCLE -> {
        val labels = Muscle.entries.associateWith { muscleName(it) }
        list.mapNotNull { item -> item.exercise?.primaryMuscles?.firstOrNull()?.let { item.key to labels.getValue(it) } }.toMap()
    }
    else -> emptyMap()
}

/** Movements and exercises together, by name; [query] also finds an exercise by its name in the other language. */
internal fun choices(exercises: List<Exercise>, movements: List<Choice>, query: String, language: String): List<Choice> {
    val terms = searchTerms(query)
    return (movements + exercises.map { Choice(it.ref, it.name(language), it) })
        .filter { it.matches(terms) }
        .sortedWith(nameOrder(language, ListOrder.AZ) { it.name })
}

/** A line of the list: a family's head with the number of its [variants], or, below an opened head, one of them. */
internal data class ChoiceRow(val choice: Choice, val variants: Int = 0, val nested: Boolean = false)

/**
 * [choices] with the variants of a family folded under its head. Only the families in [open] show theirs. A variant
 * whose head is not in the list, e.g. because it was filtered out, keeps a line of its own.
 */
internal fun familyRows(choices: List<Choice>, catalogue: Catalogue, open: Collection<String>): List<ChoiceRow> {
    val listed = choices.map { it.key }.toSet()
    fun head(choice: Choice) = choice.exercise?.let { catalogue.family(it.ref) }?.takeIf { it != choice.key && it in listed }
    val variants = choices.filter { head(it) != null }.groupBy { head(it) }
    return choices.filter { head(it) == null }.flatMap { choice ->
        val own = variants[choice.key].orEmpty()
        listOf(ChoiceRow(choice, own.size)) + if (choice.key in open) own.map { ChoiceRow(it, nested = true) } else emptyList()
    }
}

/** One category or, with null, all of them. */
@Composable
internal fun CategoryFilter(selected: ExerciseCategory?, onSelect: (ExerciseCategory?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceChip(selected == null, { onSelect(null) }, { Text(stringResource(R.string.category_all)) })
        ExerciseCategory.entries.forEach { c -> ChoiceChip(selected == c, { onSelect(c) }, { Text(categoryName(c)) }) }
    }
}

/** Opens and closes the variants below a family's head. */
@Composable
internal fun VariantToggle(name: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    val label = stringResource(if (open) R.string.strength_variants_hide else R.string.strength_variants_show, name)
    TextButton(onClick = onToggle, modifier = Modifier.semantics { contentDescription = label }) {
        Text("+$count")
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp).rotate(if (open) -90f else 90f))
    }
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
    accept: (Exercise) -> Boolean = { true }, initialQuery: String = "", movementKeys: List<String> = MOVEMENTS,
) {
    val lang = catalogueLanguage()
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val state = rememberLazyListState()
    var chosenOrder by rememberSaveable { mutableStateOf<ListOrder?>(null) }
    val order = chosenOrder ?: if (recent.isEmpty()) ListOrder.AZ else ListOrder.RECENT
    var category by rememberSaveable { mutableStateOf<ExerciseCategory?>(null) }
    var open by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    val favorites = quickFavorites()
    val movements = if (onMove == null) emptyList() else {
        // An activity that is also an own exercise is logged in sets, so the list keeps that one line.
        movementKeys.map { Choice(it, stringResource(movementName(it))) } +
            (if (favorites.bike == BIKE_PRESET) listOf(Choice(BIKE_PRESET, BIKE_NAME)) else emptyList()) +
            LocalActivityTypes.current.values.filter { catalogue[it.ref] == null }.map { Choice(it.ref, it.name) }
    }
    val filtered = remember(catalogue, movements, query, lang, profile, category) {
        val exercises = catalogue.all.filter { !it.archived &&
            (profile == null || it.profile == profile) && (category == null || it.category == category) && accept(it)
        }
        // Movements are endurance, whatever the user named them.
        choices(exercises, movements.takeIf { category == null || category == ExerciseCategory.ENDURANCE }.orEmpty(), query, lang)
    }
    val groups = choiceGroups(filtered, order)
    val list = remember(filtered, groups, order, lang) {
        if (order == ListOrder.AZ || order == ListOrder.RECENT) filtered else orderedChoices(filtered, lang, order, groups)
    }
    // A search shows every hit at once, so nothing found stays folded away.
    val rows = remember(list, open, query, order) { if (query.isBlank() && groups.isEmpty()) familyRows(list, catalogue, open) else list.map { ChoiceRow(it) } }
    val pinned = favorites.keys.mapNotNull { key -> list.firstOrNull { it.key == key } }
    val latest = if (order != ListOrder.RECENT || query.isNotBlank()) emptyList() else recent.mapNotNull { use ->
        list.firstOrNull { it.key == use.key }?.let { it to use }
    }
    @Composable fun row(choice: Choice, detail: String, line: ChoiceRow? = null) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { choice.exercise?.let(onPick) ?: onMove?.let { favorites.select(choice.key, it) } }
                .heightIn(min = 60.dp).padding(start = if (line?.nested == true) 24.dp else 0.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                painterResource(if (choice.exercise == null) R.drawable.ic_endurance else R.drawable.ic_dumbbell), null,
                Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.weight(1f)) {
                Text(choice.name, style = MaterialTheme.typography.titleMedium)
                Muted(listOfNotNull(groups[choice.key], detail).joinToString(" · "))
            }
            favorites.Star(choice.key, choice.name)
            if (line != null && line.variants > 0) VariantToggle(choice.name, line.variants, choice.key in open) {
                open = if (choice.key in open) open - choice.key else open + choice.key
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
    }
    Column(modifier) {
        ListControls(query, { query = it; state.requestScrollToItem(0) }, order,
            if (recent.isEmpty()) exerciseOrders else listOf(ListOrder.RECENT) + exerciseOrders,
        ) { chosenOrder = it; state.requestScrollToItem(0) }
        CategoryFilter(category) { category = it; state.requestScrollToItem(0) }
        LazyColumn(Modifier.weight(1f), state = state, contentPadding = PaddingValues(vertical = 8.dp)) {
            if (pinned.isNotEmpty()) {
                item { SectionHeading(stringResource(R.string.log_favorites)) }
                items(pinned, key = { "pin:" + it.key }) { choice ->
                    row(choice, choice.exercise?.let { profileName(it.profile) } ?: stringResource(R.string.picker_movement))
                }
            }
            if (latest.isNotEmpty()) {
                item { SectionHeading(stringResource(R.string.picker_recent)) }
                items(latest, key = { "recent:" + it.first.key }) { (choice, use) -> row(choice, use.text(choice.exercise)) }
            }
            if (latest.isNotEmpty() || pinned.isNotEmpty()) item { SectionHeading(stringResource(R.string.picker_all)) }
            items(rows, key = { it.choice.key }) { line ->
                val choice = line.choice
                val exercise = choice.exercise
                row(choice, when {
                    exercise == null -> stringResource(R.string.picker_movement)
                    exercise.custom -> profileName(exercise.profile) + " · " + stringResource(R.string.strength_own_exercise)
                    else -> profileName(exercise.profile)
                }, line)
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
    onMove: ((String) -> Unit)? = null, accept: (Exercise) -> Boolean = { true }, initialQuery: String = "",
    movementKeys: List<String> = MOVEMENTS, title: String? = null,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title ?: stringResource(if (onMove != null) R.string.unified_add else R.string.strength_pick_title),
                        Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                }
                PickerList(catalogue, recent, profile, createdUtcMs, onPick, onMove, onCreate, Modifier.weight(1f), accept, initialQuery, movementKeys)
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
