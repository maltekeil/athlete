package malteish.athlete.data

import androidx.room3.withWriteTransaction
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import malteish.athlete.recording.CorrectionField
import malteish.athlete.recording.CorrectionLayer
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.SessionSummaries
import malteish.athlete.recording.Uuid7
import malteish.athlete.strength.WorkoutState

private const val WORKOUT = "time.v1/strength/"
private const val MOVEMENT = "time.v1/endurance/"

fun timeEditKey(id: String, strength: Boolean) = (if (strength) WORKOUT else MOVEMENT) + id

internal const val HAS_TIME_EDIT_SQL = """
    SELECT EXISTS(SELECT 1 FROM setting WHERE `key` = '${WORKOUT}' || :id OR
        `key` IN (SELECT '${MOVEMENT}' || session_id FROM training_part WHERE workout_id = :id))
"""

/**
 * The header contains the effective end, used everywhere, including historical reports.
 * Keep the original and the independently chosen end separate: restoring a parent must
 * never undo a shorter duration explicitly chosen for one of its movements.
 */
internal data class TimeWindow(
    val start: Long,
    val end: Long,
    val original: Long = end,
    val chosen: Long = end,
) {
    val edited get() = chosen != original

    fun under(parentEnd: Long?) = copy(end = parentEnd?.let { chosen.coerceAtMost(it).coerceAtLeast(start) } ?: chosen)
    fun select(value: Long) = copy(end = value, chosen = value)
    fun encode(): String? = if (edited || end != original) "$start:$original:$chosen" else null

    companion object {
        fun read(start: Long, end: Long, stored: String?): TimeWindow {
            if (stored == null) return TimeWindow(start, end)
            // A malformed marker must never be treated as an unedited recording.
            val fields = stored.split(':').map(String::toLong)
            require(fields.size == 3 && fields[0] == start && fields[1] >= start && fields[2] >= end)
            return TimeWindow(start, end, fields[1], fields[2])
        }
    }
}

internal data class PartTime(val id: String, val window: TimeWindow, val pulseOnly: Boolean)

internal enum class TimeProblem { EMPTY, RECORDED, TOO_LONG, FUTURE, AFTER_PARENT, LATER_MOVEMENT }

internal data class TimeEdit(
    val id: String,
    val strength: Boolean,
    val window: TimeWindow,
    val zone: ZoneId,
    val manual: Boolean,
    val owner: String? = null,
    val parentEnd: Long? = null,
    val parts: List<PartTime> = emptyList(),
    val lastSet: Long? = null,
    val lastPulse: Long? = null,
    val otherStart: Long? = null,
) {
    fun overlapsExtension(end: Long) = manual && end > window.end && otherStart != null && otherStart < end

    val lastMovement get() = parts.filterNot { it.pulseOnly }.maxOfOrNull { it.window.end }
    fun problem(value: Long, now: Long): TimeProblem? = when {
        value <= window.start -> TimeProblem.EMPTY
        parentEnd != null && value > parentEnd -> TimeProblem.AFTER_PARENT
        value == window.original -> null
        !manual && value > window.original -> TimeProblem.RECORDED
        manual && value - window.start > ManualSession.MAX_DURATION_MS -> TimeProblem.TOO_LONG
        manual && value > now + ManualSession.FUTURE_TOLERANCE_MS -> TimeProblem.FUTURE
        parts.any { !it.pulseOnly && it.window.start >= value } -> TimeProblem.LATER_MOVEMENT
        else -> null
    }
}

/** An elapsed duration is unambiguous even across a daylight-saving transition. */
internal fun timeFromInput(
    start: Long, zone: ZoneId, hours: String, minutes: String, endDate: String?,
): Long? {
    val h = hours.toIntOrNull()?.takeIf { it in 0..9999 } ?: return null
    val m = minutes.toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    if (endDate == null) return start + (h * 60L + m) * 60_000
    if (h > 23) return null
    val local = runCatching { LocalDate.parse(endDate).atTime(LocalTime.of(h, m)) }.getOrNull() ?: return null
    val offset = zone.rules.getValidOffsets(local).singleOrNull() ?: return null
    return local.toInstant(offset).toEpochMilli()
}

internal class TrainingTimeStore(private val db: AppDatabase) {
    private val sessions = db.sessionDao()
    private val workouts = db.strengthDao()
    private val unified = db.unifiedDao()
    private val settings = db.settingDao()

