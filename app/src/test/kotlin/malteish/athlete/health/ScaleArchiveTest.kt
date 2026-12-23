package malteish.athlete.health

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.HealthReadEntity
import org.junit.After
import org.junit.Test

class ScaleArchiveTest {
    private val cache = Files.createTempDirectory("health-test").toFile()
    private val profile = ScaleProfile(1, "Sample A", "IC_DEFAULT", 0, "FEMALE", 173.0, "MODERATE", false, "")
    private val weight = ScaleType(1, "builtin.weight", null, 0, "IC_WEIGHT", "KG", "FLOAT", 1, false,
        true, true, false, false, null)
    private val photo = "00000000-0000-0000-0000-000000000001.jpg"
    private val photo2 = "00000000-0000-0000-0000-000000000002.jpg"
    private val jpg = ByteArray(275_000) { 0x11 }.also {
        it[0] = 0xff.toByte(); it[1] = 0xd8.toByte()
        it[it.lastIndex - 1] = 0xff.toByte(); it[it.lastIndex] = 0xd9.toByte()
    }
    private val timestamp = Instant.parse("2026-03-29T00:30:00Z").toEpochMilli()
    private val data = ScaleData(
        listOf(profile, profile.copy(id = 2, name = "Other person")),
        listOf(weight, weight.copy(id = 2, identity = "builtin.water", unit = "PERCENT"),
            weight.copy(id = 3, identity = "builtin.image", unit = "NONE", inputType = "IMAGE")),
        listOf(ScaleEvent(10, 1, timestamp, "manual"), ScaleEvent(11, 1, timestamp + 86_400_000, "manual"),
            ScaleEvent(12, 2, timestamp, "manual")),
        listOf(ScaleValue(1, 10, 1, 82.0), ScaleValue(2, 10, 2, 50.0),
            ScaleValue(3, 10, 3, textValue = photo), ScaleValue(4, 11, 1, 82.0, inherited = true),
            ScaleValue(5, 12, 1, 57.0), ScaleValue(6, 12, 3, textValue = photo2)),
        listOf(ScaleGoal(1, 1, 79.0, null, timestamp), ScaleGoal(2, 1, 56.0, null, timestamp)),
    )
    private val archive = ScaleArchive(data, mapOf(photo to jpg, photo2 to jpg))
    private val zone = ZoneId.of("Europe/Berlin")
    private fun serialize(a: ScaleArchive): ByteArray = ByteArrayOutputStream().also { a.write(cache, it) }.toByteArray()
    private fun read(bytes: ByteArray, user: Long? = 1) = ScaleArchive.read(cache, bytes.inputStream(), user).second

    @After fun cleanUp() { cache.deleteRecursively() }

    @Test fun onlySelectedProfileReturnsWithGoalsPhotosCorrectionsAndRawAttempts() {
        val bytes = serialize(archive)
        val (digest, preview) = ScaleArchive.read(cache, bytes.inputStream(), metadataOnly = true)
        assertTrue(preview.photos.isEmpty())
        assertEquals(2, preview.data.profiles.size)
        val chosen = ScaleArchive.read(cache, bytes.inputStream(), 1, digest).second
        assertEquals(setOf(photo), chosen.photos.keys)
        assertEquals(data.select(1), chosen.data)
        val trial = Trials(Site("Caliper", side = "R"), listOf(8.0, 9.0, 8.5, 12.0, 10.0, 10.0, 8.0).map { Attempt(it) })
        val kg = Trials(Site("Weight", "kg", area = Area.WEIGHT), listOf(Attempt(78.0)))
        val own = BodyLog().save(BodySession(timestamp + 12345, zone.id, listOf(trial, kg)))
        val changed = chosen.data.correct(1, 80.0).deleteEvent(11).withTrials(own)
        val result = read(serialize(chosen.copy(data = changed)), user = null)
        assertEquals(changed, result.data)
        assertEquals(listOf(profile), result.data.profiles)
        assertEquals(1L, result.data.goals.single().userId)
        assertContentEquals(jpg, result.photos.getValue(photo))
        assertEquals(2, result.data.events.size)
        assertEquals(7, result.data.types.count { it.identity.startsWith("user.athlete_") })
        assertEquals(0.8, result.data.values.first { it.typeId > 3 }.floatValue)
        assertEquals(changed, changed.withTrials(own))
        assertEquals(listOf(80.0, 78.0), changed.rows(zone, Instant.EPOCH).filter { it.area == Area.WEIGHT }.map { it.value })
        assertEquals(40.0, changed.rows(zone, Instant.EPOCH).single { it.area == Area.WATER }.value)
        assertTrue(cache.listFiles()!!.isEmpty())
    }

