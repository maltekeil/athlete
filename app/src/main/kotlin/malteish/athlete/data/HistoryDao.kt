package malteish.athlete.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/** Only calendar-only entries need the original data. Deleting a native workout also removes its import identity. */
@Entity(
    tableName = "history_import",
    foreignKeys = [
        ForeignKey(SessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(StrengthWorkoutEntity::class, ["id"], ["workoutId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("sessionId"), Index("workoutId")],
)
data class HistoryRow(
    @PrimaryKey val id: String,
    val fingerprint: String,
    val firstDay: String,
    val lastDay: String,
    val content: String?,
    val sessionId: String? = null,
    val workoutId: String? = null,
)

@Dao
interface HistoryDao {
    @Query("SELECT fingerprint FROM history_import WHERE id = :id")
    suspend fun fingerprint(id: String): String?

    @Query("SELECT EXISTS(SELECT 1 FROM history_import WHERE id = :id AND content IS NOT NULL)")
    suspend fun isCalendarEntry(id: String): Boolean

    @Insert
    suspend fun insert(rows: List<HistoryRow>)

    @Query("SELECT * FROM history_import WHERE content IS NOT NULL AND firstDay <= :end AND lastDay >= :start ORDER BY firstDay, id")
    fun calendar(start: String, end: String): Flow<List<HistoryRow>>

    @Query("SELECT * FROM day_entry WHERE local_date BETWEEN :start AND :end AND note IS NOT NULL ORDER BY local_date")
    fun dayNotes(start: String, end: String): Flow<List<DayEntryEntity>>

    @Query("""SELECT substr(firstDay, 1, 7) AS month FROM history_import
        UNION SELECT substr(local_date, 1, 7) AS month FROM day_entry WHERE note IS NOT NULL
        ORDER BY month DESC""")
    fun months(): Flow<List<String>>

    @Query("DELETE FROM history_import WHERE id = :id AND content IS NOT NULL")
    suspend fun deleteCalendarEntry(id: String)
}
