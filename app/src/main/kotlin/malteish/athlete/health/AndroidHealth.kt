package malteish.athlete.health

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.*
import android.health.connect.datatypes.*
import android.health.connect.datatypes.units.Mass
import android.net.Uri
import android.os.Build
import android.os.OutcomeReceiver
import android.os.ext.SdkExtensions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CancellationException
import malteish.waistline.FieldQuality
import malteish.waistline.Nutrients

const val READ_STEPS = "android.permission.health.READ_STEPS"
const val HISTORY = "android.permission.health.READ_HEALTH_DATA_HISTORY"

interface HealthReader {
    fun available(): Boolean
    fun granted(permission: String): Boolean
    suspend fun read(fetch: Fetch): List<Reading>
}

/** Athlete requires API 34. Use only the system service, with no Play Services or network dependency. */
class AndroidHealth @Inject constructor(@param:ApplicationContext private val context: Context) : HealthReader {
    override fun available() = context.getSystemService(HealthConnectManager::class.java) != null
    override fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private suspend fun <T> request(
        permission: String,
        run: (HealthConnectManager, OutcomeReceiver<T, HealthConnectException>) -> Unit,
    ): T = suspendCancellableCoroutine { continuation ->
        val service = checkNotNull(context.getSystemService(HealthConnectManager::class.java))
        if (!granted(permission)) throw SecurityException()
        run(service, object : OutcomeReceiver<T, HealthConnectException> {
            override fun onResult(result: T) = continuation.resume(result)
            override fun onError(error: HealthConnectException) = continuation.resumeWithException(error)
        })
    }

    // Let Health Connect reconcile overlapping sources using the user’s activity priorities.
    suspend fun steps(period: Period, zone: ZoneId): Map<LocalDate, Long> = buildMap {
        val metric = StepsRecord.STEPS_COUNT_TOTAL
        for (window in dayBuckets(period, zone)) {
            val start = window.start(zone)
            val end = window.endExclusive(zone)
            val span = Duration.between(start, end).dividedBy(window.length.toLong())
            if (span.isZero) continue
            val range = TimeInstantRangeFilter.Builder().setStartTime(start).setEndTime(end).build()
            val query = AggregateRecordsRequest.Builder<Long>(range).addAggregationType(metric).build()
            val buckets = request<List<AggregateRecordsGroupedByDurationResponse<Long>>>(READ_STEPS) { service, receiver ->
                service.aggregateGroupByDuration(query, span, context.mainExecutor, receiver)
            }
            for (bucket in buckets) {
                val day = bucket.startTime.atZone(zone).toLocalDate()
                check(day in window)
                bucket.get(metric)?.let { put(day, it) }
            }
        }
    }

    // Locate years containing records before asking for daily buckets. Even a source starting
    // in 1900 needs only two coarse nutrition queries. No meal records are ever requested.
    internal suspend fun nutritionWindows(fetch: Fetch): List<Period> {
        val span = Duration.ofDays(366)
        val years = mutableSetOf<Int>()
        val zone = fetch.source.zone
        suspend fun <T> discover(fields: List<AggregationType<T>>) {
            for (bucket in aggregates(fetch, span, fields)) {
                if (fields.none { bucket.get(it) != null }) continue
                years.addAll(bucket.startTime.atZone(zone).year..bucket.endTime.minusNanos(1).atZone(zone).year)
            }
        }
        discover(listOf(NutritionRecord.ENERGY_TOTAL))
        discover(massFields.values.toList())
        return fetch.period.occupiedYears(years)
    }

    internal suspend fun historicalStepDays(period: Period): Int {
        val zone = ZoneId.systemDefault()
        if (period.length <= 366) return steps(period, zone).size
        val metric = StepsRecord.STEPS_COUNT_TOTAL
        val range = TimeInstantRangeFilter.Builder().setStartTime(period.start(zone))
            .setEndTime(period.endExclusive(zone)).build()
        val query = AggregateRecordsRequest.Builder<Long>(range).addAggregationType(metric).build()
        val buckets = request<List<AggregateRecordsGroupedByDurationResponse<Long>>>(READ_STEPS) { service, receiver ->
            service.aggregateGroupByDuration(query, Duration.ofDays(366), context.mainExecutor, receiver)
        }
        val years = mutableSetOf<Int>()
        for (bucket in buckets) {
            if (bucket.get(metric) != null) {
                years.addAll(bucket.startTime.atZone(zone).year..bucket.endTime.minusNanos(1).atZone(zone).year)
            }
        }
        return period.occupiedYears(years).sumOf { steps(it, zone).size }
    }

