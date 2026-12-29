package malteish.athlete.sensor

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** One ID per attempt. Updating its snapshot neither consumes a new slot nor extends its lifetime. */
internal class TreadmillAttempt(val scan: Boolean, val started: Long = System.currentTimeMillis()) {
    val name = "$started-${if (scan) "scan" else "connection"}-${UUID.randomUUID()}"
}

/** Used serially on IO. Only the shortcut's already redacted reports enter this private directory. */
internal class TreadmillArchive(private val directory: File) {
    companion object {
        const val LIFETIME_MS = 24 * 60 * 60 * 1000L
        private const val MAX_BYTES = 512 * 1024
    }

    private fun files(): List<File> = if (!directory.exists()) emptyList() else checkNotNull(directory.listFiles()).toList()

    private fun fresh(start: Long, now: Long) = now - start in 0 until LIFETIME_MS

    private fun retained(now: Long): List<File> {
        val scans = mutableListOf<File>()
        val connections = mutableListOf<File>()
        for (file in files().sortedByDescending { it.name.substringBefore('-').toLongOrNull() }) {
            val name = file.name.split('-', limit = 3)
            val start = name.first().toLongOrNull()
            val keep = when {
                start == null || !fresh(start, now) || file.length() !in 1L..MAX_BYTES.toLong() -> false
                name.getOrNull(1) == "scan" && scans.size < 12 -> scans.add(file)
                name.getOrNull(1) == "connection" && connections.size < 3 -> connections.add(file)
                else -> false
            }
            // Also removes any unfinished temporary file after process death.
            if (!keep) Files.deleteIfExists(file.toPath())
        }
        return scans + connections
    }

    fun available(now: Long): Boolean = retained(now).isNotEmpty()

    fun write(attempt: TreadmillAttempt, report: String, now: Long): Boolean {
        if (fresh(attempt.started, now)) {
            check(directory.mkdirs() || directory.isDirectory)
            val temporary = File(directory, "writing")
            val bytes = report.toByteArray()
            check(bytes.size in 1..MAX_BYTES)
            try {
                temporary.writeBytes(bytes)
                Files.move(
                    temporary.toPath(), File(directory, attempt.name).toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
                )
            } finally {
                Files.deleteIfExists(temporary.toPath())
            }
        }
        return available(now)
    }

    fun export(now: Long): String = retained(now).joinToString("\n---\n") { it.readText() }

    fun clear() {
        for (file in files()) Files.deleteIfExists(file.toPath())
    }
}
