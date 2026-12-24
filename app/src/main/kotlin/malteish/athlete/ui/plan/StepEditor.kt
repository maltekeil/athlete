package malteish.athlete.ui.plan

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import malteish.athlete.plan.MAX_REPEAT_DEPTH
import malteish.athlete.plan.PlanEdits
import malteish.athlete.plan.Step
import malteish.athlete.plan.StepType
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Movement
import malteish.athlete.recording.ProgramNode

// A plan may contain more than 2,000 expanded steps. Keep the tree even if playback is unavailable.
private val stepList = ListSerializer(Step.serializer())
internal fun encodeSteps(steps: List<Step>): String = Json.encodeToString(stepList, steps)
internal fun decodeSteps(text: String): List<Step> = Json.decodeFromString(stepList, text)
fun stepsText(steps: List<Step>): String = steps.joinToString("; ") { step ->
    when (step.type) {
        StepType.INTERVAL -> step.intervalNode().encode()
        StepType.REPEAT -> "${step.count}x(${stepsText(step.steps)})"
    }
}

internal fun List<Step>.program(): IntervalProgram? = if (isEmpty()) null else runCatching {
    IntervalProgram(map(Step::node))
}.getOrNull()

private fun Step.intervalNode() = ProgramNode.Step(
    requireNotNull(Movement.ofCode(requireNotNull(movement))), durationSeconds ?: 0, distanceMeters, targetZone, paceSecondsPerKm,
)

private fun Step.node(): ProgramNode = when (type) {
    StepType.INTERVAL -> intervalNode()
    StepType.REPEAT -> ProgramNode.Repeat(requireNotNull(count), steps.map(Step::node))
}

fun stepKeys(steps: List<Step>): List<String> = steps.flatMap { listOf(it.key) + stepKeys(it.steps) }

internal fun List<Step>.shift(from: Int, by: Int): List<Step> {
    require(from in indices && from + by in indices)
    return toMutableList().apply { add(from + by, removeAt(from)) }
}

internal fun newStep(key: String, taken: MutableSet<String>, group: Boolean, movement: Movement = Movement.RUN): Step {
    fun fresh() = PlanEdits.uniqueKey("$key-step", taken).also { taken += it }
    fun part(movement: Movement, seconds: Int) = Step(fresh(), StepType.INTERVAL, movement.code, seconds)
    return if (!group) part(movement, 60) else Step(fresh(), StepType.REPEAT, count = 2,
        steps = if (movement in setOf(Movement.RUN, Movement.WALK)) listOf(part(Movement.RUN, 60), part(Movement.WALK, 90))
        else listOf(part(movement, 60), part(movement, 90)))
}

private fun ProgramNode.shape(): String = when (this) {
    is ProgramNode.Step -> movement.code
    is ProgramNode.Repeat -> steps.joinToString(",", "(", ")") { it.shape() }
}

/**
 * Expert text has no identities. Match exact subtrees first, then unambiguous duration/count edits.
 * Never move a note to a different movement by position. The preview names unmatched old sections.
 */
fun stepsFromText(text: String, old: List<Step>, sessionKey: String, taken: MutableSet<String>): List<Step>? {
    if (text.isBlank()) return emptyList()
    var depth = 0
    for (c in text) {
        if (c == '(' && ++depth > MAX_REPEAT_DEPTH) return null
        if (c == ')' && --depth < 0) return null
    }
    if (depth != 0) return null
    if (text.trim() == stepsText(old)) return old
    val program = runCatching { IntervalProgram.decode(text.trim()) }.getOrNull() ?: return null
    taken += stepKeys(old)
    fun fresh() = PlanEdits.uniqueKey("$sessionKey-step", taken).also { taken += it }
    fun convert(nodes: List<ProgramNode>, previous: List<Step>): List<Step> {
        val existing = previous.map(Step::node)
        val same = existing.indices.groupBy { existing[it] }.mapValues { ArrayDeque(it.value) }
        val mapped = Array<Int?>(nodes.size) { i -> same[nodes[i]]?.removeFirstOrNull() }
        val used = mapped.filterNotNull().toSet()
        val free = existing.indices.filterNot { it in used }.groupBy { existing[it].shape() }
        val additions = nodes.indices.filter { mapped[it] == null }.groupBy { nodes[it].shape() }
        for ((key, indices) in additions) {
            if (indices.size == 1) mapped[indices.single()] = free[key]?.singleOrNull()
        }
        return nodes.mapIndexed { i, node ->
            val prior = mapped[i]?.let(previous::get)
            if (prior != null && prior.node() == node) return@mapIndexed prior
            when (node) {
                is ProgramNode.Step -> Step(prior?.key ?: fresh(), StepType.INTERVAL, node.movement.code,
                    node.durationSeconds.takeIf { node.distanceMeters == null }, note = prior?.note,
                    distanceMeters = node.distanceMeters, targetZone = node.targetZone, paceSecondsPerKm = node.paceSecondsPerKm)
                is ProgramNode.Repeat -> Step(prior?.key ?: fresh(), StepType.REPEAT, count = node.count,
                    note = prior?.note, steps = convert(node.steps, prior?.steps.orEmpty()))
            }
        }
    }
    return convert(program.nodes, old)
}
