package malteish.athlete.recording

import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.time.Instant
import kotlin.math.roundToLong
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import malteish.athlete.data.HrSampleEntity
import malteish.athlete.hrv.rr1024ToMs

/** Only these two channels have deletable files. Never follow a path supplied by a database or backup. */
internal enum class RawChannel(val key: String, val unit: String, val axes: Int) {
    ECG("ecg", "uV", 1),
    ACC("acc", "mG", 3),
}

internal data class RawSignalFile(
    val id: String,
    val channel: RawChannel,
    val bytes: Long,
    val modified: Long,
) {
    val path: String get() = "raw/$id/${channel.key}.athraw"

    private fun checkedFile(filesDir: File): File {
        val file = resolve(filesDir, id, channel)
        check(file.isFile && file.length() == bytes && file.lastModified() == modified)
        return file
    }

    fun open(filesDir: File) = checkedFile(filesDir).inputStream()

    /**
     * Commit the metadata removal first. On process death between the two operations the valid file still
     * participates in RawSnapshot.capture, and [list] still offers it for export and a confirmed retry.
     * The opposite order would leave every subsequent backup pointing at a missing file.
     */
    suspend fun remove(filesDir: File, detach: suspend (String, String, String) -> Unit) {
        checkedFile(filesDir)
        detach(id, channel.key, path)
        check(checkedFile(filesDir).delete())
    }

    companion object {
        private fun resolve(filesDir: File, id: String, channel: RawChannel): File {
            require(id.isNotBlank() && id != "." && id != ".." && '/' !in id && '\\' !in id)
            val root = filesDir.canonicalFile
            val file = File(root, "raw/$id/${channel.key}.athraw")
            require(file.canonicalFile == file)
            return file
        }

        fun list(filesDir: File, id: String) = RawChannel.entries.mapNotNull { channel ->
            val file = resolve(filesDir, id, channel)
            if (file.isFile) RawSignalFile(id, channel, file.length(), file.lastModified()) else null
        }
    }
}

/** Streaming CSV of every recorded value, independent of the displayed table, filters and active spans. */
internal object RawSignalCsv {
    private const val PAGE_SIZE = 256
    private const val MAX_HEADER_BYTES = 64 * 1024
    private const val RECEIPT = "seq,received_utc,received_utc_ms,received_elapsed_ns,after_end"

    suspend fun rr(out: Appendable, endMs: Long, page: suspend (Long, Int) -> List<HrSampleEntity>) {
        out.append("$RECEIPT,index_in_packet,beat_utc,rr_1024_s,rr_ms,bpm,contact\n")
        var cursor = Long.MIN_VALUE
        while (true) {
            currentCoroutineContext().ensureActive()
            val packets = page(cursor, PAGE_SIZE)
            for (p in packets) {
                check(p.seq > cursor)
                cursor = p.seq
                val bytes = requireNotNull(p.rr1024)
                require(bytes.isNotEmpty() && bytes.size % 2 == 0)
                val values = decodeRr(bytes)
                var remaining = values.sumOf { rr1024ToMs(it) }
                val prefix = "${p.seq},${Instant.ofEpochMilli(p.utcMs)},${p.utcMs},${p.elapsedNs},${p.utcMs > endMs},"
                for ((i, ticks) in values.withIndex()) {
                    val ms = rr1024ToMs(ticks)
                    remaining -= ms
                    val beat = Instant.ofEpochMilli(p.utcMs - remaining.roundToLong())
                    out.append(prefix).append("$i,$beat,$ticks,$ms,${p.bpm},${p.contact ?: ""}\n")
                }
            }
            if (packets.size < PAGE_SIZE) break
        }
        check(cursor != Long.MIN_VALUE)
    }

    /** Keep duplicate sequences in file order. A lost tail may end exactly at a frame boundary. */
    suspend fun frames(
        out: Appendable, input: InputStream, file: RawSignalFile, endMs: Long, committedBytes: Long = 0,
    ): Boolean {
        val channel = file.channel
        val context = currentCoroutineContext()
        val stream = input.buffered()
        // The codec caps the frame size. Bound the header before asking it to decode the fields as well.
        stream.mark(RawStreamCodec.MAGIC.size + Int.SIZE_BYTES)
        val data = DataInputStream(stream)
        data.skipNBytes(RawStreamCodec.MAGIC.size.toLong())
        require(Integer.reverseBytes(data.readInt()) in 0..MAX_HEADER_BYTES)
        stream.reset()
        var frameNumber = 0L
        var settings = ""
        val valid = RawStreamCodec.visit(stream, file.bytes, onHeader = { header ->
            require(header["channel"] == channel.key && header["codec"] == RawStreamCodec.CODEC)
            require(header["unit"] == null || header["unit"] == channel.unit)
            settings = listOf("sampleRateHz", "resolutionBits", "rangeG", "channels").joinToString(",") { key ->
                val value = header[key].orEmpty()
                require(value.isEmpty() || value.split(',').all { it.toIntOrNull() != null })
                if (',' in value) "\"$value\"" else value
            }
            val axes = if (channel == RawChannel.ECG) "ecg_uV" else "x_mG,y_mG,z_mG"
            out.append("$RECEIPT,frame,index_in_frame,sensor_ns,$axes,sample_rate_hz,resolution_bits,range_g,channels\n")
        }) { frame ->
            context.ensureActive()
            require(frame.values.size == channel.axes && frame.sampleCount > 0)
            val stamp = Instant.ofEpochMilli(frame.receivedUtcMs)
            val prefix = "${frame.seq},$stamp,${frame.receivedUtcMs},${frame.receivedElapsedNs},${frame.receivedUtcMs > endMs},$frameNumber,"
            for (i in frame.sensorTimestampsNs.indices) {
                out.append(prefix).append(i.toString()).append(',').append(frame.sensorTimestampsNs[i].toString())
                for (axis in frame.values.indices) out.append(',').append(frame.values[axis][i].toString())
                out.append(',').append(settings).append('\n')
            }
            frameNumber++
        }
        check(frameNumber > 0)
        return valid == file.bytes && valid >= committedBytes
    }
}
