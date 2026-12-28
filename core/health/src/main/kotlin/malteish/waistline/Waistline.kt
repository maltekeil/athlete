package malteish.waistline

import java.io.InputStream
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.serialization.json.*

/** Kept in Waistline's storage units. Salt, alcohol and custom fields have no equivalent in NutritionRecord. */
object Nutrients {
    const val ENERGY = "kilojoules"
    const val KJ_PER_KCAL = 4.184
    val gramsPerUnit = buildMap {
        for (name in listOf("fat", "saturated-fat", "carbohydrates", "sugars", "fiber", "proteins",
            "trans-fat", "monounsaturated-fat", "polyunsaturated-fat")) put(name, 1.0)
        for (name in listOf("sodium", "cholesterol", "vitamin-b1", "vitamin-b2", "vitamin-pp",
            "pantothenic-acid", "vitamin-b6", "vitamin-c", "vitamin-e", "potassium", "chloride",
            "calcium", "phosphorus", "iron", "magnesium", "zinc", "copper", "manganese", "caffeine")) put(name, 0.001)
        for (name in listOf("vitamin-a", "biotin", "vitamin-b9", "vitamin-b12", "vitamin-d",
            "vitamin-k", "selenium", "iodine")) put(name, 0.000001)
    }
    fun unit(name: String) = when (name) {
        ENERGY -> "kJ"
        "salt", "alcohol", "sucrose", "glucose", "fructose", "lactose",
        "omega-3-fat", "omega-6-fat", "omega-9-fat" -> "g"
        "fluoride" -> "mg"
        else -> when (gramsPerUnit[name]) {
            1.0 -> "g"
            0.001 -> "mg"
            0.000001 -> "µg"
            else -> null
        }
    }
}

data class DiaryDay(
    val date: LocalDate,
    val values: Map<String, Double>,
    val incomplete: Set<String>,
    val consumedItems: Int,
    val expenditureKj: Double,
) {
    val transferable: Map<String, Double>
        get() = values.filterKeys { it == Nutrients.ENERGY || it in Nutrients.gramsPerUnit }
}

/** No file names, values, names of custom fields, JSON excerpts or nested parser exceptions in UI/logs. */
class InvalidBackup(val field: String) : IllegalArgumentException(field)

object Waistline {
    const val MAX_BYTES = 16 * 1024 * 1024
    private val datePattern = Regex("""\d{4}-\d\d-\d\dT00:00:00(?:\.000)?Z""")
    private val numberPattern = Regex("""-?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?""")

    /** The caller owns the stream. No seek, filesystem access or permission to reopen it is required. */
    fun read(input: InputStream): List<DiaryDay> = summarize(document(input))

    fun document(input: InputStream): JsonObject {
        val bytes = input.readNBytes(MAX_BYTES + 1)
        if (bytes.size > MAX_BYTES) throw InvalidBackup("size")
        return try {
            val text = bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
            boundComplexity(text)
            Json.parseToJsonElement(text).jsonObject
        } catch (_: Exception) {
            throw InvalidBackup("JSON")
        }
    }

    private fun boundComplexity(text: String) {
        var quoted = false
        var escaped = false
        var depth = 0
        var fields = 0
        for (ch in text) {
            if (escaped) escaped = false
            else if (quoted && ch == '\\') escaped = true
            else if (ch == '"') quoted = !quoted
            else if (!quoted) when (ch) {
                '[', '{' -> if (++depth > 40) throw InvalidBackup("depth")
                ']', '}' -> depth--
                ',', ':' -> if (++fields > 1_000_000) throw InvalidBackup("size")
            }
        }
    }

    private data class Product(val portion: Double, val nutrition: Map<String, Double>)

    fun summarize(db: JsonObject): List<DiaryDay> {
        if (db["version"] != JsonPrimitive(34)) throw InvalidBackup("version")
        db.list("meals")
        return summarizeEntries(db)
    }

