package malteish.athlete.data

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import malteish.athlete.strength.BuiltinCatalogue
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.slug

private const val OWN_PREFIX = "local:"

/** Whether a movement key is an activity the user named. Built-in movements never contain a colon. */
fun isActivityRef(key: String): Boolean = ':' in key

/**
 * Built-in exercises that are neither strength nor training unless the user names an activity of the same name and
 * lets it count. The list is repeated in [ACTIVITY_ROWS_SQL].
 */
val REST_ACTIVITIES: List<ActivityType> = listOf("athlete:sauna", "athlete:ice-bath").map { ref ->
    ActivityType(ref, BuiltinCatalogue.exercises.first { it.ref == ref }.name("en"), training = false, createdUtcMs = 0)
}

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

/**
 * Names of the exercises that can also be an activity by reference: the user's own ones, then [REST_ACTIVITIES]. The
 * order matters if both have the same name: the user's sets are under the own one.
 */
fun List<Exercise>.activityNames(): Map<String, Collection<String>> {
    val rest = REST_ACTIVITIES.map { it.ref }
    return filter { (it.custom && !it.archived) || it.ref in rest }.sortedByDescending { it.custom }.associate { it.ref to it.names.values }
}

/** [name] as a new activity. An exercise of the same name keeps its reference, so both stay one thing. */
fun newActivityType(name: String, training: Boolean, exercises: Map<String, Collection<String>>, taken: Set<String>, nowUtcMs: Long): ActivityType {
    val title = name.trim()
    val ref = exercises.entries.firstOrNull { (ref, names) -> ref !in taken && names.any { it.equals(title, ignoreCase = true) } }?.key ?: run {
        val base = OWN_PREFIX + slug(title)
        generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base-$it" }.first { it !in taken && it !in exercises }
    }
    return ActivityType(ref, title, training, nowUtcMs)
}

internal val MIGRATION_18_19_SQL = listOf(
    "CREATE TABLE activity_type (ref TEXT NOT NULL, name TEXT NOT NULL, training INTEGER NOT NULL DEFAULT 1, created_utc_ms INTEGER NOT NULL, PRIMARY KEY(ref))",
    "ALTER TABLE session ADD COLUMN activity TEXT",
)
