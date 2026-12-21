package malteish.athlete.health

import java.security.MessageDigest
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Effective dates are stored in the same local calendar as the corresponding trend. */
@Serializable
data class MetricTarget(val start: String, val value: Double?, val through: String? = null) {
    init {
        val date = LocalDate.parse(start)
        require(date >= BEGINNING && date.year <= 9999)
        require(value == null || value.isFinite())
        require(through == null || LocalDate.parse(through).let { it >= date && it.year <= 9999 })
    }
}

@Serializable
data class Targets(val entries: List<MetricTarget> = emptyList()) {
    init { require(entries.zipWithNext().all { (a, b) -> a.start < b.start }) }

    fun on(date: LocalDate): MetricTarget? {
        val day = date.toString()
        return entries.lastOrNull { it.start <= day }?.takeIf { it.value != null && (it.through == null || it.through >= day) }
    }

    /** Replacing one date leaves planned changes on later dates intact. A null value ends a goal. */
    fun with(target: MetricTarget) = Targets((entries.filterNot { it.start == target.start } + target).sortedBy { it.start })
    fun encode(): String = Json.encodeToString(serializer(), this)
    companion object {
        const val PREFIX = "health.target."
        fun key(area: Area, metric: String, unit: String): String {
            val text = "${area.name}:${metric.length}:$metric:$unit"
            val digest = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray())
            return PREFIX + digest.joinToString("") { "%02x".format(it) }
        }
        fun decode(text: String?) = if (text == null) Targets() else Json.decodeFromString(serializer(), text)
    }
}
