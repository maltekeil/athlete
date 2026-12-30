package malteish.athlete.data

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import malteish.athlete.recording.CorrectionField
import malteish.athlete.recording.CorrectionLayer

/**
 * A correction row with its SQLite rowid, the order corrections were stored in. Rows are only ever appended, and
 * a backup dumps and restores them in rowid order, so the order survives a restore without a column of its own.
 */
data class StoredCorrection(
    @Embedded val row: SessionCorrectionEntity,
    val seq: Long,
)

data class SessionListRow(
    val id: String,
    val sport: String,
    val outdoor: Boolean,
    val state: String,
    val startUtcMs: Long,
    val timeZone: String,
    val activeMs: Long?,
    val distanceM: Double?,
    val avgHr: Double?,
    val manual: Boolean = false,
    val untimedDate: String? = null,
    /** [ActivityType.ref], or null for a built-in sport. */
    val activity: String? = null,
)

/** Kept as a constant so the query can be tested against the exported schema without Room. */
const val STALE_SUMMARIES_SQL = """
    SELECT s.id FROM session s LEFT JOIN session_summary m ON m.session_id = s.id
    WHERE s.state = :finishedState AND (m.session_id IS NULL OR m.algorithm_version < :version)
    ORDER BY s.start_utc_ms
"""

/**
 * Writes a summary row in one statement, only while the session exists, its duration is still current and
 * its distance corrections are unchanged since they were read: row count and revoked count, since
 * corrections are only appended or revoked. A deletion or a correction that
 * commits between reading and writing therefore makes the write a no-op instead of leaving an orphan or stale row.
 */
const val WRITE_SUMMARY_IF_CURRENT_SQL = """
    INSERT OR REPLACE INTO session_summary
        (session_id, algorithm_version, computed_utc_ms, elapsed_ms, active_ms, distance_m, avg_hr, max_hr, hr_valid_ms)
    SELECT :sessionId, :algorithmVersion, :computedUtcMs, :elapsedMs, :activeMs, :distanceM, :avgHr, :maxHr, :hrValidMs
    WHERE EXISTS (SELECT 1 FROM session WHERE id = :sessionId
                  AND (end_utc_ms IS NULL OR MAX(0, end_utc_ms - start_utc_ms) = :elapsedMs))
      AND (SELECT COUNT(*) FROM session_correction WHERE session_id = :sessionId AND field IN ('DISTANCE_M', 'RECORDED_DISTANCE_M')) = :correctionCount
      AND (SELECT COUNT(revoked_utc_ms) FROM session_correction WHERE session_id = :sessionId AND field IN ('DISTANCE_M', 'RECORDED_DISTANCE_M')) = :revokedCount
"""

/**
 * Marks a cached summary as outdated (version 0), so it is recomputed; used in the transaction of every distance
 * correction. Notes and effort ratings do not enter the summary and do not invalidate it.
 */
const val INVALIDATE_SUMMARY_SQL = "UPDATE session_summary SET algorithm_version = 0 WHERE session_id = :sessionId"

/** As [INVALIDATE_SUMMARY_SQL], only if [correctionId] is a distance correction; used when revoking. */
const val INVALIDATE_SUMMARY_FOR_CORRECTION_SQL = """
    UPDATE session_summary SET algorithm_version = 0
    WHERE session_id = :sessionId
      AND EXISTS (SELECT 1 FROM session_correction WHERE id = :correctionId AND field IN ('DISTANCE_M', 'RECORDED_DISTANCE_M'))
"""

/**
 * The cached distance as lists, the plan and the evaluation export read it: none while the row is invalidated
 * (version 0, being recalculated after a distance correction), so a revoked or replaced distance is never shown.
 */
const val SUMMARY_DISTANCE_SQL = "CASE WHEN m.algorithm_version > 0 THEN m.distance_m END"

/** A kept recorded distance is not a user edit and cannot be revoked. */
const val REVOKE_CORRECTION_SQL =
    "UPDATE session_correction SET revoked_utc_ms = :utcMs WHERE id = :correctionId AND revoked_utc_ms IS NULL AND field != 'RECORDED_DISTANCE_M'"

/** Correction fields a summary depends on. */
val DISTANCE_FIELDS = setOf(CorrectionField.DISTANCE_M.name, CorrectionField.RECORDED_DISTANCE_M.name)

