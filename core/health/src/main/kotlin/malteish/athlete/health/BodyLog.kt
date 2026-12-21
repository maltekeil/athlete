package malteish.athlete.health

import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Site(
    val name: String,
    val unit: String = "mm",
    val side: String = "",
    val method: String = "",
    val description: String = "",
    val precision: Int = 1,
    val id: String = UUID.randomUUID().toString(),
    val area: Area = Area.CUSTOM,
) {
    val label get() = listOf(name, side, method).filter(String::isNotBlank).joinToString(" · ")
    init {
        require(name.isNotBlank() && unit.isNotBlank() && id.isNotBlank() && precision in 0..4)
        require(area.body && (area == Area.CUSTOM || area.unit == unit))
        require(name.length <= 80 && unit.length <= 12 && side.length <= 40 && method.length <= 80 && description.length <= 1000)
    }
}

@Serializable
data class Attempt(
    val value: Double,
    val included: Boolean = true,
    val id: String = UUID.randomUUID().toString(),
    val time: Long? = null,
    val note: String = "",
    val device: String = "",
) {
    init { require(value.isFinite() && id.isNotBlank() && note.length <= 1000 && device.length <= 100) }
}

@Serializable
data class Trials(val site: Site, val attempts: List<Attempt>, val selected: String? = null) {
    init {
        require(attempts.distinctBy { it.id }.size == attempts.size)
        require(selected == null || attempts.any { it.id == selected && it.included })
    }
    val result: Double? get() =
        if (selected == null) median(attempts.filter { it.included }.map { it.value })
        else attempts.single { it.id == selected }.value
}

/** Each version is a complete snapshot, including the names and units in use at the time. */
@Serializable
data class BodySession(
    val time: Long,
    val zoneId: String,
    val trials: List<Trials>,
    val id: String = UUID.randomUUID().toString(),
    val draft: Boolean = false,
    val deleted: Boolean = false,
    val saved: Long = time,
) {
    init {
        require(id.isNotBlank())
        require(trials.distinctBy { it.site.id }.size == trials.size)
        val standard = trials.map { it.site.area }.filterNot { it == Area.CUSTOM }
        require(standard.distinct().size == standard.size)
        require(trials.map { it.site.label to it.site.unit }.distinct().size == trials.size)
        require(draft || deleted || trials.any { it.attempts.isNotEmpty() })
        require(Instant.ofEpochMilli(time).atZone(ZoneId.of(zoneId)).year in 1900..9999)
    }
}

@Serializable
data class BodyTemplate(
    val name: String, val sites: List<Site>, val id: String = UUID.randomUUID().toString(),
    val pinned: Boolean = false,
) {
    init {
        require(name.isNotBlank() && name.length <= 80 && id.isNotBlank() && sites.isNotEmpty())
        require(sites.distinctBy { it.id }.size == sites.size)
        require(sites.map { it.label to it.unit }.distinct().size == sites.size)
    }
}

@Serializable
data class BodyLog(
    val versions: List<BodySession> = emptyList(),
    val templates: List<BodyTemplate> = emptyList(),
) {
    val activeTemplates get() = templates.associateBy { it.id }.values.toList().sortedByDescending { it.pinned }
    val current get() = versions.associateBy { it.id }.values.filterNot { it.deleted }.sortedByDescending { it.time }
    fun save(session: BodySession) = copy(versions = versions + session)
    fun save(template: BodyTemplate) = copy(templates = templates + template)

    fun rows(now: Instant): List<Reading> = current.filterNot { it.draft }.flatMap { session ->
        val zone = ZoneId.of(session.zoneId)
        val time = Instant.ofEpochMilli(session.time)
        session.trials.mapNotNull { trial ->
            val value = trial.result ?: return@mapNotNull null
            val area = trial.site.area
            Reading(area, Origins.LOCAL, "${session.id}/${trial.site.id}", time.atZone(zone).toLocalDate(),
                zone, value, if (area == Area.CUSTOM) trial.site.label else area.metric, trial.site.unit, time, session.saved, readAt = now)
        }
    }

    fun encode(): ByteArray = Json.encodeToString(serializer(), this).encodeToByteArray()
    companion object {
        fun decode(bytes: ByteArray) = Json.decodeFromString(serializer(), bytes.decodeToString(throwOnInvalidSequence = true))
    }
}
