package malteish.athlete.health

import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.*
import malteish.waistline.*

private val productKeys = setOf("id", "name", "brand", "portion", "unit", "nutrition", "barcode",
    "originalBarcode", "uniqueId", "categories", "notes", "note", "image_url", "dateTime", "hidden",
    "archived", "items", "description", "serving", "serving_size", "servings", "quantity", "type")
private val itemKeys = setOf("type", "id", "portion", "quantity", "category", "dateTime", "description")
private val dayKeys = setOf("id", "dateTime", "items", "stats")
private val settingKeys = mapOf(
    "appearance" to setOf("mode", "theme", "animations", "locale", "start-page"),
    "statistics" to setOf("y-zero", "average-line", "goal-line", "trend-line", "moving-average", "moving-average-period"),
    "diary" to setOf("meal-names", "timestamps", "show-brands", "show-thumbnails", "show-all-nutriments",
        "show-macro-nutriments-summary", "show-nutrition-units", "prompt-add-items", "show-total-portion-size"),
    "foodlist" to setOf("labels", "categories", "sort", "show-category-labels", "show-thumbnails", "show-images",
        "show-notes", "add-leftovers"),
    "units" to setOf("energy", "weight", "length"),
    "nutriments" to setOf("order", "units"),
    "bodyStats" to setOf("order", "units"),
)
private val goalKeys = setOf("show-in-diary", "show-in-stats", "goal-list", "effective-from", "shared-goal",
    "minimum-goal", "percent-goal", "auto-adjust", "goal", "unit", "enabled", "start-date", "end-date")
private val confidential = Regex("password|passwd|secret|token|credential|authorization|api[-_ ]?key|username|data-sharing|integration|developer|__proto__|constructor|prototype", RegexOption.IGNORE_CASE)

private fun JsonObject.only(keys: Set<String>) = JsonObject(filterKeys { it in keys })
private fun JsonObject.at(key: String) = this[key] as? JsonObject ?: JsonObject(emptyMap())
private fun JsonObject.rows(key: String) = (this[key] as? JsonArray).orEmpty().map { it.jsonObject }
private fun JsonObject.id() = getValue("id").jsonPrimitive.long.also { require(it in 1..9007199254740991L) }
private fun JsonObject.plusFields(vararg fields: Pair<String, JsonElement>) = JsonObject(this + fields)
private fun JsonObject.date() = LocalDate.parse(getValue("dateTime").jsonPrimitive.content.take(10))
private fun JsonElement.sanitized(): JsonElement = when (this) {
    is JsonObject -> JsonObject(filterKeys { !confidential.containsMatchIn(it) }.mapValues { it.value.sanitized() })
    is JsonArray -> JsonArray(map { it.sanitized() })
    else -> this
}

private fun settings(input: JsonObject): JsonObject = buildJsonObject {
    require(input["schemaVersion"] == null || input["schemaVersion"] == JsonPrimitive(9))
    put("schemaVersion", 9)
    put("firstTimeSetup", true)
    settingKeys.forEach { (key, keys) ->
        if (key in input) put(key, input.at(key).only(keys).sanitized())
    }
    val appearance = input.at("appearance").only(settingKeys.getValue("appearance"))
    put("appearance", JsonObject(mapOf("mode" to JsonPrimitive("system"), "theme" to JsonPrimitive("color-theme-red")) + appearance).sanitized())
    for (key in listOf("nutrimentVisibility", "bodyStatsVisibility")) {
        if (key in input) put(key, JsonObject(input.at(key).filterValues { it is JsonPrimitive && it.booleanOrNull != null }).sanitized())
    }
    val goals = input.at("goals")
    if (goals.isNotEmpty()) put("goals", buildJsonObject {
        for ((key, raw) in goals) {
            if (confidential.containsMatchIn(key)) continue
            if (key in listOf("migrated", "first-day-of-week", "average-goal-base")) {
                if (raw is JsonPrimitive) put(key, raw)
            } else if (raw is JsonObject) {
                val goal = raw.only(goalKeys)
                val history = raw.rows("goal-list").map { it.only(goalKeys).sanitized() }
                put(key, if ("goal-list" in raw) goal.plusFields("goal-list" to JsonArray(history)).sanitized() else goal.sanitized())
            }
        }
    })
}

