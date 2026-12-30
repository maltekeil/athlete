package malteish.athlete.data

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.slug

/** Marks a movement key as an activity the user named. Built-in movements never contain a colon. */
const val OWN_PREFIX = "local:"

/**
 * An activity the user named, such as climbing or an ice bath. Recordings point to it from `session.activity`. An own
 * exercise with the same reference (a sauna logged in sets) is the same activity: it is never counted as strength.
 */
@Entity(tableName = "activity_type")
data class ActivityType(
    @PrimaryKey val ref: String,
    val name: String,
    /** Off: kept in the calendar and history, left out of training counts, load and weekly goals. */
    @ColumnInfo(defaultValue = "1") val training: Boolean = true,
    @ColumnInfo(name = "created_utc_ms") val createdUtcMs: Long,
)

@Dao
interface ActivityTypeDao {
    @Query("SELECT * FROM activity_type ORDER BY name COLLATE NOCASE")
    fun observe(): Flow<List<ActivityType>>

    @Query("SELECT * FROM activity_type ORDER BY name COLLATE NOCASE")
    suspend fun all(): List<ActivityType>

    @Query("SELECT * FROM activity_type WHERE ref = :ref")
    suspend fun get(ref: String): ActivityType?

    @Upsert
    suspend fun save(type: ActivityType)
}

/** Names of the user's own exercises by reference. */
fun List<Exercise>.ownNames(): Map<String, String> = filter { it.custom }.associate { it.ref to it.name("de") }

/** [name] as a new activity. An own exercise of the same name keeps its reference, so both stay one thing. */
fun newActivityType(name: String, training: Boolean, exercises: Map<String, String>, taken: Set<String>, nowUtcMs: Long): ActivityType {
    val title = name.trim()
    val ref = exercises.entries.firstOrNull { it.value.equals(title, ignoreCase = true) && it.key !in taken }?.key ?: run {
        val base = OWN_PREFIX + slug(title)
        generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base-$it" }.first { it !in taken && it !in exercises }
    }
    return ActivityType(ref, title, training, nowUtcMs)
}

internal val MIGRATION_18_19_SQL = listOf(
    "CREATE TABLE activity_type (ref TEXT NOT NULL, name TEXT NOT NULL, training INTEGER NOT NULL DEFAULT 1, created_utc_ms INTEGER NOT NULL, PRIMARY KEY(ref))",
    "ALTER TABLE session ADD COLUMN activity TEXT",
)
