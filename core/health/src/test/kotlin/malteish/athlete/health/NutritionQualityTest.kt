package malteish.athlete.health

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.*
import malteish.waistline.FieldQuality

class NutritionQualityTest {
    private val date = LocalDate.of(2026, 12, 21)
    private val zone = ZoneId.of("Europe/Berlin")
    private val source = mapOf("fat" to 0.0, "proteins" to 18.0, "kilojoules" to 1255.2)
    private val stamp = FieldQuality.stamp(date, zone, source, setOf("proteins"))
    private val flags = mapOf(stamp.substringBefore(':') to FieldQuality.flags(stamp.substringAfter(':'))!!)
    private val aggregated = (source + ("fiber" to 0.0)).map { (key, value) ->
        Reading(Area.NUTRITION, Origins.CONNECTOR, date.toString(), date, zone, value, key)
    }

    @Test fun ambiguousZerosNeverCountTowardsWeeklyCoverage() {
        val unknown = nutritionQuality(aggregated) { emptyMap() }
        assertEquals(listOf("proteins", "kilojoules"), unknown.map { it.metric })
        val other = nutritionQuality(aggregated.map { it.copy(origin = "another.app") }) { error("No lookup") }
        assertEquals(unknown.map { it.metric }, other.map { it.metric })
        assertEquals(0, trend(unknown.filter { it.metric == "fiber" }, Period(date, date), date).single().coverage)
    }

    @Test fun verifiedZeroCountsAndMissingFieldDoesNot() {
        val checked = nutritionQuality(aggregated) { keys -> flags.filterKeys { it in keys } }
        assertEquals(source, checked.associate { it.metric to it.value })
        assertEquals(1, trend(checked.filter { it.metric == "fat" }, Period(date, date), date).single().coverage)
        assertTrue(checked.single { it.metric == "proteins" }.partial)
        assertFalse(checked.any { it.metric == "fiber" })
    }

    @Test fun differentAmountOrZoneDoesNotMatch() {
        val edited = aggregated.map { if (it.metric == "proteins") it.copy(value = 12.0) else it }
        for (different in listOf(edited, aggregated.map { it.copy(zone = ZoneId.of("UTC")) })) {
            val result = nutritionQuality(different) { flags }
            assertFalse(result.any { it.metric == "fat" || it.partial })
        }
    }

    @Test fun automaticAndFileSenderHaveDistinctAuthoritiesAndCannotAddTheSameDayTwice() {
        assertEquals(FieldQuality.AUTHORITY, Origins.qualityAuthority(Origins.CONNECTOR))
        assertEquals("malteish.waistline.sync.quality", Origins.qualityAuthority(Origins.WAISTLINE_SYNC))
        assertNull(Origins.qualityAuthority("malteish.waistline.sync.fake"))
        val automatic = aggregated.map { it.copy(origin = Origins.WAISTLINE_SYNC) }
        val rules = listOf(Source(Area.NUTRITION, BEGINNING, Origins.CONNECTOR, zone),
            Source(Area.NUTRITION, date, Origins.WAISTLINE_SYNC, zone))
        val rows = leadingReadings(aggregated + automatic, rules)
        assertEquals(automatic, rows)
        assertEquals(source, nutritionQuality(rows) { flags }.associate { it.metric to it.value })
    }
}
