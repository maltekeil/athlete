package malteish.athlete.data

import androidx.room3.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "health_source", primaryKeys = ["area", "since"])
data class HealthSourceEntity(val area: String, val since: String, val origin: String, val zone: String)

@Entity(tableName = "health_value", primaryKeys = ["area", "origin", "metric", "id"], indices = [Index("day")])
data class HealthValueEntity(
    val area: String, val origin: String, val metric: String, val id: String,
    val day: String, val zone: String, val utcMs: Long?, val value: Double, val unit: String,
    val revision: Long, val partial: Boolean, val readAt: Long, val algorithm: Int,
)

/** A successful response may contain no measurements. Keep its timestamp independently of the values. */
@Entity(tableName = "health_read", primaryKeys = ["area", "origin", "day"])
data class HealthReadEntity(val area: String, val origin: String, val day: String, val zone: String, val readAt: Long)

data class HealthField(val metric: String, val unit: String)

/** Sanitised, typed file records and attachments. No original backups or credentials. */
@Entity(tableName = "health_document", primaryKeys = ["origin", "section", "id", "part"])
data class HealthDocumentEntity(
    val origin: String, val section: String, val id: String, val part: Int, val parts: Int,
    val digest: String, val content: ByteArray, val updated: Long,
)

data class CoachDates(val firstDay: String?, val lastDay: String?)

@Dao
interface HealthDao {
    /** Use recorded local days across all sources, independently of the coach's sharing permissions. */
    @Query("""
        SELECT MIN(day) AS firstDay, MAX(day) AS lastDay FROM (
            SELECT day FROM health_value
            UNION ALL SELECT local_date FROM strength_workout WHERE state = 'finished'
            UNION ALL SELECT s.local_date FROM session s
                LEFT JOIN training_part p ON p.session_id = s.id
                LEFT JOIN strength_workout w ON w.id = p.workout_id
                WHERE s.state = 'FINISHED' AND (p.session_id IS NULL OR w.state = 'finished')
            UNION ALL SELECT m.local_date FROM morning_measurement m
                JOIN morning_result r ON r.measurement_id = m.id
                WHERE m.state != 'RECORDING' AND r.validity IS NOT NULL
        )
    """)
    suspend fun coachDates(): CoachDates


    @Query(
        "SELECT EXISTS(SELECT 1 FROM health_value) OR EXISTS(SELECT 1 FROM health_source) " +
            "OR EXISTS(SELECT 1 FROM health_document) OR EXISTS(SELECT 1 FROM health_read) " +
            "OR EXISTS(SELECT 1 FROM setting WHERE key LIKE 'health.target.%')",
    )
    suspend fun hasHealthData(): Boolean

    @Transaction
    suspend fun reportSnapshot(first: String, last: String): Pair<List<HealthSourceEntity>, List<HealthValueEntity>> =
        sources() to values(first, last)

    /** Match the effective rule for each stored day, even when the most recent measurement predates the chart. */
    @Query(
        "SELECT v.* FROM health_value v INNER JOIN health_source s ON s.area = v.area AND s.origin = v.origin " +
            "AND (s.zone = v.zone OR v.origin LIKE 'file:%' OR v.origin LIKE 'local:%') " +
            "WHERE v.area = :area AND v.metric = :metric AND v.unit = :unit AND v.day <= :day " +
            "AND (:time IS NULL OR (v.utcMs <= :time AND v.value > 0)) " +
            "AND s.since = (SELECT MAX(since) FROM health_source WHERE area = v.area AND since <= v.day) " +
            "ORDER BY v.day DESC, v.utcMs DESC, v.revision DESC, v.id DESC LIMIT 1",
    )
    fun lastObserved(area: String, metric: String, unit: String, day: String, time: Long?): Flow<HealthValueEntity?>

    /** Keep infrequently measured sites selectable even when the visible range is empty. */
    @Query(
        "SELECT v.metric, v.unit FROM health_value v INNER JOIN health_source s ON s.area = v.area AND s.origin = v.origin " +
            "WHERE v.area = 'CUSTOM' AND s.since = (SELECT MAX(since) FROM health_source WHERE area = v.area AND since <= v.day) " +
            "GROUP BY v.metric, v.unit ORDER BY MAX(v.day) DESC, v.metric, v.unit",
    )
    fun customFields(): Flow<List<HealthField>>

    @Query("SELECT * FROM health_source ORDER BY area, since")
    fun observeSources(): Flow<List<HealthSourceEntity>>

    @Query("SELECT * FROM health_source ORDER BY area, since")
    suspend fun sources(): List<HealthSourceEntity>

    @Upsert
    suspend fun setSource(source: HealthSourceEntity)

    @Query("DELETE FROM health_source WHERE area = :area AND since >= :since")
    suspend fun removeFollowing(area: String, since: String)

    @Query("DELETE FROM health_value WHERE area = :area AND origin = :origin AND day BETWEEN :first AND :last")
    suspend fun removeValues(area: String, origin: String, first: String, last: String)

    @Query("DELETE FROM health_read WHERE area = :area AND origin = :origin AND day BETWEEN :first AND :last")
    suspend fun removeReads(area: String, origin: String, first: String, last: String)

    @Query("SELECT * FROM health_value WHERE day BETWEEN :first AND :last ORDER BY day, utcMs")
    suspend fun values(first: String, last: String): List<HealthValueEntity>

    @Query("SELECT * FROM health_read WHERE day BETWEEN :first AND :last")
    suspend fun reads(first: String, last: String): List<HealthReadEntity>

    @Upsert
    suspend fun putValues(values: List<HealthValueEntity>)

    @Upsert
    suspend fun putReads(reads: List<HealthReadEntity>)

