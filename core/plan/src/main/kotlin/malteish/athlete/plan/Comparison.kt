package malteish.athlete.plan

/*
 * Planned against done for one session (spec 3.4: "Soll-Ist", neutral wording). The planned side is a target as it
 * was pinned, or the current plan for an open session; the actual side is what was recorded, with corrections
 * applied. Nothing is scored or rated: each line puts the planned and the actual value next to each other.
 */

/** What an endurance workout did: active time per movement ([Step.movement] codes) and the effective distance. */
data class ActualEndurance(
    val activeSeconds: Long,
    val movementSeconds: Map<String, Long>,
    val distanceMeters: Double?,
    /** Only the completed distance intervals, without distance from unrelated warm-up or recovery. */
    val intervalMeters: Map<String, Double> = emptyMap(),
    val timedMovementSeconds: Map<String, Long> = emptyMap(),
)

/** One counted set of a strength workout (withdrawn sets and warm-ups are left out by the caller). */
data class ActualSet(
    val exercise: String,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val distanceMeters: Int? = null,
    /** Load in [loadUnit]; for body-weight exercises the added load. */
    val load: Double? = null,
    val loadUnit: String? = null,
)

data class ActualStrength(val sets: List<ActualSet>)

/** One line of the comparison; values are plain numbers in the stated [unit] so a table and a CSV can show them. */
data class ComparisonLine(
    /** What the line is about: a movement code, an exercise reference, or `total`. */
    val subject: String,
    /** Which quantity: `seconds`, `sets`, `reps`, `durationSeconds`, `distanceMeters`, `load`. */
    val quantity: String,
    val unit: String,
    val planned: Double?,
    val actual: Double?,
)

data class SessionComparison(val lines: List<ComparisonLine>, val extraExercises: List<String>)

object Compare {
    private const val KG_PER_LB = 0.45359237

    /** Planned seconds per movement of [steps], repeat groups multiplied out. */
    fun plannedMovementSeconds(steps: List<Step>): Map<String, Long> = plannedAmounts(steps, Step::durationSeconds)

    fun plannedMovementMeters(steps: List<Step>): Map<String, Long> = plannedAmounts(steps, Step::distanceMeters)

    private fun plannedAmounts(steps: List<Step>, amount: (Step) -> Int?): Map<String, Long> {
        val result = linkedMapOf<String, Long>()
        fun walk(list: List<Step>, factor: Int) {
            for (step in list) when (step.type) {
                StepType.INTERVAL -> {
                    val movement = step.movement ?: "other"
                    val value = amount(step) ?: continue
                    result[movement] = (result[movement] ?: 0) + factor.toLong() * value
                }
                StepType.REPEAT -> walk(step.steps, factor * (step.count ?: 1))
            }
        }
        walk(steps, 1)
        return result
    }

    fun endurance(target: Session, actual: ActualEndurance?): SessionComparison {
        val planned = plannedMovementSeconds(target.steps)
        val distances = plannedMovementMeters(target.steps)
        val movements = (planned.keys + actual?.movementSeconds?.keys.orEmpty()).distinct()
        val lines = movements.map { m ->
            // The activity reports the entire movement, including time spent covering a distance.
            val measured = if (m in distances && m in planned) actual?.timedMovementSeconds?.get(m)?.toDouble()
                else actual?.let { (it.movementSeconds[m] ?: 0).toDouble() }
            ComparisonLine(m, "seconds", "s", planned[m]?.toDouble(), measured)
        }.toMutableList()
        for ((movement, meters) in distances) {
            lines += ComparisonLine(movement, "distanceMeters", "m", meters.toDouble(), actual?.intervalMeters?.get(movement))
        }
        val plannedTotal = planned.values.sum().takeIf { planned.isNotEmpty() && distances.isEmpty() }
        lines += ComparisonLine("total", "seconds", "s", plannedTotal?.toDouble(), actual?.activeSeconds?.toDouble())
        val totalMeters = distances.values.sum().takeIf { distances.isNotEmpty() && planned.isEmpty() }
        if (actual?.distanceMeters != null || totalMeters != null) {
            lines += ComparisonLine("total", "distanceMeters", "m", totalMeters?.toDouble(), actual?.distanceMeters)
        }
        return SessionComparison(lines, emptyList())
    }

    fun strength(target: Session, actual: ActualStrength?): SessionComparison {
        val lines = mutableListOf<ComparisonLine>()
        val done = actual?.sets.orEmpty().groupBy { it.exercise }
        for ((exercise, specs) in target.sets.groupBy { it.exercise }) {
            val sets = done[exercise].orEmpty()
            val counted = actual?.let { sets }
            lines += ComparisonLine(exercise, "sets", "sets", specs.sumOf { it.sets }.toDouble(), counted?.size?.toDouble())
            // Weighted by sets if the exercise is planned more than once, the same way the done side is a mean.
            fun planned(value: (SetSpec) -> Number?): Double? {
                val given = specs.filter { value(it) != null }
                if (given.isEmpty()) return null
                return given.sumOf { value(it)!!.toDouble() * it.sets } / given.sumOf { it.sets }
            }
            fun add(quantity: String, unit: String, planned: Double?, values: List<Number?>) {
                if (planned == null && values.all { it == null }) return
                // Several actual sets: the line shows their mean, the table and export list each set.
                val numbers = values.filterNotNull().map { it.toDouble() }
                lines += ComparisonLine(exercise, quantity, unit, planned, if (actual == null || numbers.isEmpty()) null else numbers.average())
            }
            add("reps", "reps", planned { it.reps }, sets.map { it.reps })
            add("durationSeconds", "s", planned { it.durationSeconds }, sets.map { it.durationSeconds })
            add("distanceMeters", "m", planned { it.distanceMeters }, sets.map { it.distanceMeters })
            // Recorded loads are in kg; a plan may give pounds, which are converted so both sides share one unit.
            fun load(spec: SetSpec) = spec.load?.let { if (it.unit == "lb") Load(it.value * KG_PER_LB, "kg") else it }
            val unit = specs.firstNotNullOfOrNull(::load)?.unit ?: sets.firstNotNullOfOrNull { it.loadUnit }
            if (unit != null) add("load", unit, planned { s -> load(s)?.takeIf { it.unit == unit }?.value }, sets.filter { it.loadUnit == null || it.loadUnit == unit }.map { it.load })
        }
        val planned = target.sets.map { it.exercise }.toSet()
        val extra = done.keys.filter { it !in planned }
        for (exercise in extra) lines += ComparisonLine(exercise, "sets", "sets", null, done.getValue(exercise).size.toDouble())
        return SessionComparison(lines, extra)
    }
}
