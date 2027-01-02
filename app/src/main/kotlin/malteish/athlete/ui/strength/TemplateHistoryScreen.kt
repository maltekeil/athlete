package malteish.athlete.ui.strength

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.PlanChange
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.plan.TemplateVersion
import malteish.athlete.plan.planChanges
import malteish.athlete.plan.planComparison
import malteish.athlete.plan.reordered
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.TemplateItem
import malteish.athlete.strength.isAddedLoad
import malteish.athlete.strength.values
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Muted
import malteish.athlete.ui.NavigationRow
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.dayLabel
import malteish.athlete.ui.movementTitle
import malteish.athlete.ui.plan.ComparisonTable
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.dateText
import malteish.athlete.ui.plan.stepsDescription

/** Every version of a template, newest first: when it was in use, what changed, and what was trained with it. */
@Composable
fun TemplateHistoryScreen(
    id: String, vm: StrengthViewModel, navigator: Navigator, unified: UnifiedViewModel = viewModel(), plan: PlanViewModel = viewModel(),
) {
    val data by vm.data.collectAsStateWithLifecycle()
    val history by unified.history.collectAsStateWithLifecycle()
    val stored by plan.activities.collectAsStateWithLifecycle()
    val past = history
    val activities = stored
    if (past == null || activities == null || data == null) {
        Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp))
        return
    }
    val catalogue = remember(data?.exercises) { vm.catalogue(data) }
    val versions = remember(past, id) { past.versions(id) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        versions.lastOrNull()?.let { Text(it.routine.name, style = MaterialTheme.typography.headlineSmall) }
        for (version in versions.asReversed()) SectionCard(stringResource(R.string.version_number, version.number)) {
            Muted(period(version))
            versions.getOrNull(version.number - 2)?.let { Changes(it, version, catalogue) }
            Disclosure(stringResource(R.string.version_tasks)) {
                version.routine.exercises.forEach { item ->
                    Text(itemText(item, catalogue))
                    item.note?.let { Muted(stringResource(R.string.target_note, it)) }
                }
            }
            val trainings = remember(past, activities, version.id) { past.trainings(version.id, activities) }
            if (trainings.isEmpty()) Muted(stringResource(R.string.version_untrained))
            else {
                Disclosure(
                    stringResource(R.string.plan_done), summary = pluralStringResource(R.plurals.version_trainings, trainings.size, trainings.size),
                ) { Comparison(version.routine, trainings, catalogue) }
                TrainingRows(trainings.take(5), navigator)
                if (trainings.size > 5) Disclosure(stringResource(R.string.version_more_trainings)) { TrainingRows(trainings.drop(5), navigator) }
            }
        }
    }
}

@Composable
private fun TrainingRows(trainings: List<Activity>, navigator: Navigator) = trainings.forEach { training ->
    NavigationRow(dayLabel(training.localDate), icon = R.drawable.ic_clock) { navigator.push(Route.Workout(training.id)) }
}

/** A finished training against the version it was started with, or that there was none. */
@Composable
internal fun PlanAgainstTraining(activity: Activity, unified: UnifiedViewModel, plan: PlanViewModel, catalogue: Catalogue, navigator: Navigator) {
    val history by unified.history.collectAsStateWithLifecycle()
    val plans by plan.data.collectAsStateWithLifecycle()
    val past = history ?: return
    val target = remember(past, activity) { past.target(activity) }
    if (target == null) {
        // A session of a dated plan is compared on its own page, which the assignment below leads to.
        if (plans?.link(KIND_STRENGTH, activity.id) == null) Muted(stringResource(R.string.training_without_plan))
        return
    }
    val version = target.version
    val number = version?.let { stringResource(R.string.version_number, it.number) } ?: stringResource(R.string.plan_done_unknown)
    Disclosure(stringResource(R.string.plan_done), summary = target.routine.name + " · " + number, icon = R.drawable.ic_plan) {
        Comparison(target.routine, listOf(activity), catalogue)
        if (version != null) NavigationRow(stringResource(R.string.template_past)) { navigator.push(Route.TemplatePast(version.id)) }
    }
}

