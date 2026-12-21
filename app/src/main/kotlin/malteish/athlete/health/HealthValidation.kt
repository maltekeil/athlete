package malteish.athlete.health

import androidx.sqlite.SQLiteConnection
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.data.HealthDocumentEntity
import malteish.waistline.Nutrients

/** Validate staged data without opening a service or depending on any current device grants. */
internal fun healthProblem(db: SQLiteConnection, tables: Set<String>): String? {
    val required = setOf("health_source", "health_value", "health_read", "health_document")
    if (tables.intersect(required).isEmpty()) return null // a pre-14 backup
    if (!tables.containsAll(required)) return "health: incomplete schema"
    var section = "health_source"
    return try {
        db.prepare("SELECT area,since,origin,zone FROM health_source").use { st ->
            while (st.step()) {
                val area = Area.valueOf(st.getText(0))
                require(LocalDate.parse(st.getText(1)) >= BEGINNING)
                require(st.getText(2) == Origins.OFF || validOrigin(area, st.getText(2)))
                ZoneId.of(st.getText(3))
            }
        }
        section = "health_read"
        db.prepare("SELECT area,origin,day,zone FROM health_read").use { st ->
            while (st.step()) {
                require(validOrigin(Area.valueOf(st.getText(0)), st.getText(1)))
                LocalDate.parse(st.getText(2))
                ZoneId.of(st.getText(3))
            }
        }
        section = "health_value"
        db.prepare(
            "SELECT v.area,v.origin,v.metric,v.id,v.day,v.zone,v.utcMs,v.value,v.unit,v.partial,v.algorithm,r.day " +
                "FROM health_value v LEFT JOIN health_read r ON v.area=r.area AND v.origin=r.origin AND v.day=r.day",
        ).use { st ->
            while (st.step()) {
                val area = Area.valueOf(st.getText(0))
                val origin = st.getText(1)
                val metric = st.getText(2)
                val zone = ZoneId.of(st.getText(5))
                val unit = st.getText(8)
                require(!st.isNull(11) && validOrigin(area, origin))
                require(st.getText(3).isNotEmpty() && st.getDouble(7).isFinite())
                require(st.getLong(9) in 0L..1L && st.getLong(10) == 1L)
                if (area == Area.NUTRITION) {
                    require(st.isNull(6))
                    if (Origins.healthConnect(origin)) require(unit == Nutrients.unit(metric))
                } else {
                    if (area != Area.CUSTOM) require(metric == area.metric && unit == area.unit)
                    if (origin != Origins.WAISTLINE) require(!st.isNull(6))
                    if (!st.isNull(6)) require(
                        Instant.ofEpochMilli(st.getLong(6)).atZone(zone).toLocalDate() == LocalDate.parse(st.getText(4)),
                    )
                }
            }
        }
        section = "health_document"
        val documents = db.prepare("SELECT origin, SUM(length(content)) FROM health_document GROUP BY origin").use { st ->
            buildList {
                while (st.step()) {
                    require(st.getText(0) in setOf(Origins.LOCAL, Origins.OPEN_SCALE, Origins.WAISTLINE))
                    require(st.getLong(1) in 1L..(DOCUMENT_LIMIT + MAX_IMAGE_BYTES).toLong())
                    add(st.getText(0))
                }
            }
        }
        db.prepare("SELECT DISTINCT origin FROM health_value").use { st ->
            while (st.step()) {
                val origin = st.getText(0)
                if (origin in setOf(Origins.LOCAL, Origins.OPEN_SCALE)) require(origin in documents)
            }
        }
        for (origin in documents) {
            db.prepare(
                "SELECT section,id,part,parts,digest,content,updated FROM health_document " +
                    "WHERE origin=? ORDER BY section,id,part",
            ).use { st ->
                st.bindText(1, origin)
                val rows = buildList {
                    while (st.step()) {
                        require(st.getLong(2) in 0L..Int.MAX_VALUE && st.getLong(3) in 1L..Int.MAX_VALUE)
                        add(HealthDocumentEntity(origin, st.getText(0), st.getText(1), st.getLong(2).toInt(),
                            st.getLong(3).toInt(), st.getText(4), st.getBlob(5), st.getLong(6)))
                    }
                }
                checkNotNull(HealthDocument.decode(rows))
            }
        }
        section = "setting"
        if ("setting" in tables) db.prepare("SELECT `key`,value FROM setting WHERE `key` LIKE 'health.%'").use { st ->
            while (st.step()) {
                val key = st.getText(0)
                if (key.startsWith(Targets.PREFIX)) Targets.decode(st.getText(1))
                if (key == BodyLayout.KEY) BodyLayout.decode(st.getText(1))
                if (key == "health.kcal") require(st.getText(1).toBooleanStrictOrNull() != null)
            }
        }
        null
    } catch (_: Exception) {
        "$section: invalid health data"
    }
}

private fun validOrigin(area: Area, origin: String): Boolean = when (origin) {
    Origins.LOCAL, Origins.OPEN_SCALE -> area.body
    Origins.WAISTLINE -> area in setOf(Area.WEIGHT, Area.FAT, Area.CUSTOM, Area.NUTRITION)
    else -> area != Area.CUSTOM && Origins.healthConnect(origin)
}
