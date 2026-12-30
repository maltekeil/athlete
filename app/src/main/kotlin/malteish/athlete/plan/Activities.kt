package malteish.athlete.plan

import java.time.LocalDate
import malteish.athlete.data.ActivityType
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingPart
import malteish.athlete.recording.Interval
import malteish.athlete.recording.completedSpans
import malteish.athlete.recording.toTimed
import malteish.athlete.data.EnduranceRow
import malteish.athlete.data.REST_ACTIVITIES
import malteish.athlete.data.StoredCorrection
import malteish.athlete.data.toCorrection
import malteish.athlete.recording.ActiveTime
import malteish.athlete.recording.CorrectionLayer
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.recorded
import malteish.athlete.recording.Movement
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.Sport
import malteish.athlete.recording.Volumes
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.strength.loadDurationMs
import malteish.athlete.strength.loadUnit
import malteish.athlete.strength.rating
import malteish.athlete.strength.rpe

const val KIND_ENDURANCE = "endurance"
const val KIND_STRENGTH = "strength"

/** One logged workout of either kind, with corrections applied, as plan-vs-actual, volumes and the calendar see it. */
data class Activity(
    val id: String,
    val kind: String,
    val localDate: LocalDate,
    val timeZone: String,
    val startUtcMs: Long,
    val finished: Boolean,
    val manual: Boolean,
    val sport: Sport? = null,
    val outdoor: Boolean? = null,
    val program: IntervalProgram? = null,
    val activeMs: Long? = null,
    val elapsedMs: Long? = null,
    val distanceM: Double? = null,
    val avgHr: Double? = null,
    val maxHr: Int? = null,
    val rpe: Int? = null,
    /** When the rating in force was entered (spec 3.9: "Der Zeitpunkt der Erhebung wird gespeichert"). */
    val rpeRatedUtcMs: Long? = null,
    val note: String? = null,
    val workout: Workout? = null,
    val lastRecordedSequence: Long? = null,
    val part: TrainingPart? = null,
    val powerW: String? = null,
    val speedKmh: String? = null,
    val movements: List<Activity> = emptyList(),
    val timing: TrainingTime? = null,
    val rowOrder: List<String> = emptyList(),
    val startKnown: Boolean = workout?.startKnown ?: true,
    /** Reference of an activity the user named; [sport] is then OTHER. */
    val activity: String? = null,
    /** [REST_ACTIVITIES] and every activity the user named, by reference. Sets of an exercise listed here are not strength. */
    val types: Map<String, ActivityType> = emptyMap(),
) {
    val recordings: List<Activity> get() = if (kind == KIND_ENDURANCE) listOf(this) else movements
    val hasStrength: Boolean get() {
        val entries = workout?.effectiveEntries() ?: return false
        val strength = entries.filter { it.exerciseRef !in types }
        if (entries.isNotEmpty() && strength.isEmpty()) return false
        return movements.isEmpty() || strength.any { e -> e.sets.any { it.counts } } || (timing?.strength ?: 0) > 0
    }

    /** Entered without a duration: a full entry that no time sum can include. */
    val untimed: Boolean get() = kind == KIND_ENDURANCE && manual && finished && !startKnown && activeMs == null

    /** False if everything in it is an activity the user does not count as training. */
    val training: Boolean get() {
        if (kind == KIND_ENDURANCE) return types[activity]?.training ?: true
        val parts = workout?.effectiveEntries().orEmpty().map { types[it.exerciseRef]?.training ?: true } + movements.map { it.training }
        return parts.isEmpty() || parts.any { it }
    }
    val strengthMs: Long? get() = if (hasStrength) timing?.strength ?: workout?.loadDurationMs() else null

    /**
     * Duration for the subjective load (spec 3.9): active time of an endurance session (explicit pauses out, rests
     * between steps in); start to end of a finished strength workout (rests between sets in). Null if unknown.
     */
    val loadDurationMs: Long? get() = if (kind == KIND_STRENGTH) timing?.sections ?: workout?.loadDurationMs() else activeMs

    /** Run, walk and aerobic time; null for strength workouts. */
    val time: ActiveTime? get() = when {
        movements.isNotEmpty() -> movements.mapNotNull { it.time }.fold(ActiveTime.ZERO, ActiveTime::plus)
        kind == KIND_ENDURANCE && sport != null -> Volumes.activeTime(sport, program, activeMs ?: 0)
        else -> null
    }

    fun actualEndurance(): ActualEndurance? {
        if (movements.isNotEmpty()) {
            val actual = movements.mapNotNull { it.actualEndurance() }
            val split = actual.flatMap { it.movementSeconds.entries }.groupBy { it.key }.mapValues { (_, rows) -> rows.sumOf { it.value } }
            val intervals = actual.flatMap { it.intervalMeters.entries }.groupBy { it.key }.mapValues { (_, rows) -> rows.sumOf { it.value } }
            val timed = actual.flatMap { it.timedMovementSeconds.entries }.groupBy { it.key }.mapValues { (_, rows) -> rows.sumOf { it.value } }
            return ActualEndurance(actual.sumOf { it.activeSeconds }, split, distanceM, intervals, timed)
        }
        if (kind != KIND_ENDURANCE || sport == null) return null
        val active = activeMs ?: 0
        val seconds = linkedMapOf<String, Long>()
        val withinProgram = program?.movementTotals(active).orEmpty()
        for ((m, ms) in withinProgram) seconds[m.code] = (seconds[m.code] ?: 0) + ms / 1000
        val beyond = if (program == null) active else program.elapsedAfter(active)
        if (beyond > 0) {
            val code = sportMovement(sport).code
            seconds[code] = (seconds[code] ?: 0) + beyond / 1000
        }
        if (program?.hasDistance != true) return ActualEndurance(active / 1000, seconds, distanceM)
        val intervals = program.steps.filter { it.endMs <= active && it.observation?.measuredM != null }
            .groupBy { it.movement.code }.mapValues { (_, steps) -> steps.sumOf { it.observation?.measuredM ?: 0.0 } }
        val timed = program.movementTotals(active, timedOnly = true).map { (m, ms) -> m.code to ms / 1000 }.toMap()
        return ActualEndurance(active / 1000, seconds, distanceM, intervals, timed)
    }

    fun actualStrength(catalogue: Catalogue): ActualStrength? {
        val w = workout ?: return null
        return ActualStrength(
            w.effectiveEntries().flatMap { e ->
                val profile = catalogue[e.exerciseRef]?.profile
                val unit = profile?.let(::loadUnit)
                e.sets.filter { it.isWorkingSet }.map { s ->
                    ActualSet(e.exerciseRef, s.values.reps, s.values.durationS, s.values.distanceM, s.values.loadMilli?.let { it / 1000.0 }, unit)
                }
            },
        )
    }

    companion object {
        fun sportMovement(sport: Sport): Movement = when (sport) {
            Sport.RUNNING -> Movement.RUN
            Sport.WALKING -> Movement.WALK
            Sport.CYCLING -> Movement.BIKE
            Sport.INLINE_SKATING, Sport.OTHER -> Movement.OTHER
        }

        /** Endurance sessions (not the one still recording) and strength workouts, oldest first. */
        fun build(endurance: List<EnduranceRow>, corrections: List<StoredCorrection>, strength: StrengthData?, log: TrainingLog = TrainingLog()): List<Activity> {
            val types = (REST_ACTIVITIES + log.types).associateBy { it.ref }
            val owners = log.parts.associateBy { it.sessionId }
            val spans = log.spans.groupBy { it.workoutId }
            val events = log.events.groupBy { it.sessionId }
            val captured = endurance.filter { owners[it.id]?.pulseOnly == false }.groupBy { owners.getValue(it.id).workoutId }
            val layers = corrections.groupBy { it.row.sessionId }.mapValues { (_, rows) -> CorrectionLayer(rows.mapNotNull { it.toCorrection() }) }
            val e = endurance.filter { it.state == SessionState.FINISHED.name || it.state == SessionState.INTERRUPTED.name }.mapNotNull { r ->
                val owner = owners[r.id]
                if (owner?.pulseOnly == true) return@mapNotNull null
                val sport = runCatching { Sport.valueOf(r.sport) }.getOrNull() ?: return@mapNotNull null
                val layer = layers[r.id] ?: CorrectionLayer(emptyList())
                val speed = layer.active(malteish.athlete.recording.CorrectionField.SPEED_KMH)?.value
                val distance = layer.movementDistanceM(r.distanceM, r.activeMs)
                Activity(
                    speedKmh = speed, powerW = layer.active(malteish.athlete.recording.CorrectionField.POWER_W)?.value,
                    id = r.id, kind = KIND_ENDURANCE, part = owner, localDate = LocalDate.parse(r.localDate), timeZone = r.timeZone, startUtcMs = r.startUtcMs,
                    finished = r.state == SessionState.FINISHED.name, manual = r.manual, sport = sport, outdoor = r.outdoor,
                    program = r.program?.let { runCatching { IntervalProgram.decode(it).recorded(events[r.id].orEmpty(), r.endUtcMs) }.getOrNull() },
                    activeMs = r.activeMs ?: if (r.manual && r.endUtcMs != null) r.endUtcMs - r.startUtcMs else null,
                    elapsedMs = r.elapsedMs, distanceM = distance, avgHr = r.avgHr, maxHr = r.maxHr,
                    lastRecordedSequence = r.lastSeq, startKnown = r.startKnown, activity = r.activity, types = types,
                    rpe = layer.rpe(), rpeRatedUtcMs = layer.active(malteish.athlete.recording.CorrectionField.RPE)?.createdUtcMs, note = layer.note(),
                )
            }
            val children = e.filter { it.part != null }.groupBy { it.part!!.workoutId }
            val s = strength?.workouts.orEmpty().map { w ->
                val date = LocalDate.parse(w.localDate)
                val moves = children[w.id].orEmpty().sortedBy { it.startUtcMs }.map { it.copy(localDate = date) }
                val windows = spans[w.id].orEmpty()
                val timing = w.endUtcMs?.takeIf { windows.isNotEmpty() || moves.isNotEmpty() }?.let { end ->
                    val recorded = captured[w.id].orEmpty()
                    val active = recorded.flatMap { row ->
                        completedSpans(events[row.id].orEmpty().mapNotNull { it.toTimed() }, row.startUtcMs, row.endUtcMs, row.manual)
                            .map { it.interval }
                    }
                    TrainingTime.calculate(w.startUtcMs, end, windows, active, recorded.mapNotNull { row ->
                        row.endUtcMs?.let { Interval(row.startUtcMs, it) }
                    })
                }
                Activity(
                    id = w.id, kind = KIND_STRENGTH, localDate = LocalDate.parse(w.localDate), timeZone = w.timeZone, startUtcMs = w.startUtcMs,
                    finished = w.state == WorkoutState.FINISHED, manual = w.manual,
                    movements = moves, timing = timing, rowOrder = log.orders[w.id].orEmpty(),
                    activeMs = moves.mapNotNull { it.activeMs }.takeIf { it.isNotEmpty() }?.sum(),
                    distanceM = moves.mapNotNull { it.distanceM }.takeIf { it.isNotEmpty() }?.sum(),
                    elapsedMs = w.endUtcMs?.let { it - w.startUtcMs }, note = w.note, workout = w,
                    rpe = w.rpe(), rpeRatedUtcMs = w.rating()?.createdUtcMs, types = types,
                )
            }
            return (e.filter { it.part == null } + s).sortedBy { it.startUtcMs }
        }
    }
}

