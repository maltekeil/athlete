package malteish.athlete.ui.health

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.Muted
import malteish.athlete.ui.plan.DateField
import malteish.athlete.ui.plan.PlanTextField
import malteish.waistline.Nutrients

@Composable
internal fun TargetEditor(
    vm: HealthViewModel, key: String, date: LocalDate, targets: Targets, unit: String, kcal: Boolean, area: Area,
) {
    val current = targets.on(date)
    val locale = LocalConfiguration.current.locales[0]
    val display = displayUnit(unit, kcal)
    Disclosure(stringResource(R.string.hc_target), summary = current?.let { amount(it.value, unit, kcal, locale) }) {
        var text by rememberSaveable(key, current, date, display) {
            mutableStateOf(current?.value?.let { displayValue(it, unit, kcal).toBigDecimal().stripTrailingZeros().toPlainString() }.orEmpty())
        }
        var end by rememberSaveable(key, current, date) { mutableStateOf(current?.through.orEmpty()) }
        val through = end.trim().ifEmpty { null }
        val entered = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 &&
            it <= 1e9 && (area != Area.FAT || it <= 100) && (area != Area.WEIGHT || it > 0) }
        val value = entered?.let { if (display != unit) it * Nutrients.KJ_PER_KCAL else it }
        val target = value?.let { runCatching { MetricTarget(date.toString(), it, through) }.getOrNull() }
        Muted(stringResource(R.string.hc_target_start, date.label(locale)))
        PlanTextField(stringResource(R.string.hc_target_value, display), text, { text = it.take(24) },
            number = true, isError = text.isNotEmpty() && entered == null)
        DateField(stringResource(R.string.hc_target_end), end, { end = it }, optional = true)
        if (through != null && entered != null && target == null) Muted(stringResource(R.string.hc_target_invalid))
        FlowRow {
            Button(onClick = { target?.let { vm.saveTarget(key, targets, it) } }, enabled = target != null && target != current) {
                Text(stringResource(R.string.action_save))
            }
            if (current != null) TextButton(onClick = { vm.saveTarget(key, targets, MetricTarget(date.toString(), null)) }) {
                Text(stringResource(R.string.hc_target_stop))
            }
        }
        targets.entries.asReversed().take(6).forEach {
            Muted(listOfNotNull(it.start, it.through, amount(it.value, unit, kcal, locale)).joinToString(" · "))
        }
    }
}

@Composable
internal fun WeightSuggestion(date: String, start: Long, vm: HealthViewModel = viewModel(), apply: (Long) -> Unit) {
    val reading by produceState<Reading?>(null, date, start) {
        value = try {
            vm.priorWeight(LocalDate.parse(date), start)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val weight = reading ?: return
    val time = weight.instant ?: return
    val grams = (weight.value * 1000).roundToLong().takeIf { it in 1..1_000_000 } ?: return
    val loc = LocalConfiguration.current.locales[0]
    val label = malteish.athlete.ui.strength.decimal(grams, loc)
    OutlinedButton(onClick = { apply(grams) }) {
        Text(stringResource(R.string.hc_weight_apply, label, Format.dateTime(time.toEpochMilli(), weight.zone)))
    }
}
