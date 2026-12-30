package malteish.athlete.ui

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import malteish.athlete.plan.Activity
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.TableColumn
import malteish.athlete.plan.TableCsv
import malteish.athlete.plan.counted
import malteish.athlete.recording.Sport
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.strength.requiredFields

/** Both dates belong to the period. Calendar days also work across DST changes and travel. */
internal data class ComparisonPeriod(val from: LocalDate, val to: LocalDate) {
    val days: Int get() = (ChronoUnit.DAYS.between(from, to) + 1).toInt()
    val valid: Boolean get() = from <= to

    companion object {
        fun fourWeeksEnding(end: LocalDate) = ComparisonPeriod(end.minusDays(27), end)
    }
}

internal enum class PeriodGroup { TRAINING, STRENGTH, ENDURANCE }

internal enum class PeriodMetric(val group: PeriodGroup, val unit: String = "count") {
    TRAININGS(PeriodGroup.TRAINING),
    TRAINING_DAYS(PeriodGroup.TRAINING, "days"),
    EXERCISE_TIME(PeriodGroup.TRAINING, "min"),
    WITH_STRENGTH(PeriodGroup.STRENGTH),
    STRENGTH_TIME(PeriodGroup.STRENGTH, "min"),
    WORKING_SETS(PeriodGroup.STRENGTH, "sets"),
    REPETITIONS(PeriodGroup.STRENGTH, "reps"),
    WITH_ENDURANCE(PeriodGroup.ENDURANCE),
    AEROBIC(PeriodGroup.ENDURANCE, "min"),
    RUN(PeriodGroup.ENDURANCE, "min"),
    WALK(PeriodGroup.ENDURANCE, "min"),
    OTHER_CARDIO(PeriodGroup.ENDURANCE, "min"),
    DISTANCE(PeriodGroup.ENDURANCE, "km"),
}

/**
 * A missing observation invalidates its sum, not unrelated metrics. Counts describe logged entries only. An entry the
 * user made without a duration is no failed observation: it stays out of the time sums and only lowers [known].
 */
internal data class PeriodValue(val total: Double?, val known: Int? = null, val expected: Int? = null)

private fun completeSum(observations: List<Double?>, untimed: Int = 0): PeriodValue {
    val values = observations.filterNotNull()
    val complete = values.isNotEmpty() && values.size == observations.size
    return PeriodValue(if (complete) values.sum() else null, values.size, observations.size + untimed)
}

internal class PeriodTotals(val period: ComparisonPeriod, val values: Map<PeriodMetric, PeriodValue>) {
    val empty: Boolean get() = values.getValue(PeriodMetric.TRAININGS).total == 0.0

    fun amount(metric: PeriodMetric, weekly: Boolean): Double? {
        val total = values.getValue(metric).total ?: return null
        return if (weekly) total * 7 / period.days else total
    }
}

