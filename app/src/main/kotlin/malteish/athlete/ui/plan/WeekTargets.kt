package malteish.athlete.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import malteish.athlete.R
import malteish.athlete.plan.TableCsv

/*
 * Weekly targets of a plan week. The format allows any name (docs/formats), so the list offers the common ones and
 * every other name a plan brings along is shown and kept as it is.
 */

/** Names offered for a new target; the second spelling is what earlier versions of this dialog suggested. */
private val TARGETS = linkedMapOf(
    "sessions" to R.string.target_sessions, "runMinutes" to R.string.target_run_minutes,
    "walkMinutes" to R.string.target_walk_minutes, "strengthSessions" to R.string.target_strength,
)
private val OTHER_SPELLINGS = mapOf("run_minutes" to "runMinutes")

/** Targets that can still be added to [present]. */
internal fun offeredTargets(present: Collection<String>): List<String> = present.map { OTHER_SPELLINGS[it] ?: it }.let { have -> TARGETS.keys.filter { it !in have } }

internal fun targetTexts(targets: Map<String, Double>): Map<String, String> = targets.mapValues { TableCsv.number(it.value).orEmpty() }

/** The typed [texts] as numbers, or null if one is not a number. A value left alone keeps its exact stored number. */
internal fun targetValues(texts: Map<String, String>, stored: Map<String, Double>): Map<String, Double>? {
    val unchanged = targetTexts(stored)
    return texts.mapValues { (key, text) -> if (unchanged[key] == text) stored.getValue(key) else decimal(text) ?: return null }
}

@Composable
private fun targetName(key: String): String = TARGETS[OTHER_SPELLINGS[key] ?: key]?.let { stringResource(it) } ?: key

@Composable
fun targetsText(targets: Map<String, Double>): String = targets.entries.map { targetName(it.key) + ": " + TableCsv.number(it.value) }.joinToString()

@Composable
internal fun TargetFields(texts: Map<String, String>, onChange: (Map<String, String>) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.plan_week_targets), style = MaterialTheme.typography.titleSmall)
    texts.forEach { (key, text) ->
        val name = targetName(key)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f)) { PlanTextField(name, text, { onChange(texts + (key to it)) }, number = true, isError = decimal(text) == null) }
            val remove = stringResource(R.string.target_remove, name)
            IconButton(onClick = { onChange(texts - key) }, modifier = Modifier.semantics { contentDescription = remove }) { Text("×", style = MaterialTheme.typography.titleLarge) }
        }
    }
    val offered = offeredTargets(texts.keys)
    if (offered.isNotEmpty()) Box {
        OutlinedButton(onClick = { choosing = true }) { Text(stringResource(R.string.target_add)) }
        DropdownMenu(choosing, onDismissRequest = { choosing = false }) {
            offered.forEach { key ->
                DropdownMenuItem(text = { Text(targetName(key)) }, onClick = { choosing = false; onChange(texts + (key to "")) })
            }
        }
    }
}
