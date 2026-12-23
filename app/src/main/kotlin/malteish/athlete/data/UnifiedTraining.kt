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

/** A reusable programme or its independent, immutable copy pinned to a training. */
@Entity(tableName = "training_routine", indices = [Index("workout_id", unique = true)])
data class RoutineRow(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workout_id") val workoutId: String?,
    val content: String,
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

const val PART_EVENTS = """SELECT e.* FROM session_event e JOIN training_part p ON p.session_id = e.session_id
    WHERE p.pulse_only = 0 AND e.type IN ('START','STOP','PAUSE','RESUME','INTERRUPTED','CONTINUE')
    ORDER BY e.session_id, e.seq"""

data class TrainingLog(
    val parts: List<TrainingPart> = emptyList(),
    val spans: List<TrainingSpan> = emptyList(),
    val events: List<SessionEventEntity> = emptyList(),
)

@Dao
interface UnifiedDao {
    @Query("SELECT * FROM training_part WHERE session_id=:id")
    suspend fun part(id: String): TrainingPart?

    @Query("SELECT * FROM training_part WHERE workout_id=:id")
    suspend fun partsOf(id: String): List<TrainingPart>

    @Query("SELECT EXISTS(SELECT 1 FROM training_part p JOIN session s ON p.session_id=s.id WHERE p.workout_id=:id AND s.state != 'FINISHED')")
    suspend fun pending(id: String): Boolean

    @Insert suspend fun insertPart(part: TrainingPart)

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

    @Query("SELECT * FROM training_routine ORDER BY rowid")
    fun routines(): Flow<List<RoutineRow>>

    @Query("SELECT * FROM training_routine WHERE id=:id AND workout_id IS NULL")
    suspend fun routine(id: String): RoutineRow?

    @Query("SELECT * FROM training_routine WHERE workout_id=:id")
    suspend fun snapshot(id: String): RoutineRow?

    @Upsert suspend fun save(rows: List<RoutineRow>)

    @Query("DELETE FROM training_routine WHERE id=:id AND workout_id IS NULL")
    suspend fun deleteRoutine(id: String)

    @Query("SELECT h.* FROM hr_sample h JOIN training_part p ON p.session_id=h.session_id WHERE p.workout_id=:id ORDER BY h.utc_ms,h.seq")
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