/** Input is Activity.build's list of top-level trainings, with corrections and single movement ownership resolved. */
internal fun periodTotals(period: ComparisonPeriod, activities: List<Activity>, catalogue: Catalogue): PeriodTotals {
    require(period.valid)
    val done = activities.filter { it.localDate in period.from..period.to && it.counted }
    val strength = done.filter { it.hasStrength }
    val endurance = done.filter { it.recordings.isNotEmpty() }
    // A mixed workout can contain retrospectively entered sets without any timed strength span.
    // Its movements alone cannot supply either the full exercise time or the strength time.
    val untimedStrength = strength.filter { it.movements.isNotEmpty() && it.timing?.strength == 0L }.mapTo(hashSetOf()) { it.id }
    // Never use the parent's distance sum here. It can already be the sum of only the known sections.
    val recordings = endurance.flatMap { it.recordings }
    val (untimed, timed) = recordings.partition { it.untimed }
    val volumes = timed.map { r -> if (r.finished && r.activeMs != null) r.time else null }
    var sets = 0
    val reps = mutableListOf<Double?>()
    for (a in strength) for (entry in a.workout?.effectiveEntries().orEmpty()) {
        if (entry.exerciseRef in a.types) continue
        val profile = catalogue[entry.exerciseRef]?.profile
        val expectsReps = profile != null && "reps" in requiredFields(profile)
        for (set in entry.sets) {
            if (set.isWorkingSet) sets++
            // Drop parts add repetitions, not working sets. A timed hold does not require a rep count.
            if (set.counts && !set.flags.warmup && (expectsReps || set.values.reps != null)) {
                reps += set.values.reps?.toDouble()
            }
        }
    }
    fun count(n: Int) = PeriodValue(n.toDouble())
    fun Long.minutes() = this / 60_000.0
    return PeriodTotals(period, mapOf(
        PeriodMetric.TRAININGS to count(done.size),
        PeriodMetric.TRAINING_DAYS to count(done.map { it.localDate }.distinct().size),
        // The union of the exercise windows, never strength plus a second copy of the movements.
        PeriodMetric.EXERCISE_TIME to completeSum(done.filterNot { it.untimed }.map { training ->
            val missingStrength = training.workout != null && training.id in untimedStrength
            if (missingStrength || training.movements.any { !it.finished || it.activeMs == null }) null else training.loadDurationMs?.minutes()
        }, done.count { it.untimed }),
        PeriodMetric.WITH_STRENGTH to count(strength.size),
        PeriodMetric.STRENGTH_TIME to completeSum(strength.map { training ->
            if (training.id in untimedStrength) null else training.strengthMs?.minutes()
        }),
        PeriodMetric.WORKING_SETS to if (strength.isEmpty()) PeriodValue(null) else count(sets),
        PeriodMetric.REPETITIONS to completeSum(reps),
        PeriodMetric.WITH_ENDURANCE to count(endurance.size),
        PeriodMetric.AEROBIC to completeSum(volumes.map { it?.aerobicMs?.minutes() }, untimed.size),
        PeriodMetric.RUN to completeSum(volumes.map { it?.runMs?.minutes() }, untimed.count { it.sport == Sport.RUNNING }),
        PeriodMetric.WALK to completeSum(volumes.map { it?.walkMs?.minutes() }, untimed.count { it.sport == Sport.WALKING }),
        PeriodMetric.OTHER_CARDIO to completeSum(volumes.map { it?.let { v -> (v.aerobicMs - v.runMs - v.walkMs).minutes() } },
            untimed.count { it.sport != Sport.RUNNING && it.sport != Sport.WALKING }),
        PeriodMetric.DISTANCE to completeSum(recordings.map { r ->
            r.distanceM?.takeIf { r.finished && it.isFinite() && it >= 0 }?.div(1_000.0)
        }),
    ))
}

internal class PeriodComparison(val a: PeriodTotals, val b: PeriodTotals, val weekly: Boolean) {
    fun difference(metric: PeriodMetric): Double? {
        if (a.empty || b.empty) return null
        val first = a.amount(metric, weekly) ?: return null
        val second = b.amount(metric, weekly) ?: return null
        val difference = first - second
        // Avoid displaying signed zero for e.g. 0.1 km + 0.2 km compared with 0.3 km.
        return if (abs(difference) < 1e-9) 0.0 else difference
    }

    /** The same numbers as the paired bars. No notes, activity IDs or measurement details in the file. */
    fun table() = DataTable(
        view = "period-comparison",
        columns = listOf(
            "metric", "unit", "a_from", "a_to", "a_value", "a_known", "a_expected",
            "b_from", "b_to", "b_value", "b_known", "b_expected", "a_minus_b",
        ).map { TableColumn(it) },
        rows = PeriodMetric.entries.map { metric ->
            fun cells(totals: PeriodTotals): List<String?> {
                val value = totals.values.getValue(metric)
                return listOf(
                    totals.period.from.toString(), totals.period.to.toString(), TableCsv.number(totals.amount(metric, weekly), 6),
                    value.known?.toString(), value.expected?.toString(),
                )
            }
            listOf(metric.name.lowercase(), metric.unit + if (weekly) "/week" else "") +
                cells(a) + cells(b) + TableCsv.number(difference(metric), 6)
        },
        timeBase = "inclusive local start dates of trainings (yyyy-MM-dd)",
        filter = "finished trainings with activity, without activities that do not count as training, corrections applied, mixed trainings counted once in the total, " +
            if (weekly) "per 7 calendar days (total * 7 / days)" else "period totals",
        gaps = "counts are logged entries only. No applicable data or incomplete sums leave values empty. " +
            "Known and expected count inputs to sums (trainings for exercise and strength time, " +
            "rep-based sets including drop parts for repetitions, movements for endurance time and distance). " +
            "Entries made without a duration are expected but not known and do not empty a time sum. " +
            "No difference if either period has no logged trainings.",
    )
}
