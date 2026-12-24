package malteish.athlete.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.NumberFormat
import java.util.Locale
import malteish.athlete.R
import malteish.athlete.data.TrainingExtras
import malteish.athlete.plan.ActivityRef
import malteish.athlete.plan.KIND_ENDURANCE
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.training.RunEntry
import malteish.athlete.training.RunWindow
import malteish.athlete.training.loggedRun
import malteish.athlete.ui.health.rememberToday
import malteish.athlete.ui.plan.PlanTextField
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.dateText
import malteish.athlete.ui.plan.rememberOffMain
import malteish.athlete.ui.strength.ToggleRow

@Composable
internal fun TrainingContext(id: String, strength: Boolean) = key(id, strength) {
    val vm: TrainingLimitsViewModel = viewModel()
    val enabled by vm.enabled.collectAsStateWithLifecycle()
    Column {
        if (enabled == true) {
            val runs = rememberRunLog()
            val ref = ActivityRef(if (strength) KIND_STRENGTH else KIND_ENDURANCE, id)
            runs?.firstOrNull { it.ref == ref }?.let { RunningComparison(it, runs) }
        }
        val state by remember(id, strength) { vm.extras(id, strength) }.collectAsStateWithLifecycle(initialValue = null)
        state?.let { data ->
            val saved = data.content
            if (saved == null) Muted(stringResource(R.string.tl_unreadable))
            else ExtraDetails(saved) { next, close -> vm.saveExtras(id, strength, saved, next, close) }
        }
    }
}

@Composable
internal fun rememberRunLog(): List<RunEntry>? {
    val vm: TrainingLimitsViewModel = viewModel()
    val plan: PlanViewModel = viewModel()
    val activities by plan.activities.collectAsStateWithLifecycle()
    val estimates by vm.estimates.collectAsStateWithLifecycle()
    val all = activities ?: return null
    val speedOnly = estimates ?: return null
    return key(all, speedOnly) { rememberOffMain { all.mapNotNull { it.loggedRun(speedOnly) } } }
}

