package malteish.athlete.health

import androidx.sqlite.*
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.*

/** Fixed schema for openScale 3.1.5. Input rows never supply SQL, column names or constraints. */
internal object ScaleDatabase {
    private const val IDENTITY = "c285ad2138273bc2052533462e1916e8"
    private const val ID = "INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"
    private const val INT = "INTEGER NOT NULL"
    private const val TEXT = "TEXT NOT NULL"
    private const val REAL = "REAL NOT NULL"
    private const val USER = "INTEGER NOT NULL REFERENCES User(id) ON DELETE CASCADE"
    private const val TYPE = "INTEGER NOT NULL REFERENCES MeasurementType(id) ON DELETE CASCADE"

    private val profiles = Table("User", ScaleProfile.serializer(), linkedMapOf(
        "id" to ID, "name" to TEXT, "icon" to TEXT, "birthDate" to INT, "gender" to TEXT,
        "heightCm" to REAL, "activityLevel" to TEXT, "useAssistedWeighing" to INT, "amputations" to TEXT,
    ))
    private val types = Table("MeasurementType", ScaleType.serializer(), linkedMapOf(
        "id" to ID, "identity" to TEXT, "name" to "TEXT", "color" to INT, "icon" to TEXT, "unit" to TEXT,
        "inputType" to TEXT, "displayOrder" to INT, "isDerived" to INT, "isEnabled" to INT, "isPinned" to INT,
        "isOnRightYAxis" to INT, "isInternal" to INT, "evaluationOverride" to "TEXT",
    ), unique = "identity")
    private val events = Table("Measurement", ScaleEvent.serializer(), linkedMapOf(
        "id" to ID, "userId" to USER, "timestamp" to INT, "source" to TEXT,
    ), indices = listOf("userId"), unique = "userId,timestamp")
    private val values = Table("MeasurementValue", ScaleValue.serializer(), linkedMapOf(
        "id" to ID, "measurementId" to "INTEGER NOT NULL REFERENCES Measurement(id) ON DELETE CASCADE",
        "typeId" to TYPE, "floatValue" to "REAL", "intValue" to "INTEGER", "textValue" to "TEXT",
        "dateValue" to "INTEGER", "inherited" to INT,
    ), indices = listOf("measurementId", "typeId"))
    private val goals = Table("user_goals", ScaleGoal.serializer(), linkedMapOf(
        "userId" to USER, "measurementTypeId" to TYPE, "goalValue" to REAL, "goalTargetDate" to "INTEGER",
        "startDate" to INT,
    ), indices = listOf("userId", "measurementTypeId"), constraint = ", PRIMARY KEY(userId,measurementTypeId)")

    private val json = Json { encodeDefaults = true }
    private val booleans = setOf("useAssistedWeighing", "isDerived", "isEnabled", "isPinned", "isOnRightYAxis",
        "isInternal", "inherited")

