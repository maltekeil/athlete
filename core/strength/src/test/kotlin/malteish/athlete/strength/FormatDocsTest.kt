package malteish.athlete.strength

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import malteish.athlete.plan.ErrorCode
import malteish.athlete.plan.MeasurementProfile

/** Keeps docs/formats/strength-format.md, the schema and the example fixture in step with the code. */
class FormatDocsTest {
    private val formats = File("../../docs/formats")
    private val guide = File(formats, "strength-format.md").readText()
    private val fixture = File("src/test/resources/strength/example.json").readText()

    private fun withoutExportOnly(e: JsonElement): JsonObject = JsonObject(e.jsonObject.filterKeys { it != "catalog" && it != "exported" })

    @Test
    fun `example in the guide is the tested fixture`() {
        val block = guide.substringAfter("<!-- file: example.json -->").substringAfter("```json\n").substringBefore("\n```")
        assertEquals(Json.parseToJsonElement(fixture), Json.parseToJsonElement(block))
    }

    @Test
    fun `example imports and exports to the same content`() {
        val result = importStrength(fixture, StrengthData(), 0)
        assertIs<StrengthImport.Ready>(result, (result as? StrengthImport.Invalid)?.let { errorReport(it.errors) })
        assertEquals(1, result.toAdd.workouts.size)
        val exported = exportStrength(result.toAdd, Catalogue(result.toAdd.exercises), 0)
        assertEquals(withoutExportOnly(Json.parseToJsonElement(fixture)), withoutExportOnly(Json.parseToJsonElement(exported)))
    }

    @Test
    fun `schema is valid JSON and lists every correction field and profile`() {
        val schema = File(formats, "strength-v1.schema.json").readText()
        Json.parseToJsonElement(schema)
        (StrengthField.entries.map { it.id } + MeasurementProfile.entries.map(::profileId) + Muscle.entries.map { it.id })
            .forEach { assertTrue("\"$it\"" in schema, "schema does not mention $it") }
    }

    @Test
    fun `history tools list every built-in exercise`() {
        val tools = File("../../tools/history")
        val table = File(tools, "KATALOG.md").readText()
        val checker = File(tools, "check_history.py").readText()
        val page = File(tools, "athlete-workouts.html").readText()
        val historySchema = File(tools, "athlete-history-v1.schema.json").readText()
        for (e in BuiltinCatalogue.exercises) {
            val profile = profileId(e.profile)
            assertTrue("| `${e.ref}` | ${e.name("de")} | `$profile` |" in table, "KATALOG.md: ${e.ref}")
            assertTrue("\"${e.ref}\": \"$profile\"," in checker, "check_history.py: ${e.ref}")
            val side = if (e.loadConvention == LoadConvention.PER_SIDE) ", \"per_side\"" else ""
            assertTrue("[\"${e.ref}\", \"${e.name("de")}\", \"$profile\"$side]" in page, "athlete-workouts.html: ${e.ref}")
        }
        assertEquals(BuiltinCatalogue.exercises.size, Regex("(?m)^\\| `athlete:").findAll(table).count())
        (MeasurementProfile.entries.map(::profileId) + Muscle.entries.map { it.id } + ExerciseCategory.entries.map { it.id })
            .forEach { assertTrue("\"$it\"" in historySchema, "history schema: $it") }
    }

    @Test
    fun `guide explains every field, value and error code`() {
        val words = STRENGTH_WORDS + ErrorCode.ALL.filter { it !in listOf(ErrorCode.UNKNOWN_ENTITY, ErrorCode.IMPOSSIBLE_WINDOW, ErrorCode.CYCLE, ErrorCode.NESTING_TOO_DEEP) } +
            MeasurementProfile.entries.map(::profileId) + CSV_COLUMNS
        val missing = words.distinct().filter { "`$it`" !in guide }
        assertEquals(emptyList(), missing, "strength-format.md does not mention these in backticks")
    }
}