    @Test fun noInheritedValueOrUnconfirmedSecondUserInAveragesAndConvertOriginalUnits() {
        assertFails { data.rows(zone, Instant.EPOCH) }
        val single = data.select(1)
        val lb = single.copy(types = single.types.map { if (it.id == 1L) it.copy(unit = "LB") else it })
        val rows = lb.rows(zone, Instant.EPOCH)
        assertEquals(82.0 * 0.45359237, rows.single { it.area == Area.WEIGHT }.value, 1e-8)
        assertEquals(41.0 * 0.45359237, rows.single { it.area == Area.WATER }.value, 1e-8)
        assertTrue(single.values.single { it.id == 4L }.inherited)
        assertFalse(single.correct(4, 83.0).values.single { it.id == 4L }.inherited)
    }

    @Test fun aFileKeepsTheZoneItWasFirstImportedWith() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
        try {
            val dao = db.healthDao()
            val device = ZoneId.of("Asia/Tokyo")
            assertEquals(device, dao.importZone(Origins.OPEN_SCALE, device))
            dao.storeDocument(HealthDocument.Scale(archive.select(1), zone), null, false)
            assertEquals(zone, dao.importZone(Origins.OPEN_SCALE, device))
            assertEquals(dao.fileStatus(Origins.OPEN_SCALE).zones, dao.importZone(Origins.OPEN_SCALE, device).id)
            // Day totals keep no document, only the zone of their days.
            assertEquals(device, dao.importZone(Origins.WAISTLINE, device))
            dao.updateDays(Origins.WAISTLINE, null, emptyList(), listOf(HealthReadEntity(Area.NUTRITION.name, Origins.WAISTLINE, "2026-03-29", zone.id, 1)), null)
            assertEquals(zone, dao.importZone(Origins.WAISTLINE, device))
        } finally { db.close() }
    }

    @Test fun archiveAndDocumentCannotLosePartsOrSwitchFilesAfterPreview() {
        val doc = HealthDocument.Scale(archive.select(1), zone)
        val rows = doc.entities(45)
        assertEquals(2, rows.count { it.section == "photo" })
        val decoded = HealthDocument.decode(rows) as HealthDocument.Scale
        assertContentEquals(jpg, decoded.archive.photos.getValue(photo))
        assertEquals(doc.archive.data, decoded.archive.data)
        assertFails { HealthDocument.decode(rows.drop(1)) }
        assertFails { HealthDocument.decode(rows.filterNot { it.section == "photo" }) }
        assertFails { HealthDocument.decode(rows.map { it.copy(digest = "wrong") }) }
        assertFails { HealthDocument.decode(rows + rows.first()) }
        assertFails { HealthDocument.decode(rows.mapIndexed { i, part -> part.copy(updated = i.toLong()) }) }
        val bytes = serialize(archive)
        assertFails { ScaleArchive.read(cache, bytes.inputStream(), 1, "changed") }
        assertFails { read(bytes, 999) }
        assertFails { read(bytes.copyOf(bytes.size / 2)) }
        assertFails { serialize(archive.copy(photos = mapOf(photo to jpg))) }
        assertTrue(cache.listFiles()!!.isEmpty())
    }

    private fun bundle(vararg parts: Pair<String, ByteArray>): ByteArray {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zip ->
            for ((name, bytes) in parts) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return buffer.toByteArray()
    }

    @Test fun onlyKnownVersionAndTablesAndConfinedPaths() {
        val main = File(cache, "base")
        ScaleDatabase.write(main, data)
        fun zip() = bundle("openScale.db" to main.readBytes(), "images/$photo" to jpg)
        assertFails { read(bundle("../outside" to byteArrayOf(1), "openScale.db" to main.readBytes())) }
        assertFails { read(bundle("openScale.db" to main.readBytes(), "images/../outside" to jpg)) }
        assertFails { read(bundle("openScale.db" to main.readBytes())) }
        BundledSQLiteDriver().open(main.path).use { it.execSQL("PRAGMA user_version=19") }
        assertFails { read(zip()) }
        BundledSQLiteDriver().open(main.path).use {
            it.execSQL("PRAGMA user_version=20")
            it.execSQL("CREATE VIEW extra AS SELECT * FROM User")
        }
        assertFails { read(zip()) }
        assertEquals(listOf(main), cache.listFiles()!!.toList())
    }

    @Test fun committedWalIncludedAndIrrelevantSharedMemoryIgnored() {
        val file = File(cache, "source")
        ScaleDatabase.write(file, data)
        BundledSQLiteDriver().open(file.path).use { db ->
            db.execSQL("PRAGMA journal_mode=WAL")
            db.execSQL("UPDATE MeasurementValue SET floatValue = 80.25 WHERE id=1")
            val zip = bundle("openScale.db" to file.readBytes(), "openScale.db-wal" to File(file.path + "-wal").readBytes(),
                "openScale.db-shm" to byteArrayOf(1, 2, 3), "images/$photo" to jpg)
            assertEquals(80.25, read(zip).data.values.first().floatValue)
        }
    }
}