    /** Minimal projection of a consistent diary transaction. No settings, meal templates or files. */
    fun summarizeEntries(db: JsonObject): List<DiaryDay> {
        val foods = products(db, "foodList")
        val recipes = products(db, "recipes")
        val dates = mutableSetOf<LocalDate>()
        val ids = mutableSetOf<Long>()
        return db.list("diary").mapIndexed { index, value ->
            val field = "diary[$index]"
            val row = value as? JsonObject ?: throw InvalidBackup(field)
            if (!ids.add(row.id(field))) throw InvalidBackup("$field.id")
            val stamp = (row["dateTime"] as? JsonPrimitive)?.content.orEmpty()
            val date = try {
                require(datePattern.matches(stamp))
                LocalDate.parse(stamp.take(10)).also { require(it.year > 0) }
            } catch (_: Exception) {
                throw InvalidBackup("$field.dateTime")
            }
            if (!dates.add(date)) throw InvalidBackup("$field.dateTime")
            val sums = mutableMapOf<String, Long>()
            val counts = mutableMapOf<String, Int>()
            var intake = 0
            var expenditure = 0L
            for ((i, item) in row.list("items", field).withIndex()) {
                val path = "$field.items[$i]"
                val entry = item as? JsonObject ?: throw InvalidBackup(path)
                val products = when (entry["type"]) {
                    null, JsonPrimitive("food") -> foods
                    JsonPrimitive("recipe") -> recipes
                    else -> throw InvalidBackup("$path.type")
                }
                val product = products[entry.id(path)] ?: throw InvalidBackup("$path.id")
                val portion = decimal(entry["portion"], "$path.portion")
                if (portion <= 0) throw InvalidBackup("$path.portion")
                val quantity = decimal(entry["quantity"], "$path.quantity")
                val factor = portion / product.portion * quantity
                if (!factor.isFinite() || abs(factor) > 1e9) throw InvalidBackup("$path.quantity")
                if (quantity == 0.0) continue
                val energy = product.nutrition[Nutrients.ENERGY]
                if (quantity < 0 && energy == null) throw InvalidBackup("$path.quantity")
                val burned = energy != null && energy * factor < 0
                if (!burned) intake++
                for ((name, amount) in product.nutrition) {
                    val raw = amount * factor
                    if (!raw.isFinite() || abs(raw) > 1e10) throw InvalidBackup("$path.nutrition")
                    // Match Waistline's Math.round per entry (ties towards positive infinity).
                    val cents = floor(raw * 100.0 + 0.5).toLong()
                    if (burned) {
                        if (name == Nutrients.ENERGY) expenditure -= cents
                    } else if (raw >= 0.0) {
                        sums[name] = (sums[name] ?: 0L) + cents
                        counts[name] = (counts[name] ?: 0) + 1
                    }
                }
            }
            DiaryDay(date, sums.mapValues { it.value / 100.0 },
                counts.filterValues { it < intake }.keys, intake, expenditure / 100.0)
        }.sortedBy(DiaryDay::date)
    }

    private fun products(db: JsonObject, list: String): Map<Long, Product> = buildMap {
        db.list(list).forEachIndexed { index, value ->
            val path = "$list[$index]"
            val row = value as? JsonObject ?: throw InvalidBackup(path)
            val id = row.id(path)
            if (id in this) throw InvalidBackup("$path.id")
            val portion = decimal(row["portion"], "$path.portion")
            if (portion <= 0.0) throw InvalidBackup("$path.portion")
            val nutrition = when (val raw = row["nutrition"]) {
                null -> JsonObject(emptyMap())
                is JsonObject -> raw
                else -> throw InvalidBackup("$path.nutrition")
            }
            val values = mutableMapOf<String, Double>()
            for ((name, raw) in nutrition) {
                if (raw == JsonNull || raw == JsonPrimitive("")) continue
                if (name.isBlank() || name.length > 128) throw InvalidBackup("$path.nutrition")
                val amount = decimal(raw, "$path.nutrition")
                if (name == "calories") {
                    // Prefer the stored kJ amount if present. Never add both representations.
                    values.putIfAbsent(Nutrients.ENERGY, amount * Nutrients.KJ_PER_KCAL)
                } else {
                    values[name] = amount
                }
            }
            put(id, Product(portion, values))
        }
    }

    private fun JsonObject.list(key: String, prefix: String = "") =
        this[key] as? JsonArray ?: throw InvalidBackup(if (prefix.isEmpty()) key else "$prefix.$key")

    private fun JsonObject.id(path: String) =
        (this["id"] as? JsonPrimitive)?.content?.toLongOrNull()?.takeIf { it in 1..9007199254740991L }
            ?: throw InvalidBackup("$path.id")

    fun decimal(raw: JsonElement?, path: String): Double {
        val text = (raw as? JsonPrimitive)?.content?.trim()
        if (text == null || text.length !in 1..40 || !numberPattern.matches(text)) throw InvalidBackup(path)
        return text.toDoubleOrNull()?.takeIf { it.isFinite() && abs(it) <= 1e10 } ?: throw InvalidBackup(path)
    }
}