@Composable
private fun ExtraDetails(saved: TrainingExtras, onSave: (TrainingExtras, () -> Unit) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val summary = listOfNotNull(
        saved.jumps?.let { stringResource(R.string.tl_jumps_count, it) },
        saved.descentM?.let { stringResource(R.string.tl_descent_count, it) },
        saved.surface,
    ).joinToString(" · ")
    Disclosure(
        stringResource(R.string.tl_extras),
        summary = summary.ifEmpty { stringResource(R.string.tl_extras_hint) },
    ) {
        MetricRow(stringResource(R.string.tl_jumps), saved.jumps?.toString() ?: "–", metric = GlossaryMetric.JUMPS)
        MetricRow(stringResource(R.string.tl_descent), saved.descentM?.let { "$it m" } ?: "–", metric = GlossaryMetric.DESCENT)
        Column(Modifier.fillMaxWidth().metricHelp(GlossaryMetric.SURFACE)) {
            Muted(stringResource(R.string.tl_surface) + " ⓘ")
            Text(saved.surface ?: "–")
        }
        OutlinedButton(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (summary.isEmpty()) R.string.tl_enter else R.string.plan_edit))
        }
    }
    if (editing) {
        var jumps by rememberSaveable { mutableStateOf(saved.jumps?.toString().orEmpty()) }
        var descent by rememberSaveable { mutableStateOf(saved.descentM?.toString().orEmpty()) }
        var surface by rememberSaveable { mutableStateOf(saved.surface.orEmpty()) }
        fun count(text: String) = text.trim().toIntOrNull()?.takeIf { it >= 0 }
        val badJumps = jumps.isNotBlank() && count(jumps) == null
        val badDescent = descent.isNotBlank() && count(descent) == null
        val next = TrainingExtras(count(jumps), count(descent), surface.trim().ifEmpty { null })
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.tl_extras)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Muted(stringResource(R.string.tl_extra_help))
                    PlanTextField(stringResource(R.string.tl_jumps), jumps, { jumps = it }, number = true, isError = badJumps)
                    PlanTextField(stringResource(R.string.tl_descent_m), descent, { descent = it }, number = true, isError = badDescent)
                    PlanTextField(stringResource(R.string.tl_surface), surface, { surface = it.take(100) })
                }
            },
            confirmButton = {
                TextButton(enabled = !badJumps && !badDescent && next != saved, onClick = { onSave(next) { editing = false } }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

internal fun runNumber(locale: Locale, value: Double, digits: Int = 3, signed: Boolean = false): String {
    val number = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = digits }
    return (if (signed && value > 0) "+" else "") + number.format(value)
}

/** A gap is actionable: open the original training to check or enter the running distance. */
@Composable
internal fun LoggedRunRow(run: RunEntry) {
    val locale = LocalConfiguration.current.locales[0]
    val navigator = LocalNavigator.current
    val ref = run.ref ?: return
    val distance = run.amount.distance?.let { runNumber(locale, it / 1000, 4) + " km" }
        ?: stringResource(if (run.amount.mixedDistance) R.string.tl_mixed else R.string.tl_no_distance)
    val title = if (run.amount.missingTime) dateText(run.date) else dateText(run.date) + " · " + Format.duration(run.amount.ms)
    NavigationRow(title, distance) {
        navigator?.push(if (ref.kind == KIND_STRENGTH) Route.Workout(ref.id) else Route.Detail(ref.id))
    }
}

@Composable
internal fun RunningComparison(target: RunEntry, log: List<RunEntry>) {
    val vm: TrainingLimitsViewModel = viewModel()
    val enabled by vm.enabled.collectAsStateWithLifecycle()
    if (enabled == true) {
        key(target.date) { RunningComparisonContent(target, log, vm) }
    }
}

@Composable
private fun RunningComparisonContent(target: RunEntry, log: List<RunEntry>, vm: TrainingLimitsViewModel) {
    val confirmed by remember(target.date) { vm.coverage(target.date) }.collectAsStateWithLifecycle(initialValue = null)
    val today = rememberToday()
    val locale = LocalConfiguration.current.locales[0]
    val window = remember(target, log) { RunWindow(target, log) }
    val difference = window.compare(confirmed, today)
    val text = when {
        target.amount.mixedDistance -> stringResource(R.string.tl_mixed)
        target.amount.distance == null -> stringResource(R.string.tl_no_distance)
        today < target.date -> stringResource(R.string.tl_future)
        window.previous.isEmpty() -> stringResource(R.string.tl_empty)
        window.missing > 0 -> stringResource(R.string.tl_gaps, window.missing)
        confirmed == null -> stringResource(R.string.ux_loading)
        difference == null -> stringResource(R.string.tl_unconfirmed)
        else -> stringResource(
            R.string.tl_difference, runNumber(locale, difference.deltaM / 1000, 4, signed = true),
            // A rounded "+10%" alongside the strict >10% note would be contradictory.
            if (difference.aboveTen && difference.percent < 10.01) ">10"
            else runNumber(locale, difference.percent, 2, signed = true), dateText(difference.reference.date),
        )
    }
    val title = stringResource(if (target.ref == null) R.string.tl_planned_comparison else R.string.tl_comparison)
    Disclosure(title, summary = text) {
        target.amount.distance?.let {
            MetricRow(
                stringResource(if (target.ref == null) R.string.tl_plan_distance else R.string.tl_run_distance),
                runNumber(locale, it / 1000, 4) + " km", metric = GlossaryMetric.RUN_COMPARISON,
            )
        } ?: MetricHelp(GlossaryMetric.RUN_COMPARISON)
        if (difference != null) {
            MetricRow(
                stringResource(R.string.tl_longest), runNumber(locale, difference.reference.amount.metres / 1000, 4) + " km",
                metric = GlossaryMetric.RUN_COMPARISON,
            )
        }
        Text(text, style = MaterialTheme.typography.bodyMedium)
        if (difference?.aboveTen == true) Muted(stringResource(R.string.tl_background))
        Muted(stringResource(R.string.tl_coverage, dateText(window.first), dateText(window.last), window.previous.size, window.days))
        if (window.previous.isNotEmpty()) {
            Disclosure(stringResource(R.string.tl_show_runs)) {
                window.previous.asReversed().forEach { LoggedRunRow(it) }
            }
        }
        if (difference != null) {
            Muted(stringResource(R.string.tl_confirmed))
            TextButton(onClick = { vm.confirm(target.date, null) }) { Text(stringResource(R.string.tl_revoke)) }
        } else if (target.amount.distance != null && window.previous.isNotEmpty() && window.missing == 0 &&
            today >= target.date && confirmed != null
        ) {
            Muted(stringResource(R.string.tl_confirm_help))
            OutlinedButton(onClick = { vm.confirm(target.date, window.fingerprint) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tl_confirm))
            }
        }
        ToggleRow(stringResource(R.string.tl_toggle), true, vm::setEnabled)
        Muted(stringResource(R.string.tl_reactivate))
    }
}