private fun sanitizedRow(row: JsonObject, diary: Boolean): JsonObject {
    val filtered = row.only(if (diary) dayKeys else productKeys).sanitized().jsonObject.toMutableMap()
    if ("items" in row) {
        require(row["items"] is JsonArray)
        filtered["items"] = JsonArray(row.rows("items").map { it.only(itemKeys).sanitized() })
    }
    val rawImage = filtered["image_url"]?.jsonPrimitive?.content
    if (rawImage != null && !rawImage.startsWith("data:image/")) {
        // Do not preserve URL credentials, signed links or file paths to other apps.
        val uri = runCatching { java.net.URI(rawImage) }.getOrNull()
        if (uri?.scheme != "https" || uri.host == null || uri.userInfo != null || uri.query != null || uri.fragment != null)
            filtered.remove("image_url")
    }
    return JsonObject(filtered)
}

data class NutritionImport(
    val days: List<DiaryDay>,
    val details: WaistlineData?,
    val counts: List<Int>,
    val omittedFields: Int,
    val containsPrivateSettings: Boolean,
    val units: Map<String, String>,
)

/** Only this projection crosses the preview boundary. The original file is never retained. */
fun readNutrition(input: InputStream, full: Boolean): NutritionImport {
    val document = Waistline.document(input)
    val days = Waistline.summarize(document)
    val keys = listOf("foodList", "recipes", "meals", "diary")
    val counts = keys.map { document.rows(it).size }
    var omitted = 0
    val details = if (!full) null else {
        val safe = buildJsonObject {
            put("version", 34)
            for (list in keys) put(list, JsonArray(document.rows(list).map { row ->
                val projection = sanitizedRow(row, list == "diary")
                omitted += row.size - projection.size
                projection
            }))
            if (document["settings"] is JsonObject) put("settings", settings(document.at("settings")))
        }
        WaistlineData.checked(safe)
    }
    val units = document.at("settings").at("nutriments").at("units")
        .filterKeys { !confidential.containsMatchIn(it) && it.length <= 128 }
        .mapNotNull { (key, value) ->
            (value as? JsonPrimitive)?.contentOrNull?.takeIf { it.length <= 24 }?.let { key to it }
        }.toMap()
    return NutritionImport(days, details, counts, omitted, document.at("settings").keys.any {
        it in listOf("integration", "developer", "import-export") || confidential.containsMatchIn(it)
    }, units)
}

fun nutritionRows(days: List<DiaryDay>, zone: ZoneId, now: Instant, units: Map<String, String> = emptyMap()): List<Reading> =
    days.flatMap { day ->
        val values = if (day.expenditureKj > 0) day.values + ("burned-kilojoules" to day.expenditureKj) else day.values
        values.map { (key, amount) ->
            val unit = when (key) {
                "burned-kilojoules" -> "kJ"
                else -> Nutrients.unit(key) ?: units[key].orEmpty()
            }
            Reading(Area.NUTRITION, Origins.WAISTLINE, day.date.toString(), day.date, zone, amount,
                key, unit, partial = key in day.incomplete, readAt = now)
        }
    }

class WaistlineData private constructor(val document: JsonObject, val days: List<DiaryDay>) {
    val diary get() = document.rows("diary")
    val foods get() = document.rows("foodList")
    val recipes get() = document.rows("recipes")
    val units get() = document.at("settings").at("nutriments").at("units").mapValues { it.value.jsonPrimitive.content }

    fun rows(zone: ZoneId, now: Instant): List<Reading> = buildList {
        addAll(nutritionRows(days, zone, now, units))
        val statsUnits = document.at("settings").at("bodyStats").at("units")
        for (day in diary) {
            for ((key, raw) in day.at("stats")) {
                if (raw == JsonNull || raw == JsonPrimitive("")) continue
                val area = when (key) { "weight" -> Area.WEIGHT; "body fat" -> Area.FAT; else -> Area.CUSTOM }
                val unit = if (area != Area.CUSTOM) area.unit else if (key in listOf("neck", "waist", "hips")) "cm"
                    else statsUnits[key]?.jsonPrimitive?.content.orEmpty()
                add(Reading(area, Origins.WAISTLINE, day.id().toString(), day.date(), zone, Waistline.decimal(raw, "stats"),
                    if (area == Area.CUSTOM) key else area.metric, unit, readAt = now))
            }
        }
    }