@Composable
private fun Comparison(target: Routine, trainings: List<Activity>, catalogue: Catalogue) {
    val lang = catalogueLanguage()
    val comparison = remember(target, trainings, catalogue) { planComparison(target, trainings, catalogue) }
    // One line says enough about an exercise that was left out.
    val skipped = comparison.lines.filter { it.quantity == "sets" && it.actual == 0.0 }.map { it.subject }.toSet()
    val lines = comparison.lines.filter { it.subject !in skipped || it.quantity == "sets" || it.quantity == "trainings" }
    ComparisonTable(comparison.copy(lines = lines), { catalogue[it]?.profile?.let(::isAddedLoad) == true }) { key -> catalogue[key]?.name(lang) ?: movementTitle(key) }
}

@Composable
private fun Changes(old: TemplateVersion, new: TemplateVersion, catalogue: Catalogue) {
    val changes = remember(old, new) { planChanges(old.routine, new.routine) }
    Text(stringResource(R.string.version_changes, old.number), style = MaterialTheme.typography.titleSmall)
    if (old.routine.name != new.routine.name) Text(stringResource(R.string.version_renamed, old.routine.name, new.routine.name))
    changes.forEach { ChangeText(it, catalogue) }
    val moved = remember(old, new) { reordered(old.routine, new.routine) }
    if (moved) Text(stringResource(R.string.version_order))
    if (changes.isEmpty() && !moved) Muted(stringResource(R.string.version_same))
}

@Composable
private fun ChangeText(change: PlanChange, catalogue: Catalogue) {
    val before = change.before
    val after = change.after
    when {
        before == null && after != null -> Text(stringResource(R.string.version_new, itemText(after, catalogue)))
        after == null && before != null -> Text(stringResource(R.string.version_out, itemText(before, catalogue)))
        before != null && after != null -> {
            val then = itemTarget(before, catalogue)
            val now = itemTarget(after, catalogue)
            Text(itemName(after, catalogue) + if (then == now) "" else ": $then → $now")
            if (before.note != after.note) Muted(stringResource(R.string.version_note, before.note ?: "–", after.note ?: "–"))
            else if (then == now) Muted(stringResource(R.string.version_other))
        }
    }
}

@Composable
private fun itemName(item: RoutineExercise, catalogue: Catalogue): String =
    item.exercise?.let { catalogue[it]?.name(catalogueLanguage()) ?: it } ?: movementTitle(item.sport.orEmpty())

/** "–" for a movement without a programme: it has an open end. */
@Composable
private fun itemTarget(item: RoutineExercise, catalogue: Catalogue): String {
    val exercise = item.exercise?.let { catalogue[it] }
    return when {
        exercise != null -> targetText(TemplateItem(exercise.ref, sets = requireNotNull(item.sets), values = item.values()), exercise)
        item.exercise != null -> item.sets.toString()
        else -> item.program?.let { text -> programSteps(text)?.let { stepsDescription(it) } ?: text } ?: "–"
    }
}

@Composable
private fun itemText(item: RoutineExercise, catalogue: Catalogue): String {
    val target = itemTarget(item, catalogue)
    return itemName(item, catalogue) + if (target == "–") "" else ": $target"
}

/** The days a version was in use. */
@Composable
internal fun period(version: TemplateVersion): String {
    fun day(ms: Long) = dateText(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate())
    val from = version.fromMs?.let(::day)
    val until = version.untilMs?.let(::day)
    return when {
        from != null && until != null -> if (from == until) from else "$from – $until"
        from != null -> stringResource(R.string.version_since, from)
        until != null -> stringResource(R.string.version_until, until)
        else -> stringResource(R.string.version_start_unknown)
    }
}
