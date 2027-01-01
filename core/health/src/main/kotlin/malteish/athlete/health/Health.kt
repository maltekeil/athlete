package malteish.athlete.health

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import malteish.waistline.Nutrients

/** Independent switches and source histories, even for values from the same scale. */
enum class Area(val metric: String, val unit: String, val permissionSuffix: String) {
    WEIGHT("weight", "kg", "WEIGHT"),
    FAT("body-fat", "%", "BODY_FAT"),
    WATER("water-mass", "kg", "BODY_WATER_MASS"),
    LEAN("lean-mass", "kg", "LEAN_BODY_MASS"),
    BONE("bone-mass", "kg", "BONE_MASS"),
    BMR("bmr", "kJ/d", "BASAL_METABOLIC_RATE"),
    NUTRITION(Nutrients.ENERGY, "kJ", "NUTRITION"),
    CUSTOM("custom", "", "");

    val permission get() = "android.permission.health.READ_$permissionSuffix"
    val body get() = this != NUTRITION

    companion object {
        val scale = entries.filter { it.body && it != CUSTOM }
    }
}

object Origins {
    // Older backups use the writing package as a cache key. It no longer filters platform reads.
    const val HEALTH_CONNECT = "android.health.connect"
    const val SCALE = "com.health.openscale.sync"
    const val SCALE_OSS = "com.health.openscale.sync.oss"
    const val CONNECTOR = "malteish.waistline.connector"
    const val WAISTLINE_SYNC = "malteish.waistline.sync"
    const val WAISTLINE = "file:waistline"
    const val OPEN_SCALE = "file:openscale"
    const val LOCAL = "local:athlete"
    const val OFF = ""
    val packageName = Regex("""[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+""")
    fun healthConnect(origin: String) = origin.length <= 255 && packageName.matches(origin)

    fun qualityAuthority(origin: String): String? = when (origin) {
        CONNECTOR, WAISTLINE_SYNC -> "$origin.quality"
        else -> null
    }
}

val BEGINNING: LocalDate = LocalDate.of(1900, 1, 1)

data class Source(val area: Area, val since: LocalDate, val origin: String, val zone: ZoneId)

fun List<Source>.at(area: Area, date: LocalDate): Source? =
    filter { it.area == area && it.since <= date }.maxByOrNull { it.since }

/** Ranges are inclusive local dates. Instant endpoints are half-open, including across offset changes. */
data class Period(val first: LocalDate, val last: LocalDate) {
    init { require(first <= last) }
    val length: Int get() = Math.toIntExact(ChronoUnit.DAYS.between(first, last) + 1)
    val dates get() = (0 until length).map { first.plusDays(it.toLong()) }
    operator fun contains(date: LocalDate) = date >= first && date <= last
    fun start(zone: ZoneId): Instant = first.atStartOfDay(zone).toInstant()
    fun endExclusive(zone: ZoneId): Instant = last.plusDays(1).atStartOfDay(zone).toInstant()
    fun withHistory() = Period(first.minusDays(13), last) // D-7 and its six predecessors
    companion object {
        fun ending(date: LocalDate, days: Int) = Period(date.minusDays(days - 1L), date)
        fun calendarWeek(date: LocalDate): Period {
            val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return Period(start, start.plusDays(6))
        }
    }
}

data class Fetch(val source: Source, val period: Period)

/** Work only on granted, leading ranges. Never infer deletions from a possibly history-limited response. */
fun fetches(
    sources: List<Source>,
    areas: Set<Area>,
    visible: Period,
    today: LocalDate,
    earliest: LocalDate?,
): List<Fetch> {
    require(visible.length <= 366)
    val dates = (visible.withHistory().dates + Period.ending(today, 7).dates)
        .filter { it <= today && (earliest == null || it >= earliest) }.toSortedSet()
    val result = mutableListOf<Fetch>()
    for (area in areas) {
        if (sources.at(area, today)?.origin == Origins.OFF) continue
        for (day in dates) {
            val rule = sources.at(area, day) ?: continue
            if (area == Area.CUSTOM || !Origins.healthConnect(rule.origin)) continue
            val previous = result.lastOrNull()
            if (previous?.source == rule && previous.period.last.plusDays(1) == day) {
                result[result.lastIndex] = Fetch(rule, Period(previous.period.first, day))
            } else {
                result += Fetch(rule, Period(day, day))
            }
        }
    }
    return result
}