internal const val DELETE_RAW_CHANNEL_SQL =
    "DELETE FROM raw_stream WHERE session_id = :id AND channel = :channel AND file_name = :path AND channel IN ('ecg', 'acc')"

@Dao
interface SessionDao {
    /** A cached distance can be a speed × time fallback, even after the speed has been changed or revoked. */
    @Query("""
        SELECT s.id, (SELECT e.detail FROM session_event e WHERE e.session_id = s.id
            AND e.type = 'MACHINE_SAMPLE' AND e.utc_ms <= s.end_utc_ms ORDER BY e.seq DESC LIMIT 1) AS machine
        FROM session s JOIN (SELECT DISTINCT session_id FROM session_correction WHERE field = 'SPEED_KMH') c
            ON c.session_id = s.id
        WHERE s.state = 'FINISHED' AND NOT EXISTS (SELECT 1 FROM session_correction d
            WHERE d.session_id = s.id AND d.field IN ('DISTANCE_M','RECORDED_DISTANCE_M')
            AND d.value IS NOT NULL AND d.revoked_utc_ms IS NULL)
            AND NOT EXISTS (SELECT 1 FROM location_fix f WHERE f.session_id = s.id AND f.utc_ms <= s.end_utc_ms)
    """)
    fun speedEntriesWithoutDistance(): Flow<List<SpeedEntry>>

    @Insert
    suspend fun insertSession(session: SessionEntity)

    @Insert
    suspend fun insertPlanLink(link: PlanLinkEntity)

    @Query(SESSION_TAKEN_SQL)
    suspend fun planSessionTaken(planId: String, internalId: String, kind: String, activityId: String): Boolean

    /**
     * A new session from the plan and its link, written together. A link to a dated session another workout holds
     * already ([SESSION_TAKEN_SQL]) writes nothing and returns false; a quota takes any number of workouts.
     */
    @Transaction
    suspend fun insertSessionWithLink(session: SessionEntity, link: PlanLinkEntity): Boolean {
        if (link.targetType == LINK_SESSION && planSessionTaken(link.planId, link.sessionInternalId, link.activityKind, link.activityId)) return false
        insertSession(session)
        insertPlanLink(link)
        return true
    }

    @Query("SELECT * FROM session WHERE id = :id")
    suspend fun session(id: String): SessionEntity?

    @Query("SELECT * FROM session WHERE id = :id")
    fun observeSession(id: String): Flow<SessionEntity?>

    @Query("SELECT * FROM session WHERE state IN (:states) ORDER BY start_utc_ms DESC")
    suspend fun sessionsInStates(states: List<String>): List<SessionEntity>

    @Query("SELECT * FROM session WHERE state IN (:states) ORDER BY start_utc_ms DESC")
    fun observeSessionsInStates(states: List<String>): Flow<List<SessionEntity>>

    @Query(
        """
        SELECT s.id AS id, s.sport AS sport, s.outdoor AS outdoor, s.state AS state, s.start_utc_ms AS startUtcMs,
               s.time_zone AS timeZone, s.activity AS activity,
               CASE WHEN s.untimed_duration_ms = 0 THEN NULL ELSE COALESCE(s.untimed_duration_ms, m.active_ms) END AS activeMs, $SUMMARY_DISTANCE_SQL AS distanceM, m.avg_hr AS avgHr,
               s.manual AS manual, CASE WHEN s.untimed_duration_ms IS NOT NULL THEN s.local_date END AS untimedDate
        FROM session s LEFT JOIN session_summary m ON m.session_id = s.id
        ORDER BY s.start_utc_ms DESC
        """,
    )
    fun observeList(): Flow<List<SessionListRow>>

    @Query("""SELECT s.* FROM session s WHERE s.state = 'FINISHED'
        AND NOT EXISTS (SELECT 1 FROM training_part p WHERE p.session_id = s.id AND p.pulse_only = 1)
        AND EXISTS (SELECT 1 FROM hr_sample h WHERE h.session_id = s.id
                    AND h.utc_ms BETWEEN s.start_utc_ms AND s.end_utc_ms AND length(h.rr_1024) > 0)
        ORDER BY s.start_utc_ms DESC""")
    fun observeRrSessions(): Flow<List<SessionEntity>>

