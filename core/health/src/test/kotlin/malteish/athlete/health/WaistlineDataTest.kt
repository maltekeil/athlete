package malteish.athlete.health

import java.time.*
import kotlin.test.*
import kotlinx.serialization.json.*

class WaistlineDataTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val date = LocalDate.of(2026, 12, 21)
    private val sample = """
    {"version":34,
    "foodList":[{"id":1,"name":"Pears","portion":100,"unit":"g","barcode":"00101",
      "image_url":"https://example.invalid/path?token=excluded","nutrition":{"calories":200,"proteins":12,"fat":0,"custom":10}},
      {"id":2,"name":"Quick Add","portion":1,"nutrition":{"calories":1}}],
    "recipes":[{"id":4,"name":"Lunch","portion":2,"nutrition":{"calories":200},
      "items":[{"id":1,"type":"food","portion":100,"quantity":1}]}],
    "meals":[{"id":7,"name":"Dinner","items":[{"id":4,"type":"recipe","portion":1,"quantity":1}]}],
    "diary":[{"id":8,"dateTime":"2026-12-21T00:00:00.000Z","items":[
      {"id":1,"type":"food","portion":75,"quantity":"2","category":0},
      {"id":2,"type":"food","portion":1,"quantity":"-85","category":0}],
      "stats":{"weight":"82.1","body fat":17.4,"waist":84}}],
    "settings":{"schemaVersion":9,"developer":{"token":"excluded"},"integration":{"username":"excluded"},
      "nutriments":{"units":{"custom":"ml"}},"goals":{"proteins":{"goal-list":[{"goal":100,"password":"excluded"}]}}},
    "unexpected":"excluded"}
    """.trimIndent()
    private fun read(full: Boolean, json: String = sample) = readNutrition(json.byteInputStream(), full)

    @Test fun summaryKeepsOnlyAmountsAndUnits() {
        val imported = read(false)
        assertNull(imported.details)
        assertTrue(imported.containsPrivateSettings)
        val rows = nutritionRows(imported.days, zone, Instant.EPOCH, imported.units)
        assertTrue(rows.all { it.area == Area.NUTRITION && it.instant == null && it.date == date })
        assertEquals(1255.2, rows.single { it.metric == "kilojoules" }.value)
        assertEquals(355.64, rows.single { it.metric == "burned-kilojoules" }.value)
        assertEquals("ml", rows.single { it.metric == "custom" }.unit)
        assertEquals(0.0, rows.single { it.metric == "fat" }.value)
        assertFalse(rows.any { it.metric == "fiber" })
    }

    @Test fun detailsReturnCurrentStateWithReferencesAndWithoutCredentials() {
        val loaded = read(true).details!!
        assertEquals(82.1, loaded.rows(zone, Instant.EPOCH).single { it.area == Area.WEIGHT }.value)
        val item = loaded.items(date).first()
        val days = loaded.editItems(date, listOf(item, item)).editItems(date.plusDays(1), listOf(item))
        val revised = days.reviseFood(1, buildJsonObject { put("calories", 180) })
        val result = revised.editItems(date.plusDays(1), emptyList())
        val serialized = result.export().decodeToString()
        assertFalse(serialized.contains("excluded"))
        val restored = read(true, serialized).details!!
        assertEquals(result.document, restored.document)
        assertEquals(2, restored.items(date).size)
        assertTrue(restored.items(date.plusDays(1)).isEmpty())
        assertEquals(2510.4, restored.days.first().values["kilojoules"])
        assertEquals("00101", restored.product(item)["barcode"]?.jsonPrimitive?.content)
        assertTrue(restored.product(item).getValue("archived").jsonPrimitive.boolean)
        assertEquals(3L, restored.foods.last().getValue("id").jsonPrimitive.long)
    }

    @Test fun unsupportedSettingsBrokenLinksAndCyclesFailBeforeCommit() {
        assertFails { read(true, sample.replace("\"schemaVersion\":9", "\"schemaVersion\":10")) }
        assertFails { read(true, sample.replace("\"id\":4,\"type\":\"recipe\"", "\"id\":99,\"type\":\"recipe\"")) }
        assertFails { read(true, sample.replace("\"id\":1,\"type\":\"food\",\"portion\":100",
            "\"id\":4,\"type\":\"recipe\",\"portion\":100")) }
        assertFails { read(true, sample.replace("\"category\":0", "\"category\":7")) }
    }
}
