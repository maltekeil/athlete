package malteish.athlete.health

import java.io.*
import java.nio.file.Files
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.*

const val MIB = 1024 * 1024
internal const val MAX_ARCHIVE = 128 * MIB
internal const val MAX_IMAGE_BYTES = 32 * MIB
private const val DB = "openScale.db"
private const val IMAGES = "images/"

internal fun InputStream.copyBounded(out: OutputStream, limit: Long): Long {
    val buffer = ByteArray(32 * 1024)
    var total = 0L
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        require(total <= limit && n != 0)
        out.write(buffer, 0, n)
    }
    return total
}

internal fun ByteArray.hexDigest() = MessageDigest.getInstance("SHA-256").digest(this).toHexString()

internal inline fun <T> staged(cache: File, operation: (File) -> T): T {
    val directory = Files.createTempDirectory(cache.toPath(), "athlete-health-").toFile()
    return try { operation(directory) } finally { directory.deleteRecursively() }
}

data class ScaleArchive(val data: ScaleData, val photos: Map<String, ByteArray>) {
    fun checked() = apply {
        data.checked()
        require(data.photos == photos.keys)
        require(photos.values.sumOf { it.size.toLong() } <= MAX_IMAGE_BYTES)
        for (bytes in photos.values) require(bytes.size in 4..(12 * MIB) &&
            bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte())
    }

    fun select(id: Long): ScaleArchive {
        val subset = data.select(id)
        val needed = subset.photos
        return ScaleArchive(subset, photos.filterKeys { it in needed }).checked()
    }

    fun write(cache: File, output: OutputStream) = staged(cache) { dir ->
        checked()
        val file = File(dir, DB)
        ScaleDatabase.write(file, data)
        require(file.length() <= 64 * MIB)
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            zip.putNextEntry(ZipEntry(DB))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            for ((name, bytes) in photos) {
                zip.putNextEntry(ZipEntry(IMAGES + name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    companion object {
        /** Android recreates shared memory. Only the main database and its committed WAL are opened. */
        fun read(cache: File, input: InputStream, selected: Long? = null, expected: String? = null,
            metadataOnly: Boolean = false): Pair<String, ScaleArchive> =
            staged(cache) { dir ->
                val source = File(dir, "source.zip")
                val hash = MessageDigest.getInstance("SHA-256")
                source.outputStream().use { DigestInputStream(input, hash).copyBounded(it, MAX_ARCHIVE.toLong()) }
                val fingerprint = hash.digest().toHexString()
                require(expected == null || fingerprint == expected)
                ZipFile(source).use { zip ->
                    require(zip.size() in 1..4096)
                    val names = mutableSetOf<String>()
                    var size = 0L
                    for (entry in zip.entries()) {
                        val name = entry.name
                        require(names.add(name))
                        require(entry.size in 0L..(64L * MIB))
                        size += entry.size
                        require(size <= 192L * MIB)
                        when {
                            name == DB || name == "$DB-wal" ->
                                File(dir, name).outputStream().use { zip.extract(entry, it) }
                            name == "$DB-shm" || (name == IMAGES && entry.isDirectory) -> Unit
                            name.startsWith(IMAGES) && scaleImageName.matches(name.removePrefix(IMAGES)) ->
                                require(entry.size in 4..(12L * MIB))
                            else -> error("Invalid archive entry")
                        }
                    }
                    require(DB in names)
                    val all = ScaleDatabase.read(File(dir, DB))
                    val data = if (selected == null) all else all.select(selected)
                    val needed = data.photos.associateWith { name -> requireNotNull(zip.getEntry(IMAGES + name)) }
                    if (metadataOnly) return@staged fingerprint to ScaleArchive(data, emptyMap())
                    require(needed.values.sumOf { it.size } <= MAX_IMAGE_BYTES)
                    val photos = needed.mapValues { (_, entry) ->
                        val bytes = ByteArrayOutputStream(entry.size.toInt())
                        zip.extract(entry, bytes)
                        bytes.toByteArray()
                    }
                    fingerprint to ScaleArchive(data, photos).checked()
                }
            }

        private fun ZipFile.extract(entry: ZipEntry, output: OutputStream) {
            val check = CRC32()
            val n = CheckedInputStream(getInputStream(entry), check).use { it.copyBounded(output, entry.size) }
            require(n == entry.size && check.value == entry.crc)
        }
    }
}