    /** MachineSample v1 puts the data source before the first measurement. Ignore truncated tails. */
    @Query("""SELECT s.* FROM session s WHERE s.state = 'FINISHED' AND s.id != :currentId
        AND EXISTS (SELECT 1 FROM session_event e WHERE e.session_id = s.id
                    AND e.type = 'MACHINE_SAMPLE' AND e.detail GLOB '1|TREADMILL|[0-9]*'
                    AND e.utc_ms >= s.start_utc_ms AND e.utc_ms < s.end_utc_ms)
        ORDER BY s.start_utc_ms DESC, s.id""")
    fun observeOtherTreadmillRuns(currentId: String): Flow<List<SessionEntity>>

    @Query("""SELECT * FROM hr_sample WHERE session_id = :id AND utc_ms >= :start AND utc_ms < :end
        ORDER BY seq""")
    suspend fun dfaSamples(id: String, start: Long, end: Long): List<HrSampleEntity>

    @Query("UPDATE session SET state = :state, end_utc_ms = :endUtcMs WHERE id = :id")
    suspend fun setState(id: String, state: String, endUtcMs: Long?)

    @Query("SELECT * FROM session_event WHERE session_id = :id ORDER BY seq")
    suspend fun events(id: String): List<SessionEventEntity>

    /** Without the measurements stored as events, which can be one row per second. */
    @Query("""SELECT * FROM session_event WHERE session_id = :id AND type NOT IN ('MACHINE_SAMPLE', 'PRESSURE_SAMPLE')
        ORDER BY seq""")
    suspend fun stateEvents(id: String): List<SessionEventEntity>

    @Query("SELECT * FROM hr_sample WHERE session_id = :id ORDER BY seq")
    suspend fun hrSamples(id: String): List<HrSampleEntity>

    @Query("SELECT * FROM hr_sample WHERE session_id = :id AND utc_ms <= :end ORDER BY seq")
    suspend fun hrThrough(id: String, end: Long): List<HrSampleEntity>

    /** Original RR packets, including any beyond an edited end. Continue from the last sequence returned. */
    @Query("SELECT * FROM hr_sample WHERE session_id = :id AND seq > :after AND length(rr_1024) > 0 ORDER BY seq LIMIT :pageSize")
    suspend fun rrPackets(id: String, after: Long, pageSize: Int): List<HrSampleEntity>

    @Query("SELECT MAX(utc_ms) FROM hr_sample WHERE session_id = :id AND bpm > 0 AND (contact IS NULL OR contact = 1) AND utc_ms <= :end")
    suspend fun lastPulse(id: String, end: Long): Long?

    @Query("SELECT * FROM location_fix WHERE session_id = :id ORDER BY seq")
    suspend fun locationFixes(id: String): List<LocationFixEntity>

    @Query("SELECT * FROM location_fix WHERE session_id = :id AND utc_ms <= :end ORDER BY seq")
    suspend fun fixesThrough(id: String, end: Long): List<LocationFixEntity>

    @Query("SELECT * FROM raw_stream WHERE session_id = :id ORDER BY channel")
    suspend fun rawStreams(id: String): List<RawStreamEntity>

    @Query(DELETE_RAW_CHANNEL_SQL)
    suspend fun deleteRawChannel(id: String, channel: String, path: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM raw_stream WHERE file_name = :path)")
    suspend fun referencesRawFile(path: String): Boolean

    /** Reject stale confirmations and shared paths. An interrupted write or delete can leave a file without a row. */
    @Transaction
    suspend fun detachRawChannel(id: String, channel: String, path: String) {
        check(session(id)?.state == "FINISHED")
        val row = rawStreams(id).singleOrNull { it.channel == channel }
        if (row != null) check(deleteRawChannel(id, channel, path) == 1)
        check(!referencesRawFile(path))
    }

    @Query("SELECT COUNT(*) FROM hr_sample WHERE session_id = :id")
    suspend fun hrSampleCount(id: String): Long

    @Query("SELECT COUNT(*) FROM location_fix WHERE session_id = :id")
    suspend fun locationFixCount(id: String): Long

    @Query("SELECT * FROM session_summary WHERE session_id = :id")
    suspend fun summary(id: String): SessionSummaryEntity?

    // A cached summary is a complete, replaceable row. Resolve existing keys in SQLite
    // without depending on driver-specific constraint exceptions during a time correction.
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSummary(summary: SessionSummaryEntity)