    override suspend fun read(fetch: Fetch): List<Reading> = when (fetch.source.area) {
        Area.WEIGHT -> samples(fetch, WeightRecord::class.java) { it.weight.inGrams / 1000 }
        Area.FAT -> samples(fetch, BodyFatRecord::class.java) { it.percentage.value }
        Area.WATER -> samples(fetch, BodyWaterMassRecord::class.java) { it.bodyWaterMass.inGrams / 1000 }
        Area.LEAN -> samples(fetch, LeanBodyMassRecord::class.java) { it.mass.inGrams / 1000 }
        Area.BONE -> samples(fetch, BoneMassRecord::class.java) { it.mass.inGrams / 1000 }
        Area.BMR -> samples(fetch, BasalMetabolicRateRecord::class.java) { it.basalMetabolicRate.inWatts * 86.4 }
        Area.NUTRITION -> nutrition(fetch)
        Area.CUSTOM -> error("Local measurements have no Health Connect type")
    }

    private fun Fetch.origin() = DataOrigin.Builder().setPackageName(source.origin).build()
    private fun Fetch.range() = TimeInstantRangeFilter.Builder()
        .setStartTime(period.start(source.zone)).setEndTime(period.endExclusive(source.zone)).build()

    private suspend fun <T : InstantRecord> samples(fetch: Fetch, type: Class<T>, value: (T) -> Double): List<Reading> {
        val src = fetch.source
        val rows = mutableListOf<Reading>()
        val tokens = mutableSetOf<Long>()
        var page = -1L
        do {
            val query = ReadRecordsRequestUsingFilters.Builder(type)
                .setTimeRangeFilter(fetch.range()).addDataOrigins(fetch.origin()).setPageSize(1000)
            if (page != -1L) query.setPageToken(page)
            val result = request<ReadRecordsResponse<T>>(src.area.permission) { manager, receiver ->
                manager.readRecords(query.build(), context.mainExecutor, receiver)
            }
            for (record in result.records) {
                val meta = record.metadata
                check(meta.dataOrigin.packageName == src.origin)
                val day = record.time.atZone(src.zone).toLocalDate()
                if (day !in fetch.period) continue
                rows += Reading(src.area, src.origin, meta.id, day, src.zone, value(record),
                    instant = record.time, revision = meta.lastModifiedTime.toEpochMilli())
            }
            page = result.nextPageToken
            check(tokens.add(page))
        } while (page != -1L)
        return rows
    }

