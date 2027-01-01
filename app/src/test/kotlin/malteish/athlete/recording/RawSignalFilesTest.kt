package malteish.athlete.recording

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.Writer
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import malteish.athlete.backup.DatabaseDump
import malteish.athlete.backup.RawSnapshot
import malteish.athlete.data.DELETE_RAW_CHANNEL_SQL
import malteish.athlete.data.HrSampleEntity
import malteish.athlete.ui.strength.CoachExport
import malteish.athlete.ui.strength.ecg
import org.junit.After
import org.junit.Test

class RawSignalFilesTest {
    private val files = Files.createTempDirectory("signals").toFile()
    private val id = "session1"

    @After fun cleanUp() { files.deleteRecursively() }

    private fun create(channel: RawChannel, torn: Boolean = false): RawSignalFile {
        val header = RawStreamCodec.encodeHeader(mapOf(
            "channel" to channel.key, "codec" to RawStreamCodec.CODEC, "unit" to channel.unit, "sampleRateHz" to "50",
        ))
        val axes = listOf(intArrayOf(-31, 0), intArrayOf(127, -128), intArrayOf(500, 3000)).take(channel.axes)
        fun packet(ms: Long) = RawStreamCodec.encodeFrame(
            RawFrame(42, -4L, ms, longArrayOf(9007199254740993L, 9007199254740994L), axes),
        )
        val target = File(files, "raw/$id/${channel.key}.athraw")
        target.parentFile!!.mkdirs()
        target.writeBytes(header + packet(2000) + packet(2000) + packet(2001))
        if (torn) target.appendBytes(packet(2002).dropLast(1).toByteArray())
        return RawSignalFile.list(files, id).single { it.channel == channel }
    }

    @Test fun coachEcgRebasesSensorClockAndOmitsPacketsBeyondEditedEnd() = runTest {
        val file = create(RawChannel.ECG)
        val export = CoachExport(files)
        export.ecg(files, file, 1, 1000, 2000)
        val csv = File(files, "ecg-1.csv").readLines()
        assertEquals(4L, export.counts["ecg-1.csv"])
        assertEquals("session,sensor_offset_ns,ecg_uV", csv.first())
        assertEquals(listOf("1,0,-31", "1,1,0", "1,0,-31", "1,1,0"), csv.drop(1))
    }

    @Test fun physicalFramesRetainDuplicatesAxesNanosecondsAndTheEditedEndIsInclusive() = runTest {
        val file = create(RawChannel.ACC)
        val out = StringBuilder()
        file.open(files).use { assertTrue(RawSignalCsv.frames(out, it, file, 2000)) }
        val csv = out.toString().trimEnd().lines()
        assertEquals(7, csv.size)
        assertTrue(csv.first().contains("sensor_ns,x_mG,y_mG,z_mG"))
        assertEquals("42,1970-01-01T00:00:02Z,2000,-4,false,0,0,9007199254740993,-31,127,500,50,,,", csv[1])
        assertTrue(csv[3].contains(",false,1,0,"))
        assertTrue(csv[6].contains(",true,2,1,9007199254740994,0,-128,3000,"))
        file.open(files).use { assertFalse(RawSignalCsv.frames(StringBuilder(), it, file, 2000, file.bytes + 1)) }
    }

    @Test fun tornTailIsReportedAndWrongChannelIsRejected() = runTest {
        val file = create(RawChannel.ECG, torn = true)
        val out = StringBuilder()
        file.open(files).use { assertFalse(RawSignalCsv.frames(out, it, file, 2000)) }
        assertEquals(7, out.toString().trimEnd().lines().size)
        assertTrue(out.contains("ecg_uV"))
        assertFailsWith<IllegalArgumentException> {
            file.open(files).use { RawSignalCsv.frames(out, it, file.copy(channel = RawChannel.ACC), 2000) }
        }
    }

    @Test fun longFileStartsWritingBeforeReadingTheSecondHalf() = runTest {
        val source = create(RawChannel.ECG)
        val packet = RawStreamCodec.encodeFrame(RawFrame(43, 0, 3000, longArrayOf(123), listOf(intArrayOf(-8))))
        java.io.FileOutputStream(File(files, source.path), true).use { out -> repeat(4096) { out.write(packet) } }
        val file = RawSignalFile.list(files, id).single()
        var lines = 0
        val sink = object : Writer() {
            override fun write(chars: CharArray, off: Int, len: Int) {
                for (i in off until off + len) if (chars[i] == '\n') lines++
            }
            override fun flush() = Unit
            override fun close() = Unit
        }
        val stream = object : FilterInputStream(file.open(files)) {
            var consumed = 0L
            override fun read(bytes: ByteArray, off: Int, len: Int): Int {
                val read = super.read(bytes, off, len)
                if (read > 0) consumed += read
                if (consumed > file.bytes / 2) assertTrue(lines > 1)
                return read
            }
        }
        stream.use { assertTrue(RawSignalCsv.frames(sink, it, file, 3000)) }
        assertEquals(4096 + 6 + 1, lines)
    }

