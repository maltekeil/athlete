package malteish.athlete.health

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import malteish.athlete.data.*

enum class Problem { UNAVAILABLE, DENIED, FAILED, HISTORY }

data class HealthSnapshot(
    val rows: List<Reading> = emptyList(),
    val reads: List<HealthReadEntity> = emptyList(),
    val issues: Map<Area, Set<Problem>> = emptyMap(),
    val refreshing: Boolean = true,
) {
    fun lastRead(area: Area, day: LocalDate): Instant? =
        reads.firstOrNull { it.area == area.name && it.day == day.toString() }?.let { Instant.ofEpochMilli(it.readAt) }
}

fun Source.entity() = HealthSourceEntity(area.name, since.toString(), origin, zone.id)

fun HealthSourceEntity.model() = Source(Area.valueOf(area), LocalDate.parse(since), origin, ZoneId.of(zone))

fun Reading.entity() = HealthValueEntity(
    area.name, origin, metric, id, date.toString(), zone.id, instant?.toEpochMilli(),
    value, unit, revision, partial, readAt.toEpochMilli(), 1,
)

fun HealthValueEntity.model() = Reading(
    Area.valueOf(area), origin, id, LocalDate.parse(day), ZoneId.of(zone), value, metric, unit,
    utcMs?.let(Instant::ofEpochMilli), revision, partial, Instant.ofEpochMilli(readAt),
)

suspend fun HealthDao.snapshot(
    sources: List<Source>,
    visible: Period,
    problems: Map<Area, Set<Problem>> = emptyMap(),
    refreshing: Boolean = false,
): HealthSnapshot {
    val first = visible.withHistory().first.toString()
    val last = visible.last.toString()
    val rows = leadingReadings(values(first, last).map { it.model() }, sources)
    val reads = reads(first, last).filter { row ->
        val source = sources.at(Area.valueOf(row.area), LocalDate.parse(row.day))
        source?.origin == row.origin && (!Origins.healthConnect(row.origin) || source.zone.id == row.zone)
    }
    return HealthSnapshot(rows, reads, problems, refreshing)
}

suspend fun refreshHealth(
    reader: HealthReader,
    sources: List<Source>,
    areas: Set<Area>,
    visible: Period,
    today: LocalDate,
    commit: suspend (Fetch, List<Reading>) -> Unit,
): Map<Area, Set<Problem>> {
    val problems = mutableMapOf<Area, MutableSet<Problem>>()
    fun problem(area: Area, issue: Problem) { problems.getOrPut(area) { mutableSetOf() }.add(issue) }
    val requests = fetches(sources, areas, visible, today, earliest = null)
    if (requests.isEmpty()) return emptyMap()
    val cutoff = today.minusDays(29)
    for (request in requests) {
        val area = request.source.area
        try {
            currentCoroutineContext().ensureActive()
            if (!reader.available()) { problem(area, Problem.UNAVAILABLE); continue }
            if (!reader.granted(area.permission)) { problem(area, Problem.DENIED); continue }
            val needsHistory = request.period.first < cutoff
            val fetch = if (needsHistory && !reader.granted(HISTORY)) {
                problem(area, Problem.HISTORY)
                if (request.period.last < cutoff) continue
                request.copy(period = Period(cutoff, request.period.last))
            } else request
            val rows = reader.read(fetch)
            currentCoroutineContext().ensureActive()
            if (!reader.granted(area.permission)) { problem(area, Problem.DENIED); continue }
            if (fetch.period.first < cutoff && !reader.granted(HISTORY)) { problem(area, Problem.HISTORY); continue }
            check(rows.all { it.date in fetch.period && it.area == area && it.origin == fetch.source.origin && it.zone == fetch.source.zone })
            commit(fetch, rows)
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            problem(area, Problem.DENIED)
        } catch (_: Exception) {
            problem(area, Problem.FAILED)
        }
    }
    return problems
}

suspend fun HealthDao.commit(sources: List<Source>, fetch: Fetch, rows: List<Reading>, now: Instant) {
    val area = fetch.source.area.name
    val origin = fetch.source.origin
    val stamps = fetch.period.dates.map { HealthReadEntity(area, origin, it.toString(), fetch.source.zone.id, now.toEpochMilli()) }
    replace(sources.map { it.entity() }, area, origin, fetch.period.first.toString(), fetch.period.last.toString(),
        rows.map { it.copy(readAt = now).entity() }, stamps)
}