    private suspend fun readWindow(id: String, strength: Boolean, start: Long, end: Long?) =
        TimeWindow.read(start, requireNotNull(end), settings.get(timeEditKey(id, strength)))

    private suspend fun movement(id: String): SessionEntity {
        val row = requireNotNull(sessions.session(id))
        check(row.state == SessionState.FINISHED.name)
        return row
    }

    private suspend fun workout(id: String): StrengthWorkoutEntity {
        val row = requireNotNull(workouts.workout(id))
        check(row.state == WorkoutState.FINISHED.id)
        return row
    }

    suspend fun load(id: String, strength: Boolean): TimeEdit {
        if (!strength) {
            val row = movement(id)
            val owner = unified.part(id)?.workoutId
            val window = readWindow(id, false, row.startUtcMs, row.endUtcMs)
            val limit = owner?.let {
                val parent = workout(it)
                val parentTime = readWindow(it, true, parent.startUtcMs, parent.endUtcMs)
                // Older recordings can have a slightly later sensor stop than their parent.
                if (parentTime.edited) parentTime.end else maxOf(parentTime.end, window.original)
            }
            return TimeEdit(
                id, false, window, ZoneId.of(row.timeZone), row.manual,
                owner = owner, parentEnd = limit,
                lastPulse = sessions.lastPulse(id, window.end),
                otherStart = if (row.manual && owner == null) unified.nextTrainingStart(id, false, window.end) else null,
            )
        }
        val row = workout(id)
        val window = readWindow(id, true, row.startUtcMs, row.endUtcMs)
        val parts = unified.partsOf(id).sortedBy { it.sessionId }.map { part ->
            val s = movement(part.sessionId)
            PartTime(s.id, readWindow(s.id, false, s.startUtcMs, s.endUtcMs), part.pulseOnly)
        }
        return TimeEdit(
            id, true, window, ZoneId.of(row.timeZone), row.manual, parts = parts,
            lastSet = workouts.lastConfirmed(id),
            otherStart = if (row.manual) unified.nextTrainingStart(id, true, window.end) else null,
            lastPulse = parts.mapNotNull { sessions.lastPulse(it.id, minOf(it.window.end, window.end)) }.maxOrNull(),
        )
    }

    /** Recheck the preview in the same transaction that changes the headers, markers and summaries. */
    suspend fun save(preview: TimeEdit, end: Long) = db.withWriteTransaction {
        check(preview == load(preview.id, preview.strength))
        val now = System.currentTimeMillis()
        require(preview.problem(end, now) == null)
        val next = preview.window.select(end)
        if (preview.strength) {
            workouts.setWorkoutState(preview.id, WorkoutState.FINISHED.id, end)
            remember(preview.id, true, next)
            preview.parts.forEach { part ->
                val updated = part.window.under(end.takeIf { next.edited })
                if (updated != part.window) updateSession(part.id, updated, now)
            }
        } else {
            updateSession(preview.id, next, now)
        }
    }

    private suspend fun remember(id: String, strength: Boolean, window: TimeWindow) {
        val key = timeEditKey(id, strength)
        val value = window.encode()
        if (value == null) sessions.deleteTimeEdit(key) else settings.put(SettingEntity(key, value))
    }

    private suspend fun updateSession(id: String, window: TimeWindow, now: Long) {
        val old = movement(id)
        remember(id, false, window)
        sessions.setState(id, SessionState.FINISHED.name, window.end)
        val fixes = sessions.fixesThrough(id, window.end)
        val cached = sessions.summary(id)
        var corrections = sessions.corrections(id)
        // Keep the only available distance when a historic outdoor recording has lost its GPS rows.
        // SummaryWriter would otherwise skip the entire refresh, including duration and pulse.
        val preserve = CorrectionLayer(corrections.mapNotNull { it.toCorrection() }).distanceToPreserve(
            old.manual, old.outdoor, sessions.locationFixCount(id), cached?.algorithmVersion, cached?.distanceM,
        )
        if (preserve != null) {
            sessions.insertCorrections(listOf(
                SessionCorrectionEntity(Uuid7.generate(now), id, CorrectionField.RECORDED_DISTANCE_M.name, preserve, now, null),
            ))
            corrections = sessions.corrections(id)
        }
        sessions.upsertSummary(
            SessionSummaries.summaryOf(
                old.copy(endUtcMs = window.end), sessions.events(id), sessions.hrThrough(id, window.end), fixes, corrections, now,
            ),
        )
    }
}
