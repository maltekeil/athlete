package malteish.athlete.data

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * A training uses the existing workout header and set log. A session without an owner remains
 * a complete legacy/endurance training. Samples always keep their original session and sequence.
 */
@Entity(tableName = "training_part", indices = [Index("workout_id")])
data class TrainingPart(
    @PrimaryKey @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "workout_id") val workoutId: String,
    @ColumnInfo(name = "pulse_only") val pulseOnly: Boolean,
    val pulse: Boolean,
    val role: String,
    val rowing: Boolean = false,
    val step: Int? = null,
)

/** Entry of the one open span whose exercise is not known yet: the next confirmed set decides it. */
const val PENDING_SET = ""

/** A closed-open interval. A null entry denotes a deliberate training pause, [PENDING_SET] time waiting for a set. */
@Entity(tableName = "training_span", indices = [Index("workout_id")])
data class TrainingSpan(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workout_id") val workoutId: String,
    @ColumnInfo(name = "entry_id") val entryId: String?,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    @ColumnInfo(name = "end_ms") val endMs: Long? = null,
    val pulse: Boolean = false,
    val focus: Boolean = false,
)

/**
 * A version of a reusable programme or its independent, immutable copy pinned to a training. Once trained or replaced,
 * a version is never rewritten (only merging two exercises renames a reference in it): a change is a row of its own.
 */
@Entity(tableName = "training_routine", indices = [Index("workout_id", unique = true)])
data class RoutineRow(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workout_id") val workoutId: String?,
    val content: String,
    /** Pinned copy: the version the training was started from. Null if unknown, and for a repeated training. */
    @ColumnInfo(name = "version_id") val versionId: String? = null,
    /** Version: in use from then on. Null if stored before versions were kept. */
    @ColumnInfo(name = "from_ms") val fromMs: Long? = null,
    /** Version: in the archive since then. Null while it is in use. */
    @ColumnInfo(name = "until_ms") val untilMs: Long? = null,
    /** Archived version: the one that followed, or null if it was only taken out of use. */
    @ColumnInfo(name = "next_id") val nextId: String? = null,
)

val MIGRATION_14_15_SQL = listOf(
    """CREATE TABLE training_part (session_id TEXT NOT NULL PRIMARY KEY, workout_id TEXT NOT NULL,
        pulse_only INTEGER NOT NULL, pulse INTEGER NOT NULL, role TEXT NOT NULL, rowing INTEGER NOT NULL, step INTEGER)""",
    "CREATE INDEX index_training_part_workout_id ON training_part(workout_id)",
    """CREATE TABLE training_span (id TEXT NOT NULL PRIMARY KEY, workout_id TEXT NOT NULL, entry_id TEXT,
        start_ms INTEGER NOT NULL, end_ms INTEGER, pulse INTEGER NOT NULL, focus INTEGER NOT NULL)""",
    "CREATE INDEX index_training_span_workout_id ON training_span(workout_id)",
    "CREATE TABLE training_routine (id TEXT NOT NULL PRIMARY KEY, workout_id TEXT, content TEXT NOT NULL)",
    "CREATE UNIQUE INDEX index_training_routine_workout_id ON training_routine(workout_id)",
)

const val PART_EVENTS = """SELECT e.* FROM session_event e LEFT JOIN training_part p ON p.session_id = e.session_id
    WHERE (p.pulse_only = 0 AND e.type IN ('START','STOP','PAUSE','RESUME','INTERRUPTED','CONTINUE','RECOVERY_START'))
       OR (e.type = 'STEP' AND e.detail LIKE 'meters2|%')
    ORDER BY e.session_id, e.seq"""

data class TrainingLog(
    val parts: List<TrainingPart> = emptyList(),
    val spans: List<TrainingSpan> = emptyList(),
    val events: List<SessionEventEntity> = emptyList(),
    val orders: Map<String, List<String>> = emptyMap(),
    val types: List<ActivityType> = emptyList(),
)

data class FinishedTrainingRef(val id: String, val kind: String, val startUtcMs: Long)

@Dao
interface UnifiedDao {
    @Query(HAS_TIME_EDIT_SQL)
    fun observeTimeEdit(id: String): Flow<Boolean>

    @Query(HAS_TIME_EDIT_SQL)
    suspend fun hasTimeEdit(id: String): Boolean

