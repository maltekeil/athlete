package malteish.athlete.ui.strength

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import malteish.athlete.ui.searchTerms
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import malteish.athlete.R
import malteish.athlete.ui.ListControls
import malteish.athlete.ui.ListOrder
import malteish.athlete.ui.nameOrder
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.strength.DatedSet
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.personalBests
import malteish.athlete.strength.setsByExercise
import malteish.athlete.strength.skillPaths
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.Muted
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.dayLabel

/** The best of [sets] in the one value that says most about [profile], or null if nothing was measured. Holds name the time with and without added weight. */
@Composable
internal fun bestText(sets: List<DatedSet>, profile: MeasurementProfile): String? {
    val best = personalBests(sets)
    if (profile == MeasurementProfile.BODYWEIGHT_TIME) {
        val free = best.durationByLoad[0]?.let { stringResource(R.string.strength_best_duration) + " " + Format.duration(it.value * 1000) }
        // Without any of these only assisted holds are left, and the highest load is the least help.
        val loaded = best.durationByLoad.entries.lastOrNull { it.key > 0 || free == null }
            ?.let { (load, b) -> setText(SetValues(loadMilli = load, durationS = b.value.toInt()), profile) }
        return listOfNotNull(free, loaded).joinToString(" · ").ifEmpty { null }
    }
    return when {
        // Below zero is assistance, for example by a band: the highest load is the least help.
        profile == MeasurementProfile.BODYWEIGHT_REPS && (best.maxLoad?.value ?: 0L) < 0 -> stringResource(R.string.strength_best_assistance, loadText(-best.maxLoad!!.value, MeasurementProfile.WEIGHT_REPS))
        best.maxLoad?.takeIf { it.value != 0L } != null -> stringResource(R.string.strength_best_load) + " " + loadText(best.maxLoad!!.value, profile)
        best.maxDuration != null -> stringResource(R.string.strength_best_duration) + " " + Format.duration(best.maxDuration!!.value * 1000)
        best.maxDistance != null -> stringResource(R.string.strength_best_distance) + " ${best.maxDistance!!.value} m"
        // The number of attempts is effort, not a result.
        profile == MeasurementProfile.ATTEMPTS_TIME -> null
        else -> best.maxReps?.let { stringResource(R.string.strength_reps_value, it.value.toInt()) }
    }
}

/** An exercise with what was reached in it; [reached] is null as long as nothing was entered. */
@Composable
internal fun StepLine(name: String, reached: String?, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 48.dp).padding(vertical = 6.dp)) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        Text(
            reached ?: stringResource(R.string.strength_not_trained), style = MaterialTheme.typography.bodySmall,
            color = if (reached != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Skills with their steps, the first day of each and the best so far. Paths with entries come first and are open. */
@Composable
fun SkillsScreen(vm: StrengthViewModel, navigator: Navigator) {
    val data by vm.data.collectAsStateWithLifecycle()
    val d = data ?: run { Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp)); return }
    val catalogue = remember(d.exercises) { vm.catalogue(d) }
    val lang = catalogueLanguage()
    val paths = remember(catalogue) { skillPaths(catalogue) }
    val logged = remember(paths, d.workouts) { setsByExercise(d.workouts, paths.flatMap { it.steps }.toSet()) }
    var query by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(ListOrder.STARTED) }
    val visible = remember(paths, logged, lang, query, order) {
        val terms = searchTerms(query)
        val filtered = paths.filter { path ->
            terms.all { term ->
                path.names.values.any { it.contains(term, ignoreCase = true) } ||
                    path.steps.any { ref -> catalogue[ref]?.names?.values?.any { it.contains(term, ignoreCase = true) } == true }
            }
        }
        when (order) {
            ListOrder.STARTED -> filtered.sortedBy { path -> path.steps.none { it in logged } }
            ListOrder.SIZE -> filtered.sortedByDescending { it.steps.size }
            else -> filtered.sortedWith(nameOrder(lang, order) { it.name(lang) })
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { Muted(stringResource(R.string.skills_intro)) }
        item {
            ListControls(query, { query = it }, order, listOf(ListOrder.STARTED, ListOrder.AZ, ListOrder.ZA, ListOrder.SIZE)) { order = it }
        }
        if (visible.isEmpty()) item { Muted(stringResource(R.string.list_order_none)) }
        items(visible, key = { it.id }) { path ->
            val entered = path.steps.count { it in logged }
            Disclosure(path.name(lang), summary = stringResource(R.string.skills_steps, entered, path.steps.size), initiallyExpanded = query.isNotBlank() || entered > 0) {
                path.steps.mapNotNull { catalogue[it] }.forEach { step ->
                    val sets = logged[step.ref]
                    StepLine(step.name(lang), sets?.let {
                        listOfNotNull(stringResource(R.string.skills_first, dayLabel(it.first().localDate)), bestText(it, step.profile)).joinToString(" · ")
                    }) { navigator.push(Route.ExerciseDetail(step.ref)) }
                }
            }
        }
    }
}
