package malteish.athlete.health

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal val healthPermissions = Area.entries.filterNot { it == Area.CUSTOM }.map { it.permission } + READ_STEPS + HISTORY

/** Only supply defaults for unconfigured areas, never replace a file, an explicit switch or a disconnection. */
internal fun suggestedSources(existing: List<Source>, installed: Set<String>, zone: ZoneId): List<Source> {
    val scale = listOf(Origins.SCALE, Origins.SCALE_OSS).singleOrNull { it in installed }
    return buildList {
        if (Origins.WAISTLINE_SYNC in installed) add(Source(Area.NUTRITION, BEGINNING, Origins.WAISTLINE_SYNC, zone))
        if (scale != null) Area.scale.forEach { add(Source(it, BEGINNING, scale, zone)) }
    }.filter { candidate -> existing.none { it.area == candidate.area } }
}

internal fun historyRanges(sources: List<Source>, today: LocalDate): List<Fetch> = buildList {
    for ((area, rules) in sources.groupBy(Source::area)) {
        if (area == Area.CUSTOM || rules.at(area, today)?.origin == Origins.OFF) continue
        var last = today
        for (rule in rules.filter { it.since <= today }.sortedByDescending { it.since }) {
            if (Origins.healthConnect(rule.origin)) add(Fetch(rule, Period(rule.since, last)))
            last = rule.since.minusDays(1)
        }
    }
}

/** Coarse aggregate buckets can straddle midnight. Read each local calendar year at most once. */
internal fun Period.occupiedYears(years: Set<Int>): List<Period> = years.sortedDescending()
    .filter { it in first.year..last.year }
    .map { Period(maxOf(first, LocalDate.of(it, 1, 1)), minOf(last, LocalDate.of(it, 12, 31))) }

internal data class HistoryResult(val bodyDays: Int, val foodDays: Int, val stepDays: Int, val failures: Int)

internal suspend fun readHistory(
    reader: HealthReader,
    sources: List<Source>,
    today: LocalDate,
    nutritionWindows: suspend (Fetch) -> List<Period>,
    stepDays: suspend (Period) -> Int,
    commit: suspend (Fetch, List<Reading>) -> Unit,
): HistoryResult {
    val body = mutableSetOf<LocalDate>()
    val food = mutableSetOf<LocalDate>()
    var failures = 0
    var steps = 0
    val cutoff = today.minusDays(29)
    val earliest = if (reader.granted(HISTORY)) BEGINNING else cutoff
    fun checkAccess(permission: String, period: Period) {
        if (!reader.granted(permission) || (period.first < cutoff && !reader.granted(HISTORY))) throw SecurityException()
    }
    suspend fun attempt(block: suspend () -> Unit) {
        try {
            currentCoroutineContext().ensureActive()
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failures++
        }
    }
    for ((source, period) in historyRanges(sources, today)) {
        if (!reader.granted(source.area.permission) || period.last < earliest) continue
        val range = Period(maxOf(earliest, period.first), period.last)
        attempt {
            checkAccess(source.area.permission, range)
            val nutrition = source.area == Area.NUTRITION
            val windows = if (nutrition && range.length > 366) nutritionWindows(Fetch(source, range)) else listOf(range)
            for (window in windows) {
                currentCoroutineContext().ensureActive()
                checkAccess(source.area.permission, window)
                val fetch = Fetch(source, window)
                val rows = reader.read(fetch)
                currentCoroutineContext().ensureActive()
                checkAccess(source.area.permission, window)
                check(rows.all { it.date in window && it.area == source.area && it.origin == source.origin && it.zone == source.zone })
                commit(fetch, rows)
                rows.mapTo(if (nutrition) food else body) { it.date }
            }
        }
    }
    if (reader.granted(READ_STEPS)) attempt {
        val period = Period(earliest, today)
        val count = stepDays(period)
        checkAccess(READ_STEPS, period)
        steps = count
    }
    return HistoryResult(body.size, food.size, steps, failures)
}