    @Query("SELECT * FROM training_part WHERE session_id=:id")
    suspend fun part(id: String): TrainingPart?

    @Query("SELECT * FROM training_part WHERE workout_id=:id")
    suspend fun partsOf(id: String): List<TrainingPart>

    @Query("SELECT EXISTS(SELECT 1 FROM training_part p JOIN session s ON p.session_id=s.id WHERE p.workout_id=:id AND s.state != 'FINISHED')")
    suspend fun pending(id: String): Boolean

    @Insert suspend fun insertPart(part: TrainingPart)

    /** Top-level neighbours only. A child or pulse channel is never a separate candidate. */
    @Query("""
        SELECT id, 'strength' AS kind, start_utc_ms AS startUtcMs FROM strength_workout WHERE state='finished'
        UNION ALL
        SELECT id, 'endurance' AS kind, start_utc_ms AS startUtcMs FROM session
        WHERE state='FINISHED' AND id NOT IN (SELECT session_id FROM training_part)
        ORDER BY startUtcMs,kind,id
    """)
    suspend fun finishedRefs(): List<FinishedTrainingRef>

    /** Earliest other training in the interval added by extending a manual entry. */
    @Query("""
        SELECT MIN(otherStart) FROM (
            SELECT start_utc_ms AS otherStart FROM strength_workout
            WHERE start_known = 1 AND end_utc_ms > :end AND (:strength = 0 OR id != :id)
            UNION ALL
            SELECT start_utc_ms FROM session
            WHERE end_utc_ms > :end AND (:strength = 1 OR id != :id)
                AND id NOT IN (SELECT session_id FROM training_part)
        )
    """)
    suspend fun nextTrainingStart(id: String, strength: Boolean, end: Long): Long?

    @Query("SELECT * FROM strength_set WHERE workout_id=:id ORDER BY entry_id,position")
    suspend fun setsOf(id: String): List<StrengthSetEntity>

    @Query("SELECT * FROM strength_correction WHERE workout_id=:id ORDER BY rowid")
    suspend fun correctionsOf(id: String): List<StrengthCorrectionEntity>

    // UPDATE retains rowid, in particular the ordering of corrections and plan links.
    @Update suspend fun updateHeader(row: StrengthWorkoutEntity)
    @Update suspend fun moveEntries(rows: List<StrengthEntryEntity>)
    @Update suspend fun moveSets(rows: List<StrengthSetEntity>)
    @Update suspend fun moveCorrections(rows: List<StrengthCorrectionEntity>)
    @Update suspend fun movePart(row: TrainingPart)

    @Query("UPDATE plan_link SET activity_kind=:newKind, activity_id=:owner WHERE activity_kind=:kind AND activity_id=:id")
    suspend fun moveLinks(kind: String, id: String, newKind: String, owner: String)

    @Query("SELECT EXISTS(SELECT 1 FROM field_test WHERE source_session_id=:id)")
    suspend fun testSource(id: String): Boolean

