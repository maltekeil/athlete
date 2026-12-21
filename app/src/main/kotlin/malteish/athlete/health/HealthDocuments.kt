package malteish.athlete.health

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.data.*
import malteish.waistline.Waistline

private const val BLOCK = 256 * 1024
internal const val DOCUMENT_LIMIT = 48 * MIB
private const val MAIN = "data"
private const val PHOTO = "photo"
private const val FORMAT = "1"

internal fun chunks(
    origin: String, section: String, id: String, bytes: ByteArray, updated: Long,
): List<HealthDocumentEntity> {
    require(bytes.size in 1..DOCUMENT_LIMIT)
    val digest = bytes.hexDigest()
    val count = (bytes.size + BLOCK - 1) / BLOCK
    return List(count) { i ->
        HealthDocumentEntity(origin, section, id, i, count, digest,
            bytes.copyOfRange(i * BLOCK, minOf(bytes.size, (i + 1) * BLOCK)), updated)
    }
}

internal fun List<HealthDocumentEntity>.contents(): ByteArray {
    val first = first()
    require(size == first.parts && size in 1..DOCUMENT_LIMIT / BLOCK)
    val output = ByteArray(sumOf { it.content.size })
    var offset = 0
    for ((i, row) in withIndex()) {
        require(row.part == i && row.parts == size && row.digest == first.digest &&
            row.content.size in 1..BLOCK && (i == lastIndex || row.content.size == BLOCK))
        row.content.copyInto(output, offset)
        offset += row.content.size
    }
    require(output.hexDigest() == first.digest)
    return output
}

/** One selected profile or one diary. A separate snapshot of the field definitions travels with every session. */
sealed class HealthDocument(val origin: String, val zone: ZoneId) {
    class Diary(val data: WaistlineData, zone: ZoneId) : HealthDocument(Origins.WAISTLINE, zone)
    class Scale(val archive: ScaleArchive, zone: ZoneId) : HealthDocument(Origins.OPEN_SCALE, zone)
    class Own(val log: BodyLog) : HealthDocument(Origins.LOCAL, ZoneId.of("UTC"))

    fun rows(now: Instant) = when (this) {
        is Diary -> data.rows(zone, now)
        is Scale -> archive.data.rows(zone, now)
        is Own -> log.rows(now)
    }

    val dates: List<LocalDate> get() = when (this) {
        is Diary -> data.days.map { it.date }
        is Scale -> archive.data.events.map { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
        is Own -> log.current.filterNot { it.draft }.map { Instant.ofEpochMilli(it.time).atZone(ZoneId.of(it.zoneId)).toLocalDate() }
    }

    fun entities(updated: Long): List<HealthDocumentEntity> = buildList {
        val content = when (val current = this@HealthDocument) {
            is Diary -> current.data.export()
            is Scale -> {
                current.archive.checked().data.profiles.single()
                for ((name, bytes) in current.archive.photos) addAll(chunks(origin, PHOTO, name, bytes, updated))
                current.archive.data.encode()
            }
            is Own -> current.log.encode()
        }
        addAll(chunks(origin, MAIN, "$FORMAT/${zone.id}", content, updated))
    }

    companion object {
        fun decode(rows: List<HealthDocumentEntity>): HealthDocument? {
            if (rows.isEmpty()) return null
            val first = rows.first()
            require(rows.all { it.origin == first.origin && it.updated == first.updated &&
                it.section in setOf(MAIN, PHOTO) && it.content.size in 1..BLOCK })
            require(rows.sumOf { it.content.size.toLong() } <= DOCUMENT_LIMIT + MAX_IMAGE_BYTES)
            val main = rows.filter { it.section == MAIN }
            val key = main.map { it.id }.distinct().single()
            require(key.startsWith("$FORMAT/"))
            val zone = ZoneId.of(key.substringAfter('/'))
            val content = main.contents()
            val images = rows.filter { it.section == PHOTO }
            require(images.isEmpty() || first.origin == Origins.OPEN_SCALE)
            return when (first.origin) {
                Origins.WAISTLINE -> {
                    val raw = Waistline.document(content.inputStream())
                    val data = WaistlineData.checked(raw)
                    Diary(data, zone)
                }
                Origins.OPEN_SCALE -> {
                    val data = ScaleData.decode(content)
                    data.profiles.single()
                    val photos = images.groupBy { it.id }.mapValues { it.value.contents() }
                    Scale(ScaleArchive(data, photos).checked(), zone)
                }
                Origins.LOCAL -> Own(BodyLog.decode(content))
                else -> error("Unknown document")
            }
        }
    }
}

suspend fun HealthDao.document(origin: String) = HealthDocument.decode(documents(origin))

internal fun nextUpdate(expected: Long?, now: Instant): Long =
    maxOf(Math.addExact(expected ?: 0L, 1L), now.toEpochMilli())

suspend fun HealthDao.storeDocument(
    doc: HealthDocument, expected: Long?, activate: Boolean, now: Instant = Instant.now(),
) {
    val updated = nextUpdate(expected, now)
    val rows = doc.rows(Instant.ofEpochMilli(updated))
    val markers = rows.map { HealthReadEntity(it.area.name, it.origin, it.date.toString(), it.zone.id, updated) }.toMutableList()
    if (doc is HealthDocument.Diary) {
        for (day in doc.data.days) markers += HealthReadEntity(Area.NUTRITION.name, doc.origin, day.date.toString(), doc.zone.id, updated)
    }
    val distinct = markers.distinctBy { it.area to it.day }
    val activateAreas = if (activate) distinct.map { Area.valueOf(it.area) }.distinct() else emptyList()
    val sources = activateAreas.map { area ->
        Source(area, BEGINNING, doc.origin, if (doc is HealthDocument.Own) ZoneId.systemDefault() else doc.zone).entity()
    }
    replaceDocuments(doc.origin, expected, doc.entities(updated), rows.map(Reading::entity), distinct, sources)
}

suspend fun HealthDao.storeSummary(
    summary: NutritionImport, zone: ZoneId, expected: Long?, activate: Boolean, now: Instant = Instant.now(),
) {
    require(summary.details == null && summary.days.isNotEmpty())
    val updated = nextUpdate(expected, now)
    val origin = Origins.WAISTLINE
    val rows = nutritionRows(summary.days, zone, Instant.ofEpochMilli(updated), summary.units)
    val markers = summary.days.map { HealthReadEntity(Area.NUTRITION.name, origin, it.date.toString(), zone.id, updated) }
    val source = if (activate) Source(Area.NUTRITION, BEGINNING, origin, zone).entity() else null
    updateDays(origin, expected, rows.map(Reading::entity), markers, source)
}

suspend fun HealthDao.eraseFile(origin: String, expected: Long?) {
    require(origin in setOf(Origins.WAISTLINE, Origins.OPEN_SCALE, Origins.LOCAL))
    replaceDocuments(origin, expected, emptyList(), emptyList(), emptyList(), emptyList())
}