    /** Sessions in [finishedState] whose summary is missing or older than [version]; see [STALE_SUMMARIES_SQL]. */
    @Query(STALE_SUMMARIES_SQL)
    suspend fun staleFinishedSummaries(finishedState: String, version: Int): List<String>

    /** See [WRITE_SUMMARY_IF_CURRENT_SQL]. */
    @Query(WRITE_SUMMARY_IF_CURRENT_SQL)
    suspend fun writeSummaryIfCurrent(
        sessionId: String,
        algorithmVersion: Int,
        computedUtcMs: Long,
        elapsedMs: Long,
        activeMs: Long,
        distanceM: Double?,
        avgHr: Double?,
        maxHr: Int?,
        hrValidMs: Long,
        correctionCount: Int,
        revokedCount: Int,
    )

    @Query(INVALIDATE_SUMMARY_SQL)
    suspend fun invalidateSummary(sessionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<SessionEventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHr(samples: List<HrSampleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFixes(fixes: List<LocationFixEntity>)

    @Upsert
    suspend fun upsertRawStreams(streams: List<RawStreamEntity>)

    @Query("UPDATE session SET last_seq = MAX(last_seq, :lastSeq), last_persisted_utc_ms = :persistedUtcMs WHERE id = :id")
    suspend fun markPersisted(id: String, lastSeq: Long, persistedUtcMs: Long)

    /** Saves one write-ahead batch in a single transaction (spec 5.2). */
    @Transaction
    suspend fun persistBatch(
        sessionId: String,
        events: List<SessionEventEntity>,
        hr: List<HrSampleEntity>,
        fixes: List<LocationFixEntity>,
        rawStreams: List<RawStreamEntity>,
        lastSeq: Long,
        persistedUtcMs: Long,
    ) {
        if (events.isNotEmpty()) insertEvents(events)
        if (hr.isNotEmpty()) insertHr(hr)
        if (fixes.isNotEmpty()) insertFixes(fixes)
        if (rawStreams.isNotEmpty()) upsertRawStreams(rawStreams)
        markPersisted(sessionId, lastSeq, persistedUtcMs)
    }

    @Query("DELETE FROM session_event WHERE session_id = :id")
    suspend fun deleteEvents(id: String)

    @Query("DELETE FROM hr_sample WHERE session_id = :id")
    suspend fun deleteHr(id: String)

    @Query("DELETE FROM location_fix WHERE session_id = :id")
    suspend fun deleteFixes(id: String)

    @Query("DELETE FROM raw_stream WHERE session_id = :id")
    suspend fun deleteRawStreams(id: String)

    @Query("DELETE FROM session_summary WHERE session_id = :id")
    suspend fun deleteSummary(id: String)

    @Query("DELETE FROM session WHERE id = :id")
    suspend fun deleteSessionRow(id: String)

    @Query("DELETE FROM session_correction WHERE session_id = :id")
    suspend fun deleteCorrections(id: String)

    @Insert
    suspend fun insertCorrections(rows: List<SessionCorrectionEntity>)

    /** In storage order (rowid), which the wall clock cannot change; see [StoredCorrection]. */
    @Query("SELECT *, rowid AS seq FROM session_correction WHERE session_id = :id ORDER BY rowid")
    suspend fun corrections(id: String): List<StoredCorrection>

    @Query("SELECT *, rowid AS seq FROM session_correction WHERE session_id = :id ORDER BY rowid")
    fun observeCorrections(id: String): Flow<List<StoredCorrection>>

    @Query(REVOKE_CORRECTION_SQL)
    suspend fun revokeCorrection(correctionId: String, utcMs: Long): Int

    @Query(INVALIDATE_SUMMARY_FOR_CORRECTION_SQL)
    suspend fun invalidateSummaryForCorrection(sessionId: String, correctionId: String)

    /** Adds corrections; a distance correction invalidates its session's cached summary in the same transaction. */
    @Transaction
    suspend fun insertCorrectionsInvalidating(rows: List<SessionCorrectionEntity>) {
        insertCorrections(rows)
        rows.filter { it.field in DISTANCE_FIELDS }.map { it.sessionId }.distinct().forEach { invalidateSummary(it) }
    }

    /**
     * Adds a distance correction. If the cached summary holds the only copy of the recorded distance (no stored fix;
     * see [CorrectionLayer.distanceToPreserve]), that value is first kept as a
     * [CorrectionField.RECORDED_DISTANCE_M] row, in the same transaction, so revoking the correction restores it.
     */
    @Transaction
    suspend fun insertDistanceCorrection(row: SessionCorrectionEntity, preservedId: String) {
        val id = row.sessionId
        val s = session(id)
        val cached = summary(id)
        val layer = CorrectionLayer(corrections(id).mapNotNull { it.toCorrection() })
        val keep = s?.let { layer.distanceToPreserve(it.manual, it.outdoor, locationFixCount(id), cached?.algorithmVersion, cached?.distanceM) }
        if (keep != null) {
            insertCorrections(listOf(SessionCorrectionEntity(preservedId, id, CorrectionField.RECORDED_DISTANCE_M.name, keep, row.createdUtcMs, null)))
        }
        insertCorrectionsInvalidating(listOf(row))
    }

    /** Revokes a correction of [sessionId]; a distance correction invalidates the cached summary in the same transaction. */
    @Transaction
    suspend fun revokeCorrectionInvalidating(sessionId: String, correctionId: String, utcMs: Long): Int {
        val n = revokeCorrection(correctionId, utcMs)
        if (n > 0) invalidateSummaryForCorrection(sessionId, correctionId)
        return n
    }

    /** Sessions whose time span overlaps [startUtcMs, endUtcMs), for the duplicate hint of a manual entry. */
    @Query(
        """
        SELECT * FROM session
        WHERE untimed_duration_ms IS NULL AND start_utc_ms < :endUtcMs AND COALESCE(end_utc_ms, last_persisted_utc_ms, start_utc_ms) > :startUtcMs
        ORDER BY start_utc_ms
        """,
    )
    suspend fun overlapping(startUtcMs: Long, endUtcMs: Long): List<SessionEntity>

    /** Stores a manual session with its events and entered values in one transaction (spec 3.3). */
    @Transaction
    suspend fun insertManual(session: SessionEntity, events: List<SessionEventEntity>, corrections: List<SessionCorrectionEntity>) {
        insertSession(session)
        if (events.isNotEmpty()) insertEvents(events)
        if (corrections.isNotEmpty()) insertCorrections(corrections)
    }

    @Query("SELECT COUNT(*) FROM session")
    suspend fun sessionCount(): Int

    @Query("SELECT MIN(start_utc_ms) FROM session")
    suspend fun firstStartUtcMs(): Long?

    @Query("SELECT MAX(start_utc_ms) FROM session")
    suspend fun lastStartUtcMs(): Long?

    /** Plan links of an endurance session (spec 3.3: deleting is final, links included). */
    @Query("DELETE FROM plan_link WHERE activity_kind = 'endurance' AND activity_id = :id")
    suspend fun deletePlanLinks(id: String)

    @Query("DELETE FROM setting WHERE `key` = :key")
    suspend fun deleteTimeEdit(key: String)

    /** Removes the session and every row that belongs to it, its plan links too. Raw files are removed by the caller. */
    @Transaction
    suspend fun deleteSession(id: String) {
        deleteTimeEdit(timeEditKey(id, strength = false))
        deleteTimeEdit(trainingExtrasKey(id, strength = false))
        deletePlanLinks(id)
        deleteEvents(id)
        deleteHr(id)
        deleteFixes(id)
        deleteRawStreams(id)
        deleteSummary(id)
        deleteCorrections(id)
        deleteSessionRow(id)
    }
}

@Dao
interface SensorDeviceDao {
    @Query("SELECT * FROM sensor_device ORDER BY remembered_utc_ms DESC LIMIT 1")
    suspend fun remembered(): SensorDeviceEntity?

    @Transaction
    suspend fun remember(device: SensorDeviceEntity) {
        clear()
        insert(device)
    }

    @Insert
    suspend fun insert(device: SensorDeviceEntity)

    @Query("DELETE FROM sensor_device")
    suspend fun clear()
}

@Dao
interface SettingDao {
    @Query("DELETE FROM setting WHERE `key` = :key")
    suspend fun remove(key: String)

    @Query("SELECT value FROM setting WHERE `key` = :key")
    fun observe(key: String): Flow<String?>

    @Transaction
    suspend fun putIfUnchanged(setting: SettingEntity, previous: String?) {
        check(get(setting.key) == previous)
        put(setting)
    }

    @Query("SELECT value FROM setting WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(setting: SettingEntity)
}