    @Test fun rrPagesRemainOrderedAndIncludeEveryTickFromPacketsAfterTheEditedEnd() = runTest {
        val out = StringBuilder()
        val cursors = mutableListOf<Long>()
        RawSignalCsv.rr(out, 256000L) { after, limit ->
            cursors.add(after)
            assertTrue(limit in 1..256)
            (1L..513L).asSequence().filter { it > after }.take(limit).map { seq ->
                HrSampleEntity(id, seq, seq * 1000, -seq, 90, encodeRr(intArrayOf(1, 1024, 65535)), null)
            }.toList()
        }
        assertEquals(listOf(Long.MIN_VALUE, 256L, 512L), cursors)
        val rows = out.toString().trimEnd().lines()
        assertEquals(1 + 513 * 3, rows.size)
        assertTrue(rows[1].endsWith(",1,0.9765625,90,"))
        assertTrue(rows[256 * 3].contains(",256000,-256,false,2,"))
        assertTrue(rows[257 * 3].contains(",257000,-257,true,2,"))
        assertTrue(rows.last().endsWith(",65535,63999.0234375,90,"))
    }

    @Test fun afterInterruptionBothSnapshotsPassRestoreChecksAndOnlyOneFileDisappearsOnRetry() = runTest {
        val ecg = create(RawChannel.ECG)
        val acc = create(RawChannel.ACC)
        BundledSQLiteDriver().open(":memory:").use { db ->
            db.execSQL("CREATE TABLE session(id TEXT PRIMARY KEY)")
            db.execSQL("INSERT INTO session VALUES ('$id')")
            db.execSQL("CREATE TABLE hr_sample(session_id TEXT, rr_1024 BLOB)")
            db.execSQL("INSERT INTO hr_sample VALUES ('$id', x'0004')")
            db.execSQL("CREATE TABLE raw_stream(session_id TEXT, channel TEXT, file_name TEXT, byte_count INTEGER)")
            for (file in listOf(ecg, acc)) {
                db.execSQL("INSERT INTO raw_stream VALUES ('$id', '${file.channel.key}', '${file.path}', ${file.bytes})")
            }
            fun detach(session: String, channel: String, path: String) {
                db.prepare(DELETE_RAW_CHANNEL_SQL).use {
                    it.bindText(1, session)
                    it.bindText(2, channel)
                    it.bindText(3, path)
                    it.step()
                }
            }
            fun snapshot(): List<String> {
                val raw = RawSnapshot.capture(files, setOf(id), DatabaseDump.rawFileLengths(db))
                assertNull(DatabaseDump.restoreProblem(db, raw.paths.toSet()))
                for (path in raw.paths) raw.open(files, path).use { assertEquals(File(files, path).length(), it.readBytes().size.toLong()) }
                return raw.paths
            }
            assertFailsWith<IOException> {
                ecg.remove(files) { session, key, path ->
                    detach(session, key, path)
                    throw IOException("interrupted after database commit")
                }
            }
            assertEquals(listOf(acc.path, ecg.path), snapshot())
            val remaining = RawSignalFile.list(files, id)
            assertEquals(2, remaining.size)
            remaining.single { it.channel == RawChannel.ECG }.remove(files) { session, key, path -> detach(session, key, path) }
            assertEquals(listOf(acc.path), snapshot())
            assertEquals(listOf(acc), RawSignalFile.list(files, id))
            db.prepare("SELECT hex(rr_1024) FROM hr_sample JOIN session ON session_id=id").use {
                assertTrue(it.step())
                assertEquals("0004", it.getText(0))
            }
        }
    }

    @Test fun refuseTraversalChangedFileAndFailedDatabaseCommit() = runTest {
        val file = create(RawChannel.ECG)
        assertFailsWith<IllegalArgumentException> { RawSignalFile.list(files, "../$id") }
        assertFailsWith<IOException> { file.remove(files) { _, _, _ -> throw IOException("transaction failed") } }
        assertEquals(file, RawSignalFile.list(files, id).single())
        File(files, file.path).appendBytes(byteArrayOf(0))
        assertFailsWith<IllegalStateException> { file.remove(files) { _, _, _ -> throw AssertionError("stale confirmation") } }
        assertTrue(File(files, file.path).exists())
    }
}