    /** Only aggregate requests are made for food. Group days of equal duration to preserve DST boundaries. */
    private suspend fun nutrition(fetch: Fetch): List<Reading> {
        val rows = mutableListOf<Reading>()
        for (window in dayBuckets(fetch)) {
            val src = window.source
            val span = Duration.between(window.period.start(src.zone), window.period.endExclusive(src.zone))
                .dividedBy(window.period.length.toLong())
            if (span.isZero) continue
            val energy = aggregates(window, span, listOf(NutritionRecord.ENERGY_TOTAL))
            val masses = aggregates(window, span, massFields.values.toList())
            fun add(start: Instant, nutrient: String, amount: Double) {
                val date = start.atZone(src.zone).toLocalDate()
                check(date in window.period && amount.isFinite() && amount >= 0)
                rows += Reading(src.area, src.origin, date.toString(), date, src.zone, amount, nutrient,
                    checkNotNull(Nutrients.unit(nutrient)))
            }
            for (bucket in energy) {
                bucket.get(NutritionRecord.ENERGY_TOTAL)?.let {
                    add(bucket.startTime, Nutrients.ENERGY, it.inCalories / 1000.0 * Nutrients.KJ_PER_KCAL)
                }
            }
            for (bucket in masses) {
                massFields.forEach { (key, type) ->
                    bucket.get(type)?.let { add(bucket.startTime, key, it.inGrams / Nutrients.gramsPerUnit.getValue(key)) }
                }
            }
        }
        return nutritionQuality(rows) { references ->
            val authority = Origins.qualityAuthority(fetch.source.origin) ?: return@nutritionQuality emptyMap()
            if (!granted(Area.NUTRITION.permission)) return@nutritionQuality emptyMap()
            val uri = Uri.Builder().scheme("content").authority(authority).appendPath(FieldQuality.PATH).build()
            try {
                if (context.packageManager.resolveContentProvider(authority, 0)?.packageName != fetch.source.origin)
                    return@nutritionQuality emptyMap()
                buildMap {
                    context.contentResolver.query(uri, null, null, references.toTypedArray(), null)?.use { cursor ->
                        while (cursor.moveToNext()) {
                            val flags = FieldQuality.flags(cursor.getString(1)) ?: continue
                            put(cursor.getString(0), flags)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyMap() // Optional field information must never block reading the totals.
            }
        }
    }

    private suspend fun <T> aggregates(fetch: Fetch, duration: Duration, fields: List<AggregationType<T>>):
        List<AggregateRecordsGroupedByDurationResponse<T>> {
        val query = AggregateRecordsRequest.Builder<T>(fetch.range()).addDataOriginsFilter(fetch.origin())
        fields.forEach(query::addAggregationType)
        return request(fetch.source.area.permission) { service, receiver ->
            service.aggregateGroupByDuration(query.build(), duration, context.mainExecutor, receiver)
        }
    }

    private val massFields: Map<String, AggregationType<Mass>> by lazy {
        mutableMapOf(
            "fat" to NutritionRecord.TOTAL_FAT_TOTAL,
            "saturated-fat" to NutritionRecord.SATURATED_FAT_TOTAL,
            "carbohydrates" to NutritionRecord.TOTAL_CARBOHYDRATE_TOTAL,
            "sugars" to NutritionRecord.SUGAR_TOTAL,
            "fiber" to NutritionRecord.DIETARY_FIBER_TOTAL,
            "proteins" to NutritionRecord.PROTEIN_TOTAL,
            "monounsaturated-fat" to NutritionRecord.MONOUNSATURATED_FAT_TOTAL,
            "polyunsaturated-fat" to NutritionRecord.POLYUNSATURATED_FAT_TOTAL,
            "sodium" to NutritionRecord.SODIUM_TOTAL,
            "cholesterol" to NutritionRecord.CHOLESTEROL_TOTAL,
            "vitamin-b1" to NutritionRecord.THIAMIN_TOTAL,
            "vitamin-b2" to NutritionRecord.RIBOFLAVIN_TOTAL,
            "vitamin-pp" to NutritionRecord.NIACIN_TOTAL,
            "pantothenic-acid" to NutritionRecord.PANTOTHENIC_ACID_TOTAL,
            "vitamin-b6" to NutritionRecord.VITAMIN_B6_TOTAL,
            "vitamin-c" to NutritionRecord.VITAMIN_C_TOTAL,
            "vitamin-e" to NutritionRecord.VITAMIN_E_TOTAL,
            "potassium" to NutritionRecord.POTASSIUM_TOTAL,
            "chloride" to NutritionRecord.CHLORIDE_TOTAL,
            "calcium" to NutritionRecord.CALCIUM_TOTAL,
            "phosphorus" to NutritionRecord.PHOSPHORUS_TOTAL,
            "iron" to NutritionRecord.IRON_TOTAL,
            "magnesium" to NutritionRecord.MAGNESIUM_TOTAL,
            "zinc" to NutritionRecord.ZINC_TOTAL,
            "copper" to NutritionRecord.COPPER_TOTAL,
            "manganese" to NutritionRecord.MANGANESE_TOTAL,
            "caffeine" to NutritionRecord.CAFFEINE_TOTAL,
            "vitamin-a" to NutritionRecord.VITAMIN_A_TOTAL,
            "biotin" to NutritionRecord.BIOTIN_TOTAL,
            "vitamin-b9" to NutritionRecord.FOLATE_TOTAL,
            "vitamin-b12" to NutritionRecord.VITAMIN_B12_TOTAL,
            "vitamin-d" to NutritionRecord.VITAMIN_D_TOTAL,
            "vitamin-k" to NutritionRecord.VITAMIN_K_TOTAL,
            "selenium" to NutritionRecord.SELENIUM_TOTAL,
            "iodine" to NutritionRecord.IODINE_TOTAL,
        ).apply {
            // The individual nutrient predates its aggregate. Leave it unknown on older Android 14 modules.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ||
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= 10) {
                put("trans-fat", NutritionRecord.TRANS_FAT_TOTAL)
            }
        }
    }
}