/** Interval program of a planned session's steps, or null if it has none (spec 3.4: start from the plan). */
fun Session.toProgram(): IntervalProgram? {
    fun nodes(steps: List<Step>): List<malteish.athlete.recording.ProgramNode> = steps.mapNotNull { s ->
        when (s.type) {
            StepType.INTERVAL -> malteish.athlete.recording.ProgramNode.Step(
                Movement.ofCode(s.movement ?: "other") ?: Movement.OTHER, s.durationSeconds ?: 0,
                s.distanceMeters, s.targetZone, s.paceSecondsPerKm,
            )
            StepType.REPEAT -> nodes(s.steps).takeIf { it.isNotEmpty() }?.let { malteish.athlete.recording.ProgramNode.Repeat(s.count ?: 1, it) }
        }
    }
    val list = nodes(steps)
    return if (list.isEmpty()) null else runCatching { IntervalProgram(list) }.getOrNull()
}

/** The recording sport for a planned session's sport. */
fun Session.recordingSport(): Sport = when (sport) {
    "run" -> Sport.RUNNING
    "walk", "hike" -> Sport.WALKING
    "bike" -> Sport.CYCLING
    else -> steps.firstOrNull()?.let { if (it.movement == "run") Sport.RUNNING else null } ?: Sport.OTHER
}

/** A strength template for a planned session's set specifications; values start from the plan (spec 3.4). */
fun Session.toTemplate(id: String, nowUtcMs: Long): malteish.athlete.strength.Template = malteish.athlete.strength.Template(
    id = id, name = title, createdUtcMs = nowUtcMs,
    items = sets.map { spec ->
        malteish.athlete.strength.TemplateItem(
            exerciseRef = spec.exercise, sets = spec.sets, note = spec.note,
            values = malteish.athlete.strength.SetValues(
                loadMilli = spec.load?.let { l -> if (l.unit == "lb") malteish.athlete.strength.poundsToGrams(java.math.BigDecimal.valueOf(l.value)) else Math.round(l.value * 1000) },
                reps = spec.reps, durationS = spec.durationSeconds, distanceM = spec.distanceMeters,
            ),
        )
    },
)