    @Query("SELECT * FROM health_document WHERE origin = :origin ORDER BY section, id, part")
    suspend fun documents(origin: String): List<HealthDocumentEntity>

    @Query("SELECT * FROM health_document WHERE origin = :origin AND section = 'data' ORDER BY part")
    suspend fun primaryDocument(origin: String): List<HealthDocumentEntity>

    @Query("SELECT id FROM health_document WHERE origin = :origin AND section = 'data' ORDER BY part LIMIT 1")
    suspend fun primaryDocumentId(origin: String): String?

    @Query("SELECT COUNT(*) FROM health_read WHERE origin = :origin AND area = :area AND readAt > :time")
    suspend fun newerReadCount(origin: String, area: String, time: Long): Int

    @Query("SELECT zone FROM health_read WHERE origin = :origin ORDER BY readAt DESC LIMIT 1")
    suspend fun lastReadZone(origin: String): String?

    @Query("SELECT MAX(updated) FROM health_document WHERE origin = :origin")
    suspend fun documentVersion(origin: String): Long?

    @Query("SELECT MAX(t) FROM (SELECT MAX(updated) AS t FROM health_document WHERE origin = :origin UNION ALL SELECT MAX(readAt) AS t FROM health_read WHERE origin = :origin)")
    suspend fun fileVersion(origin: String): Long?

    @Query("SELECT MAX(day) FROM health_value WHERE origin = :origin")
    suspend fun lastDay(origin: String): String?

    @Query("SELECT MAX(day) FROM health_value WHERE area = :area")
    suspend fun latestDay(area: String): String?

    @Query("DELETE FROM health_value WHERE origin = :origin")
    suspend fun clearValues(origin: String)

    @Query("DELETE FROM health_read WHERE origin = :origin")
    suspend fun clearReads(origin: String)

    @Query("DELETE FROM health_document WHERE origin = :origin")
    suspend fun removeDocuments(origin: String)

    @Insert
    suspend fun putDocuments(documents: List<HealthDocumentEntity>)

    @Transaction
    suspend fun addMissingSources(candidates: List<HealthSourceEntity>): List<HealthSourceEntity> {
        val configured = sources().map { it.area }.toSet()
        candidates.filterNot { it.area in configured }.forEach { setSource(it) }
        return sources()
    }

    @Transaction
    suspend fun changeSource(source: HealthSourceEntity, erase: String?) {
        removeFollowing(source.area, source.since)
        setSource(source)
        if (erase != null) {
            removeValues(source.area, erase, "", "9999-12-31")
            removeReads(source.area, erase, "", "9999-12-31")
        }
    }

    /** Replace a fully read range atomically, even when it came back empty. Never save a partial page. */
    @Transaction
    suspend fun replace(
        expected: List<HealthSourceEntity>,
        area: String, origin: String, first: String, last: String,
        rows: List<HealthValueEntity>, markers: List<HealthReadEntity>,
    ) {
        if (sources() != expected) return // disconnected or switched during a read
        removeValues(area, origin, first, last)
        removeReads(area, origin, first, last)
        putValues(rows)
        putReads(markers)
    }

    @Transaction
    suspend fun replaceDocuments(
        origin: String, expected: Long?, documents: List<HealthDocumentEntity>,
        rows: List<HealthValueEntity>, markers: List<HealthReadEntity>, newSources: List<HealthSourceEntity>,
    ) {
        check(fileVersion(origin) == expected)
        removeDocuments(origin)
        putDocuments(documents)
        clearValues(origin)
        clearReads(origin)
        putValues(rows)
        putReads(markers)
        for (source in newSources) {
            if (sources().none { it.area == source.area }) setSource(source)
        }
    }

    /** A summary import updates only explicitly listed dates. It must not replace the more detailed archive. */
    @Transaction
    suspend fun updateDays(
        origin: String, expected: Long?, rows: List<HealthValueEntity>, markers: List<HealthReadEntity>,
        source: HealthSourceEntity?,
    ) {
        check(fileVersion(origin) == expected)
        for (stamp in markers) removeValues(stamp.area, origin, stamp.day, stamp.day)
        putValues(rows)
        putReads(markers)
        if (source != null && sources().none { it.area == source.area }) setSource(source)
    }
}

internal val MIGRATION_13_14_SQL = listOf(
    "CREATE TABLE health_source (area TEXT NOT NULL, since TEXT NOT NULL, origin TEXT NOT NULL, zone TEXT NOT NULL, PRIMARY KEY(area, since))",
    "CREATE TABLE health_value (area TEXT NOT NULL, origin TEXT NOT NULL, metric TEXT NOT NULL, id TEXT NOT NULL, day TEXT NOT NULL, zone TEXT NOT NULL, utcMs INTEGER, value REAL NOT NULL, unit TEXT NOT NULL, revision INTEGER NOT NULL, partial INTEGER NOT NULL, readAt INTEGER NOT NULL, algorithm INTEGER NOT NULL, PRIMARY KEY(area, origin, metric, id))",
    "CREATE INDEX index_health_value_day ON health_value(day)",
    "CREATE TABLE health_read (area TEXT NOT NULL, origin TEXT NOT NULL, day TEXT NOT NULL, zone TEXT NOT NULL, readAt INTEGER NOT NULL, PRIMARY KEY(area, origin, day))",
    "CREATE TABLE health_document (origin TEXT NOT NULL, section TEXT NOT NULL, id TEXT NOT NULL, part INTEGER NOT NULL, parts INTEGER NOT NULL, digest TEXT NOT NULL, content BLOB NOT NULL, updated INTEGER NOT NULL, PRIMARY KEY(origin, section, id, part))",
)