    @Query("""SELECT * FROM session_event WHERE session_id=:id AND type IN
        ('START','STOP','PAUSE','RESUME','INTERRUPTED','CONTINUE','RECOVERY_START','LAP','STEP','PROGRAM_DONE') ORDER BY seq""")
    suspend fun boundaries(id: String): List<SessionEventEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM session_event WHERE session_id=:id AND type='MACHINE_SAMPLE')")
    suspend fun hasMachineData(id: String): Boolean

    @Update suspend fun shortenRecording(row: SessionEntity)
    @Insert suspend fun insertBoundaries(rows: List<SessionEventEntity>)

    @Query("UPDATE session_event SET session_id=:next WHERE session_id=:id AND (utc_ms>:cut OR (utc_ms=:cut AND seq>=:seq))")
    suspend fun splitEvents(id: String, next: String, cut: Long, seq: Long)

    @Query("UPDATE hr_sample SET session_id=:next WHERE session_id=:id AND (utc_ms>:cut OR (utc_ms=:cut AND seq>=:seq))")
    suspend fun splitPulse(id: String, next: String, cut: Long, seq: Long)

    @Query("UPDATE location_fix SET session_id=:next WHERE session_id=:id AND (utc_ms>:cut OR (utc_ms=:cut AND seq>=:seq))")
    suspend fun splitFixes(id: String, next: String, cut: Long, seq: Long)

    @Query("UPDATE training_part SET pulse=:pulse WHERE session_id=:id")
    suspend fun setPulse(id: String, pulse: Boolean)

    @Query("SELECT * FROM training_span WHERE workout_id=:id AND end_ms IS NULL ORDER BY rowid")
    suspend fun open(id: String): List<TrainingSpan>

    @Query("SELECT * FROM training_span WHERE workout_id=:id ORDER BY rowid")
    suspend fun history(id: String): List<TrainingSpan>

    @Query("DELETE FROM training_span WHERE workout_id=:id AND end_ms IS NULL AND entry_id=''")
    suspend fun dropPending(id: String)

    @Query("UPDATE training_span SET end_ms=MAX(start_ms,:now) WHERE workout_id=:id AND end_ms IS NULL")
    suspend fun endOpen(id: String, now: Long)

    @Query("UPDATE training_span SET end_ms=MAX(start_ms,:now) WHERE workout_id=:id AND end_ms IS NULL AND entry_id IS NULL")
    suspend fun endPauses(id: String, now: Long)

    /** Ends pauses and named exercises. Time after the last set belongs to no exercise and leaves no span. */
    @Transaction
    suspend fun close(id: String, now: Long) {
        dropPending(id)
        endOpen(id, now)
    }

    @Query("UPDATE training_span SET pulse=:pulse WHERE workout_id=:id AND end_ms IS NULL AND entry_id IS NOT NULL")
    suspend fun setOpenPulse(id: String, pulse: Boolean)

    @Query("DELETE FROM training_span WHERE id=:id")
    suspend fun removeSpan(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveSpans(rows: List<TrainingSpan>)

    /** Templates in use and pinned copies, without the archive. */
    @Query("SELECT * FROM training_routine WHERE until_ms IS NULL ORDER BY rowid")
    fun routines(): Flow<List<RoutineRow>>

    /** The same with the archive, to look back on. */
    @Query("SELECT * FROM training_routine ORDER BY rowid")
    fun routineHistory(): Flow<List<RoutineRow>>

    @Query("SELECT * FROM training_routine WHERE content LIKE '%\"' || :ref || '\"%'")
    suspend fun routinesNaming(ref: String): List<RoutineRow>

    @Query("UPDATE training_routine SET content=:content WHERE id=:id")
    suspend fun rewriteRoutine(id: String, content: String)

    @Query("SELECT * FROM training_routine WHERE id=:id AND workout_id IS NULL")
    suspend fun routine(id: String): RoutineRow?

    @Query("SELECT * FROM training_routine WHERE workout_id=:id")
    suspend fun snapshot(id: String): RoutineRow?

    @Upsert suspend fun save(rows: List<RoutineRow>)

    @Query("SELECT EXISTS(SELECT 1 FROM training_routine WHERE version_id=:id)")
    suspend fun trained(id: String): Boolean

    @Query("UPDATE training_routine SET until_ms=:now, next_id=:next WHERE id=:id AND workout_id IS NULL AND until_ms IS NULL")
    suspend fun archive(id: String, now: Long, next: String?)

    @Query("DELETE FROM training_routine WHERE id=:id AND workout_id IS NULL")
    suspend fun deleteRoutine(id: String)

    @Query("UPDATE training_routine SET next_id=NULL WHERE next_id=:id")
    suspend fun forgetNext(id: String)

    @Query("""SELECT h.* FROM hr_sample h JOIN training_part p ON p.session_id=h.session_id
              JOIN session s ON s.id=h.session_id WHERE p.workout_id=:id
              AND (s.end_utc_ms IS NULL OR h.utc_ms <= s.end_utc_ms) ORDER BY h.utc_ms,h.seq""")
    fun pulse(id: String): Flow<List<HrSampleEntity>>

    @Query("DELETE FROM training_span WHERE workout_id=:id")
    suspend fun removeSpans(id: String)

    @Query("DELETE FROM training_part WHERE workout_id=:id")
    suspend fun removeParts(id: String)

    @Query("DELETE FROM training_routine WHERE workout_id=:id")
    suspend fun removeSnapshot(id: String)

    @Query("SELECT (SELECT COUNT(*) FROM session) + (SELECT COUNT(*) FROM strength_workout) - (SELECT COUNT(*) FROM training_part)")
    suspend fun count(): Int
}
