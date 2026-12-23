package malteish.athlete.health

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.data.HealthDao

enum class TransferKind(val origin: String, val mime: String) {
    DAY_TOTALS(Origins.WAISTLINE, "application/json"),
    DIARY(Origins.WAISTLINE, "application/json"),
    SCALE(Origins.OPEN_SCALE, "application/zip"),
}

data class TransferProfile(
    val id: Long, val name: String, val count: Int, val first: LocalDate?, val last: LocalDate?,
    val photos: Int, val goals: Int, val inherited: Int,
)

data class FileReview(
    val uri: Uri, val kind: TransferKind, val fingerprint: String, val previous: Long?,
    val zone: ZoneId, val profiles: List<TransferProfile>, val counts: List<Int> = emptyList(),
    val omitted: Int = 0, val sensitive: Boolean = false, val emptyDays: Int = 0,
)

data class FileStatus(
    val origin: String, val version: Long?, val last: String?, val lastDetail: LocalDate?,
    val detailsAt: Long?, val newer: Int, val latestMeasurement: String?, val profile: String? = null,
    val entries: Int = 0, val photos: Int = 0, val goals: Int = 0, val zones: String? = null,
    val trials: Int = 0, val trialsVersion: Long? = null,
)

internal fun ScaleData.profile(zone: ZoneId): TransferProfile {
    val profile = profiles.single()
    val days = events.map { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
    return TransferProfile(profile.id, profile.name, events.size, days.minOrNull(), days.maxOrNull(), photos.size,
        goals.size, values.count { it.inherited })
}

suspend fun HealthDao.fileStatus(origin: String): FileStatus {
    val version = fileVersion(origin)
    val main = primaryDocument(origin)
    val area = if (origin == Origins.OPEN_SCALE) Area.WEIGHT else Area.NUTRITION
    val newer = if (main.isEmpty()) 0 else newerReadCount(origin, area.name, main.first().updated)
    val initial = FileStatus(origin, version, lastDay(origin), null, main.firstOrNull()?.updated,
        newer, latestDay(area.name), zones = main.firstOrNull()?.id?.substringAfter('/'))
    return when {
        main.isEmpty() -> initial
        origin == Origins.OPEN_SCALE -> {
            val scale = ScaleData.decode(main.contents())
            val profile = scale.profile(ZoneId.of(initial.zones))
            val own = documents(Origins.LOCAL)
            val local = (HealthDocument.decode(own) as? HealthDocument.Own)?.log
            initial.copy(lastDetail = profile.last, profile = profile.name, entries = profile.count, photos = profile.photos,
                goals = profile.goals, trials = local?.current?.count { !it.draft } ?: 0,
                trialsVersion = own.firstOrNull()?.updated)
        }
        else -> {
            val diary = (HealthDocument.decode(main) as HealthDocument.Diary).data
            initial.copy(lastDetail = diary.days.lastOrNull()?.date, entries = diary.days.size)
        }
    }
}

private fun readDiary(input: InputStream, full: Boolean): Pair<String, NutritionImport> {
    val hash = MessageDigest.getInstance("SHA-256")
    val parsed = readNutrition(DigestInputStream(input, hash), full)
    return hash.digest().toHexString() to parsed
}

internal fun ContentResolver.openHealth(uri: Uri): InputStream {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    return checkNotNull(openInputStream(uri))
}

/** The day zone for a file of [origin]: the one its stored data was imported with, otherwise the device's. */
internal suspend fun HealthDao.importZone(origin: String, device: ZoneId = ZoneId.systemDefault()): ZoneId =
    (primaryDocument(origin).firstOrNull()?.id?.substringAfter('/') ?: lastReadZone(origin))?.let(ZoneId::of) ?: device

internal suspend fun HealthDao.reviewFile(
    cache: File, resolver: ContentResolver, uri: Uri, kind: TransferKind,
): FileReview {
    val zone = importZone(kind.origin)
    val expected = fileVersion(kind.origin)
    return resolver.openHealth(uri).use { input ->
        if (kind == TransferKind.SCALE) {
            val (digest, archive) = ScaleArchive.read(cache, input, metadataOnly = true)
            val choices = archive.data.profiles.map { archive.data.select(it.id).profile(zone) }
            FileReview(uri, kind, digest, expected, zone, choices)
        } else {
            val (digest, food) = readDiary(input, kind == TransferKind.DIARY)
            val range = TransferProfile(0, "", food.days.size, food.days.firstOrNull()?.date, food.days.lastOrNull()?.date, 0, 0, 0)
            if (kind == TransferKind.DAY_TOTALS) require(food.days.isNotEmpty())
            FileReview(uri, kind, digest, expected, zone, listOf(range), food.counts, food.omittedFields,
                food.containsPrivateSettings, food.days.count { it.values.isEmpty() })
        }
    }
}

internal suspend fun HealthDao.acceptFile(
    cache: File, resolver: ContentResolver, review: FileReview, profileId: Long,
    activate: Boolean, checkIdle: suspend () -> Unit,
) {
    require(review.profiles.any { it.id == profileId })
    resolver.openHealth(review.uri).use { input ->
        if (review.kind == TransferKind.SCALE) {
            val archive = ScaleArchive.read(cache, input, profileId, review.fingerprint).second
            checkIdle()
            storeDocument(HealthDocument.Scale(archive, review.zone), review.previous, activate)
        } else {
            val (digest, food) = readDiary(input, review.kind == TransferKind.DIARY)
            require(digest == review.fingerprint)
            checkIdle()
            val details = food.details
            if (details != null) storeDocument(HealthDocument.Diary(details, review.zone), review.previous, activate)
            else storeSummary(food, review.zone, review.previous, activate)
        }
    }
}

/** Create, validate and hash the result privately before opening the destination. Verify the actual saved bytes. */
internal fun writeVerified(cache: File, resolver: ContentResolver, target: Uri, prepare: (File) -> Unit): Boolean {
    require(target.scheme == ContentResolver.SCHEME_CONTENT)
    return staged(cache) { dir ->
        val file = File(dir, "result")
        prepare(file)
        val expected = MessageDigest.getInstance("SHA-256")
        checkNotNull(resolver.openOutputStream(target, "wt")).use { out ->
            file.inputStream().use { DigestInputStream(it, expected).copyTo(out) }
        }
        val actual = MessageDigest.getInstance("SHA-256")
        try {
            val bytes = resolver.openHealth(target).use {
                DigestInputStream(it, actual).copyBounded(object : java.io.OutputStream() {
                    override fun write(b: Int) = Unit
                    override fun write(b: ByteArray, off: Int, len: Int) = Unit
                }, file.length())
            }
            bytes == file.length() && actual.digest().contentEquals(expected.digest())
        } catch (_: Exception) { false }
    }
}

internal suspend fun HealthDao.exportFile(
    cache: File, resolver: ContentResolver, target: Uri, status: FileStatus, includeTrials: Boolean,
): Boolean {
    check(fileVersion(status.origin) == status.version)
    val doc = requireNotNull(document(status.origin))
    val body = if (includeTrials) {
        check(status.trialsVersion != null && doc is HealthDocument.Scale)
        val own = documents(Origins.LOCAL)
        check(own.firstOrNull()?.updated == status.trialsVersion)
        (HealthDocument.decode(own) as HealthDocument.Own).log
    } else null
    // Verify both immutable snapshots match the preview before opening the destination.
    check(fileVersion(status.origin) == status.version)
    if (includeTrials) check(documentVersion(Origins.LOCAL) == status.trialsVersion)
    return writeVerified(cache, resolver, target) { file ->
        when (doc) {
            is HealthDocument.Scale -> {
                val archive = if (body == null) doc.archive else doc.archive.copy(data = doc.archive.data.withTrials(body))
                file.outputStream().use { archive.write(cache, it) }
                val check = file.inputStream().use { ScaleArchive.read(cache, it).second }
                require(check.data == archive.data && check.photos.keys == archive.photos.keys)
                require(check.photos.all { (key, photo) -> photo.contentEquals(archive.photos[key]) })
            }
            is HealthDocument.Diary -> {
                file.writeBytes(doc.data.export())
                val result = file.inputStream().use { readNutrition(it, full = true) }
                require(result.details?.document == doc.data.document)
            }
            else -> error("No return format")
        }
    }
}
