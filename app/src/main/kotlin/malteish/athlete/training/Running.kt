package malteish.athlete.training

import java.math.BigDecimal
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Base64
import malteish.athlete.plan.Activity
import malteish.athlete.plan.ActivityRef
import malteish.athlete.plan.Session
import malteish.athlete.plan.SessionKind
import malteish.athlete.plan.Step
import malteish.athlete.plan.StepType
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Movement
import malteish.athlete.recording.Sport
import malteish.athlete.recording.Volumes

/** Lower bounds, with independent coverage for each dimension. Never convert time to distance or vice versa. */
internal data class Running(
    val ms: Long = 0,
    val metres: Double = 0.0,
    val missingTime: Boolean = false,
    val missingDistance: Boolean = false,
    val mixedDistance: Boolean = false,
) {
    operator fun plus(other: Running) = Running(
        ms + other.ms, metres + other.metres, missingTime || other.missingTime,
        missingDistance || other.missingDistance, mixedDistance || other.mixedDistance,
    )

    val distance: Double? get() = metres.takeIf { !missingDistance && it > 0 && it.isFinite() }
}

internal data class RunEntry(val date: LocalDate, val amount: Running, val ref: ActivityRef? = null)

/** One comparison per finished training, including one made of several separately recorded movements. */
internal fun Activity.loggedRun(speedOnly: Set<String>): RunEntry? {
    if (!finished) return null
    val parts = recordings.mapNotNull { movement ->
        if (!movement.finished) return@mapNotNull null
        val active = movement.activeMs
        val run = movement.time?.runMs ?: 0L
        if (active == null) {
            val possibleRun = movement.sport == Sport.RUNNING || movement.program?.steps?.any { it.movement == Movement.RUN } == true
            return@mapNotNull if (possibleRun) Running(missingTime = true, missingDistance = true) else null
        }
        if (run <= 0) return@mapNotNull null
        // A single distance spanning several kinds of movement cannot be apportioned by time.
        val mixed = run != active
        val distance = movement.distanceM?.takeIf { !mixed && movement.id !in speedOnly && it.isFinite() && it > 0 }
        Running(run, distance ?: 0.0, missingDistance = distance == null, mixedDistance = mixed)
    }
    return parts.reduceOrNull(Running::plus)?.let { RunEntry(localDate, it, ActivityRef(kind, id)) }
}

private fun runningStep(seconds: Int?, metres: Int?) = Running(
    (seconds ?: 0) * 1000L, metres?.toDouble() ?: 0.0, seconds == null, metres == null,
)

/** Count repeats without unrolling a large plan. Walking steps do not need a distance for a complete running target. */
private fun List<Step>.running(): Running? = mapNotNull { step ->
    when (step.type) {
        StepType.INTERVAL -> if (step.movement == Movement.RUN.code) runningStep(step.durationSeconds, step.distanceMeters) else null
        StepType.REPEAT -> step.steps.running()?.let {
            val n = step.count ?: 1
            it.copy(ms = it.ms * n, metres = it.metres * n)
        }
    }
}.reduceOrNull(Running::plus)

internal fun Session.plannedRun(): RunEntry? {
    if (kind == SessionKind.STRENGTH) return null
    val run = if (steps.isEmpty() && sport == "run") runningStep(null, null) else steps.running()
    return run?.let { RunEntry(LocalDate.parse(localDate), it) }
}

internal fun routineRunning(sport: String?, program: String?): Running? {
    val steps = program?.let { runCatching { IntervalProgram.decode(it) }.getOrNull()?.steps }
    if (steps == null) return if (sport == Sport.RUNNING.name) runningStep(null, null) else null
    return steps.filter { it.movement == Movement.RUN }.map {
        runningStep(if (it.distanceMeters == null) (it.durationMs / 1000).toInt() else null, it.distanceMeters)
    }.reduceOrNull(Running::plus)
}

internal enum class RunMeasure {
    DAYS, MINUTES, KILOMETRES;

    /** Exact storage units are days, whole minutes and metres. Zero is a valid personal limit. */
    fun parse(text: String): Long? {
        val raw = text.trim().replace(',', '.')
        if (!raw.matches(Regex("[0-9]{1,8}(\\.[0-9]{1,3})?"))) return null
        return when (this) {
            DAYS -> raw.toLongOrNull()?.takeIf { it <= 7 }
            MINUTES -> raw.toLongOrNull()?.takeIf { it <= 7 * 24 * 60 }
            KILOMETRES -> raw.toBigDecimal().movePointRight(3).longValueExact()
        }
    }