/** A body measurement, or an already aggregated nutrient. No meal names, portions or meal times. */
data class Reading(
    val area: Area,
    val origin: String,
    val id: String,
    val date: LocalDate,
    val zone: ZoneId,
    val value: Double,
    val metric: String = area.metric,
    val unit: String = area.unit,
    val instant: Instant? = null,
    val revision: Long = 0,
    val partial: Boolean = false,
    val readAt: Instant = Instant.EPOCH,
) {
    init {
        require(value.isFinite() && id.isNotEmpty())
        require(area != Area.NUTRITION || instant == null)
    }
}

/** Source selection precedes deduplication and averaging. Repeated weigh-ins with distinct IDs count. */
fun leadingReadings(rows: List<Reading>, sources: List<Source>): List<Reading> {
    data class Key(val area: Area, val origin: String, val metric: String, val id: String)
    val index = sources.groupBy(Source::area).mapValues { (_, rules) -> rules.sortedByDescending(Source::since) }
    return rows.filter { row ->
        val source = index[row.area]?.firstOrNull { it.since <= row.date }
        source?.origin == row.origin && (!Origins.healthConnect(row.origin) || source.zone == row.zone)
    }.groupBy { Key(it.area, it.origin, it.metric, it.id) }.values.map { group ->
        group.maxWith(compareBy(Reading::revision, Reading::readAt))
    }
}

data class DayPoint(
    val date: LocalDate,
    val samples: List<Reading>,
    val daily: Double?,
    val rolling: Double?,
    val coverage: Int,
    val difference: Double?,
    val partial: Boolean,
    val rollingPartial: Boolean = false,
)

/** Equal weight per local calendar day. No filling gaps, no early display rounding. */
fun trend(readings: List<Reading>, visible: Period, today: LocalDate): List<DayPoint> {
    require(visible.length <= 366)
    require(readings.all { it.metric == readings.first().metric && it.unit == readings.first().unit && it.area == readings.first().area })
    val days = readings.filter { it.date <= today }.groupBy(Reading::date)
    val incomplete = days.filterValues { it.any(Reading::partial) }.keys
    val means = days.mapValues { (_, samples) ->
        if (samples.first().area == Area.NUTRITION) samples.sumOf(Reading::value)
        else samples.map(Reading::value).average()
    }
    fun window(day: LocalDate): List<Double> =
        if (day > today) emptyList() else (0L..6L).mapNotNull { means[day.minusDays(it)] }
    fun eligible(values: List<Double>) = values.takeIf { it.size >= 3 }?.average()
    return visible.dates.map { date ->
        val values = window(date)
        val average = eligible(values)
        val previous = eligible(window(date.minusDays(7)))
        val samples = days[date].orEmpty().sortedBy(Reading::instant)
        val partialMean = average != null && incomplete.isNotEmpty() && (0L..6L).any { date.minusDays(it) in incomplete }
        DayPoint(date, samples, means[date], average, values.size,
            if (average != null && previous != null) average - previous else null, date in incomplete, partialMean)
    }
}

fun median(values: List<Double>): Double? {
    if (values.isEmpty()) return null
    require(values.all(Double::isFinite))
    val sorted = values.sorted()
    return (sorted[(values.size - 1) / 2] + sorted[values.size / 2]) / 2
}

fun displayUnit(unit: String, kcal: Boolean) = if (kcal && unit.startsWith("kJ")) unit.replaceFirst("kJ", "kcal") else unit

fun displayValue(value: Double, unit: String, kcal: Boolean) =
    if (kcal && unit.startsWith("kJ")) value / Nutrients.KJ_PER_KCAL else value


/** One request per contiguous stretch of equal-length days, split at clock changes. */
fun dayBuckets(fetch: Fetch): List<Fetch> =
    dayBuckets(fetch.period, fetch.source.zone).map { fetch.copy(period = it) }

fun dayBuckets(period: Period, zone: ZoneId): List<Period> {
    val result = mutableListOf<Period>()
    var duration = -1L
    for (date in period.dates) {
        val day = Period(date, date)
        val seconds = day.endExclusive(zone).epochSecond - day.start(zone).epochSecond
        if (duration == seconds && result.last().length < 90) {
            val previous = result.removeAt(result.lastIndex)
            result += Period(previous.first, date)
        } else {
            result += day
            duration = seconds
        }
    }
    return result
}
