package malteish.waistline

import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * Health Connect's grouped totals can return 0 for both missing and explicit zero amounts.
 * v1 identifies a daily aggregate by date, time zone and the nonzero totals rounded like Waistline.
 * Masks are only usable alongside the matching Health Connect result, never as amounts.
 */
object FieldQuality {
    const val AUTHORITY = "malteish.waistline.connector.quality"
    const val PATH = "daily-v1"
    private val fields = (Nutrients.gramsPerUnit.keys + Nutrients.ENERGY).sorted()

    fun reference(date: LocalDate, zone: ZoneId, values: Map<String, Double>): String {
        val content = buildString {
            append("1|$date|$zone")
            for (key in fields) {
                val n = ((values[key] ?: 0.0) * 100).roundToLong()
                if (n != 0L) append("|$key=$n")
            }
        }
        return MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).toHexString()
    }

    private fun mask(keys: Set<String>) = fields.mapIndexed { i, key -> if (key in keys) 1L shl i else 0L }
        .fold(0L, Long::or).toString(16)

    fun stamp(date: LocalDate, zone: ZoneId, values: Map<String, Double>, partial: Set<String>): String =
        reference(date, zone, values) + ":" + mask(values.keys) + ":" + mask(partial.intersect(values.keys))

    data class Flags(val reported: Set<String>, val partial: Set<String>)

    fun flags(response: String): Flags? {
        val pair = response.split(':')
        if (pair.size != 2) return null
        fun keys(hex: String): Set<String>? {
            val bits = hex.toLongOrNull(16)?.takeIf { it in 0 until (1L shl fields.size) } ?: return null
            return fields.filterIndexed { i, _ -> bits and (1L shl i) != 0L }.toSet()
        }
        val reported = keys(pair[0]) ?: return null
        val partial = keys(pair[1]) ?: return null
        return Flags(reported, partial).takeIf { reported.containsAll(partial) && reported.isNotEmpty() }
    }
}
