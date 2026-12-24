package malteish.athlete.ui.plan

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import malteish.athlete.R
import malteish.athlete.plan.MAX_REPEAT_DEPTH
import malteish.athlete.plan.Step
import malteish.athlete.plan.StepType
import malteish.athlete.recording.Movement
import malteish.athlete.ui.*

@Composable
internal fun PlannedSteps(steps: List<Step>, sessionKey: String, reserved: Set<String>, movement: Movement = Movement.RUN, set: (List<Step>) -> Unit) {
    var edit by rememberSaveable { mutableStateOf(false) }
    val program = remember(steps) { steps.program() }
    if (program != null) ProgramSummary(program)
    if (steps.isNotEmpty()) {
        if (program == null) Text(stringResource(R.string.iv_too_long), color = MaterialTheme.colorScheme.error)
        Text(stepsDescription(steps), style = MaterialTheme.typography.bodyMedium)
    } else Muted(stringResource(R.string.iv_empty))
    OutlinedButton(onClick = { edit = true }) { Text(stringResource(R.string.iv_change)) }
    if (!edit) return

    var draft by rememberSaveable { mutableStateOf(encodeSteps(steps)) }
    val items = remember(draft) { decodeSteps(draft) }
    val preview = remember(items) { items.program() }
    var expert by rememberSaveable { mutableStateOf(false) }
    val taken = (reserved + stepKeys(items) + stepKeys(steps)).toMutableSet()
    IntervalEditorPage(changed = steps != items, valid = preview != null || items.isEmpty(),
        dismiss = { edit = false }, apply = { set(items); edit = false }) {
        if (preview != null) ProgramSummary(preview)
        else if (items.isEmpty()) Muted(stringResource(R.string.iv_empty))
        else Text(stringResource(R.string.iv_too_long), color = MaterialTheme.colorScheme.error)
        StepsGroup(items, 0, sessionKey, taken, movement) { draft = encodeSteps(it) }
        TextButton(onClick = { expert = true }) { Text(stringResource(R.string.iv_expert)) }
        if (expert) ExpertSteps(items, sessionKey, taken, { expert = false }) {
            draft = encodeSteps(it)
            expert = false
        }
    }
}

@Composable
private fun StepsGroup(
    items: List<Step>, level: Int, sessionKey: String, reserved: Set<String>, movement: Movement, assign: (List<Step>) -> Unit,
) {
    items.forEachIndexed { index, item ->
        key(item.key) {
            var menu by rememberSaveable { mutableStateOf(false) }
            var remove by rememberSaveable { mutableStateOf(false) }
            var adjust by rememberSaveable { mutableStateOf(false) }
            val group = item.type == StepType.REPEAT
            val label = if (group) stringResource(R.string.iv_rounds) else stringResource(R.string.iv_current, index + 1)
            fun replace(value: Step) = assign(items.toMutableList().apply { set(index, value) })

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (group) Text(stringResource(R.string.iv_group_title), style = MaterialTheme.typography.titleMedium)
                    else NavigationRow(label, stepsDescription(listOf(item))) {
                        adjust = true
                    }
                }
                Box {
                    val actions = stringResource(R.string.iv_actions, label)
                    IconButton(onClick = { menu = true }, modifier = Modifier.semantics { contentDescription = actions }) {
                        Text("⋮", style = MaterialTheme.typography.headlineSmall)
                    }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.iv_up)) }, enabled = index > 0,
                            onClick = { menu = false; assign(items.shift(index, -1)) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.iv_down)) }, enabled = index < items.lastIndex,
                            onClick = { menu = false; assign(items.shift(index, 1)) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_remove)) }, enabled = level == 0 || items.size > 1,
                            onClick = { menu = false; remove = true })
                    }
                }
            }
            item.note?.let { Muted(it) }
            if (group) SectionCard(null) {
                val duration = remember(item.steps) { item.steps.program()?.takeUnless { it.hasDistance }?.totalMs }
                RoundsEditor(item.count!!, duration) { replace(item.copy(count = it)) }
                StepsGroup(item.steps, level + 1, sessionKey, reserved, movement) { replace(item.copy(steps = it)) }
            }
            if (adjust) EditTimedPart(label, Movement.ofCode(item.movement!!)!!, item.durationSeconds ?: 0,
                planned = true, options = malteish.athlete.ui.StepOptions(item.distanceMeters, item.targetZone, item.paceSecondsPerKm),
                dismiss = { adjust = false }) { motion, time, options ->
                replace(item.copy(movement = motion.code, durationSeconds = time.takeIf { options.distanceMeters == null },
                    distanceMeters = options.distanceMeters, targetZone = options.targetZone, paceSecondsPerKm = options.paceSecondsPerKm))
                adjust = false
            }
            if (remove) AlertDialog(
                onDismissRequest = { remove = false }, title = { Text(stringResource(R.string.iv_remove)) },
                text = { Text(stepsDescription(listOf(item))) },
                confirmButton = { TextButton(onClick = { remove = false; assign(items.filterNot { it.key == item.key }) }) {
                    Text(stringResource(R.string.action_remove))
                } },
                dismissButton = { TextButton(onClick = { remove = false }) { Text(stringResource(R.string.action_cancel)) } },
            )
            HorizontalDivider()
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { assign(items + newStep(sessionKey, reserved.toMutableSet(), false, movement)) }) {
            Text(stringResource(R.string.iv_add))
        }
        if (level < MAX_REPEAT_DEPTH) TextButton(onClick = { assign(items + newStep(sessionKey, reserved.toMutableSet(), true, movement)) }) {
            Text(stringResource(R.string.iv_group))
        }
    }
}

@Composable
private fun ExpertSteps(
    steps: List<Step>, sessionKey: String, reserved: Set<String>, dismiss: () -> Unit, apply: (List<Step>) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(stepsText(steps)) }
    val edited = remember(steps, sessionKey, reserved, text) { stepsFromText(text, steps, sessionKey, reserved.toMutableSet()) }
    val program = remember(edited) { edited?.program() }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.iv_expert)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (steps.isNotEmpty()) {
                    Muted(stringResource(R.string.iv_original))
                    Text(stepsDescription(steps))
                }
                PlanTextField(stringResource(R.string.plan_steps_text), text, { text = it }, singleLine = false, isError = edited == null)
                Muted(stringResource(R.string.plan_steps_hint))
                Muted(stringResource(R.string.iv2_syntax))
                if (edited == null) Text(stringResource(R.string.iv_expert_bad), color = MaterialTheme.colorScheme.error)
                else {
                    if (edited.isEmpty()) Muted(stringResource(R.string.iv_empty))
                    else if (program == null) Text(stringResource(R.string.iv_too_long), color = MaterialTheme.colorScheme.error)
                    else {
                        Text(stringResource(R.string.interval_summary, malteish.athlete.ui.programExtent(program), program.steps.size))
                        Text(stepsDescription(edited))
                    }
                    val kept = stepKeys(edited).toSet()
                    fun removed(parts: List<Step>): List<Step> = parts.flatMap {
                        if (it.key !in kept) listOf(it) else removed(it.steps)
                    }
                    val gone = removed(steps)
                    if (gone.isNotEmpty()) {
                        Text(stringResource(R.string.iv_replace), color = MaterialTheme.colorScheme.error)
                        Text(stepsDescription(gone))
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = edited != null && (edited.isEmpty() || program != null),
            onClick = { edited?.let(apply) }) { Text(stringResource(R.string.iv_plan_confirm)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