    /** The export is built from the current product versions and current diary, never from input bytes. */
    fun export(): ByteArray = document.toString().encodeToByteArray().also { require(it.size <= Waistline.MAX_BYTES) }

    fun items(date: LocalDate): List<JsonObject> = diary.firstOrNull { it.date() == date }?.rows("items").orEmpty()
    fun product(item: JsonObject) = (if (item["type"]?.jsonPrimitive?.content == "recipe") recipes else foods).first { it.id() == item.id() }

    fun editItems(date: LocalDate, items: List<JsonObject>): WaistlineData {
        val original = diary.firstOrNull { it.date() == date }
        val day = original ?: buildJsonObject {
            put("id", (diary.maxOfOrNull { it.id() } ?: 0L) + 1)
            put("dateTime", "${date}T00:00:00.000Z")
            put("stats", buildJsonObject {})
        }
        val updated = diary.filterNot { it == original } + day.plusFields("items" to JsonArray(items))
        return checked(document.plusFields("diary" to JsonArray(updated.sortedBy { it.id() })))
    }

    fun changeItem(date: LocalDate, index: Int, item: JsonObject?, target: LocalDate = date): WaistlineData {
        val entries = items(date).toMutableList()
        require(index in 0..entries.size)
        if (index < entries.size) entries.removeAt(index)
        if (item != null && target == date) entries.add(index, item)
        val changed = editItems(date, entries)
        return if (target == date || item == null) changed else changed.editItems(target, changed.items(target) + item)
    }

    /** A recipe or diary already pointing at the old ID must continue to see the old nutrition. */
    fun reviseFood(id: Long, nutrition: JsonObject): WaistlineData {
        val former = foods.first { it.id() == id }
        val old = former.plusFields("archived" to JsonPrimitive(true))
        val replacement = former.plusFields("id" to JsonPrimitive(foods.maxOf { it.id() } + 1),
            "archived" to JsonPrimitive(false), "nutrition" to nutrition)
        return checked(document.plusFields("foodList" to JsonArray(foods.map { if (it.id() == id) old else it } + replacement)))
    }

    companion object {
        fun checked(document: JsonObject): WaistlineData {
            require(document.keys.all { it in setOf("version", "foodList", "meals", "recipes", "diary", "settings") })
            if ("settings" in document) require(settings(document.at("settings")) == document["settings"])
            val days = Waistline.summarize(document)
            val foods = document.rows("foodList").associateBy { it.id() }
            val recipes = document.rows("recipes").associateBy { it.id() }
            val edges = mutableMapOf<Long, List<Long>>()
            for (table in listOf("diary", "foodList", "meals", "recipes")) {
                val ids = mutableSetOf<Long>()
                for (row in document.rows(table)) {
                    require(row == sanitizedRow(row, table == "diary"))
                    require(ids.add(row.id()))
                    val linked = mutableListOf<Long>()
                    for (item in row.rows("items")) {
                        val id = item.id()
                        when (item["type"]) {
                            null, JsonPrimitive("food") -> require(id in foods)
                            JsonPrimitive("recipe") -> { require(id in recipes); linked += id }
                            else -> throw InvalidBackup("items.type")
                        }
                        require(Waistline.decimal(item["portion"], "items.portion") > 0)
                        Waistline.decimal(item["quantity"], "items.quantity")
                        if ("category" in item) require(item.getValue("category").jsonPrimitive.int in 0..6)
                    }
                    if (table == "recipes") edges[row.id()] = linked
                    if (table == "diary") {
                        if ("stats" in row) require(row["stats"] is JsonObject)
                        for (value in row.at("stats").values) {
                            if (value != JsonNull && value != JsonPrimitive("")) Waistline.decimal(value, "stats")
                        }
                    }
                }
            }
            val visiting = mutableSetOf<Long>()
            val verified = mutableSetOf<Long>()
            fun validate(id: Long) {
                if (id in verified) return
                require(visiting.size < 64 && visiting.add(id))
                edges.getValue(id).forEach(::validate)
                visiting.remove(id)
                verified.add(id)
            }
            edges.keys.forEach(::validate)
            return WaistlineData(document, days)
        }
    }
}