    private class Table<T>(
        val name: String, val serializer: KSerializer<T>, val columns: Map<String, String>,
        val indices: List<String> = emptyList(), val unique: String? = null, val constraint: String = "",
    ) {
        private val names = columns.keys.joinToString(",")
        fun write(db: SQLiteConnection, rows: List<T>) {
            val definition = columns.entries.joinToString(",") { "${it.key} ${it.value}" }
            db.execSQL("CREATE TABLE $name ($definition$constraint)")
            for (index in indices + listOfNotNull(unique)) {
                val kind = if (index == unique) "UNIQUE " else ""
                db.execSQL("CREATE ${kind}INDEX index_${name}_${index.replace(',', '_')} ON $name ($index)")
            }
            val placeholders = columns.keys.joinToString(",") { "?" }
            db.prepare("INSERT INTO $name ($names) VALUES ($placeholders)").use { st ->
                for (row in rows) {
                    val data = json.encodeToJsonElement(serializer, row).jsonObject
                    columns.keys.forEachIndexed { i, key ->
                        val value = data.getValue(key).jsonPrimitive
                        when {
                            value is JsonNull -> st.bindNull(i + 1)
                            key in booleans -> st.bindLong(i + 1, if (value.boolean) 1L else 0L)
                            value.isString -> st.bindText(i + 1, value.content)
                            value.longOrNull != null -> st.bindLong(i + 1, value.long)
                            else -> st.bindDouble(i + 1, value.double)
                        }
                    }
                    st.step()
                    st.reset()
                }
            }
        }

        fun read(db: SQLiteConnection): List<T> {
            val expected = columns.keys.toList()
            val found = db.prepare("PRAGMA table_xinfo($name)").use { st ->
                buildList { while (st.step()) { require(st.getLong(6) == 0L); add(st.getText(1)) } }
            }
            require(found.size == expected.size && found.toSet() == expected.toSet())
            return db.prepare("SELECT $names FROM $name ORDER BY rowid").use { st ->
                buildList {
                    while (st.step()) {
                        require(size < 200_000)
                        val row = buildJsonObject {
                            for ((i, key) in expected.withIndex()) {
                                val type = st.getColumnType(i)
                                val kind = columns.getValue(key)
                                when {
                                    type == SQLITE_DATA_NULL && "NOT NULL" !in kind -> put(key, JsonNull)
                                    key in booleans && type == SQLITE_DATA_INTEGER -> {
                                        val n = st.getLong(i)
                                        require(n in 0L..1L)
                                        put(key, n == 1L)
                                    }
                                    type == SQLITE_DATA_TEXT && kind.startsWith("TEXT") ->
                                        put(key, st.getText(i).also { require(it.length <= 1_000_000) })
                                    type == SQLITE_DATA_INTEGER && kind.startsWith("INTEGER") -> put(key, st.getLong(i))
                                    (type == SQLITE_DATA_INTEGER || type == SQLITE_DATA_FLOAT) && kind.startsWith("REAL") ->
                                        put(key, st.getDouble(i))
                                    else -> error("Invalid field type")
                                }
                            }
                        }
                        add(json.decodeFromJsonElement(serializer, row))
                    }
                }
            }
        }
    }

    private fun SQLiteConnection.verify() {
        prepare("PRAGMA user_version").use { require(it.step() && it.getLong(0) == 20L) }
        prepare("SELECT type, name, sql FROM sqlite_master WHERE type != 'index'").use { st ->
            val names = mutableSetOf<String>()
            while (st.step()) {
                require(st.getText(0) == "table" && !st.getText(2).contains("VIRTUAL", ignoreCase = true))
                names.add(st.getText(1))
            }
            require(names - setOf("sqlite_sequence", "android_metadata", "sqlite_stat1", "sqlite_stat4") ==
                setOf("User", "MeasurementType", "Measurement", "MeasurementValue", "user_goals", "room_master_table"))
        }
        prepare("SELECT identity_hash FROM room_master_table WHERE id=42").use { require(it.step() && it.getText(0) == IDENTITY) }
        prepare("PRAGMA integrity_check(1)").use { require(it.step() && it.getText(0) == "ok") }
        prepare("PRAGMA foreign_key_check").use { require(!it.step()) }
    }

    fun read(file: File): ScaleData = BundledSQLiteDriver().open(file.path).use { db ->
        db.execSQL("PRAGMA trusted_schema=OFF")
        db.execSQL("PRAGMA query_only=ON")
        db.verify()
        ScaleData(profiles.read(db), types.read(db), events.read(db), values.read(db), goals.read(db)).checked()
    }

    fun write(file: File, data: ScaleData) {
        data.checked()
        require(!file.exists())
        BundledSQLiteDriver().open(file.path).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE")
            profiles.write(db, data.profiles)
            types.write(db, data.types)
            events.write(db, data.events)
            values.write(db, data.values)
            goals.write(db, data.goals)
            db.execSQL("CREATE TABLE room_master_table(id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES(42,'$IDENTITY')")
            db.execSQL("PRAGMA user_version=20")
            db.execSQL("COMMIT")
            db.verify()
        }
    }
}