    fun input(value: Long): String = if (this == KILOMETRES) BigDecimal.valueOf(value, 3).stripTrailingZeros().toPlainString() else value.toString()
}

/** Personal limits always use the local Monday–Sunday volume week, independently of plan-specific weeks. */
internal data class TrainingLimit(
    val id: String, val measure: RunMeasure, val maximum: Long, val start: LocalDate, val end: LocalDate, val source: String,
) {
    init {
        require(id.isNotBlank() && end >= start && source.isNotBlank())
        require(measure.parse(measure.input(maximum)) == maximum)
    }
}

internal data class LimitTotal(val value: Double, val incomplete: Boolean)

internal data class LimitWeek(
    val limit: TrainingLimit, val first: LocalDate, val last: LocalDate,
    val recorded: LimitTotal, val includingPlan: LimitTotal,
) {
    val exceeded: Boolean get() = recorded.value > limit.maximum
    val conflict: Boolean get() = !exceeded && includingPlan.value > limit.maximum
    val planned: Boolean get() = includingPlan != recorded
}

private fun List<RunEntry>.total(measure: RunMeasure): LimitTotal = when (measure) {
    RunMeasure.DAYS -> LimitTotal(distinctBy { it.date }.size.toDouble(), false)
    RunMeasure.MINUTES -> LimitTotal(sumOf { it.amount.ms } / 60_000.0, any { it.amount.missingTime })
    RunMeasure.KILOMETRES -> LimitTotal(sumOf { it.amount.metres }, any { it.amount.missingDistance })
}

internal fun TrainingLimit.forWeek(day: LocalDate, logged: List<RunEntry>, open: List<RunEntry>): LimitWeek? {
    val monday = Volumes.weekStart(day)
    val first = maxOf(start, monday)
    val last = minOf(end, monday.plusDays(6))
    if (first > last) return null
    val actual = logged.filter { it.date in first..last }
    val combined = actual + open.filter { it.date in first..last }
    return LimitWeek(this, first, last, actual.total(measure), combined.total(measure))
}

/** Re-evaluate the log on every correction, late entry and deletion. Expiry doesn't discard older weeks. */
internal fun violations(limits: List<TrainingLimit>, logged: List<RunEntry>): List<LimitWeek> =
    logged.groupBy { Volumes.weekStart(it.date) }.flatMap { (week, runs) ->
        limits.mapNotNull { it.forWeek(week, runs, emptyList())?.takeIf(LimitWeek::exceeded) }
    }.sortedByDescending { it.first }

internal data class RunDifference(val reference: RunEntry, val deltaM: Double, val percent: Double, val aboveTen: Boolean)

/** A confirmation is specific to one 30-day window *and* its contents. No copy of the training log in settings. */
internal class RunWindow(val target: RunEntry, log: List<RunEntry>) {
    val first = target.date.minusDays(30)
    val last = target.date.minusDays(1)
    val previous = log.filter { it.date in first..last }
        .sortedWith(compareBy({ it.date }, { it.ref?.kind }, { it.ref?.id }))
    val days = previous.distinctBy { it.date }.size
    val missing = previous.count { it.amount.distance == null }
    val fingerprint: String by lazy {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(first.toString().toByteArray())
        for (run in previous) {
            val id = run.ref?.id.orEmpty()
            digest.update("|${run.date}|${run.ref?.kind}|${id.length}:$id|${run.amount.distance}".toByteArray())
        }
        Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest())
    }

    fun compare(confirmed: String?, today: LocalDate): RunDifference? {
        val distance = target.amount.distance ?: return null
        if (today < target.date || missing > 0 || previous.isEmpty() || confirmed != fingerprint) return null
        val reference = previous.asReversed().maxBy { it.amount.metres }
        val longest = reference.amount.metres
        val delta = distance - longest
        val aboveTen = BigDecimal.valueOf(distance) > BigDecimal.valueOf(longest) * BigDecimal("1.1")
        return RunDifference(reference, delta, delta / longest * 100, aboveTen)
    }
}
