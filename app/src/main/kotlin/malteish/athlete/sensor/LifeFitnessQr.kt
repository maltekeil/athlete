package malteish.athlete.sensor

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.net.URI
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal const val MAX_CONSOLE_LINK_LENGTH = 4096

/** The end-of-workout QR carries aggregate values, not time series. Never follow the link. */
internal class LifeFitnessSummary(
    val consoleTime: OffsetDateTime,
    val seconds: Long,
    val distanceKm: Double?,
    val speedKmh: Double?,
    val pace: String?,
    val originalJson: String,
)

private fun JsonObject.value(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

// Unit 1 matched the console's metric readings. Leave unknown unit codes in the raw view.
private fun JsonObject.metric(key: String): String? =
    (get(key) as? JsonObject)?.takeIf { it.value("u") == "1" }?.value("v")

private fun String?.nonNegative() = this?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

internal fun lifeFitnessSummary(text: String): LifeFitnessSummary? {
    if (text.length > MAX_CONSOLE_LINK_LENGTH) return null
    return try {
        val link = URI.create(text.trim())
        if (link.scheme != "https" || link.rawAuthority != "halo.fitness" || link.rawPath != "/q" || link.fragment != null) return null
        // URI.query preserves literal '+' used by standard Base64 and also decodes percent escapes.
        val params = link.query?.split('&') ?: return null
        if (params.size != 2 || "t=c" !in params) return null
        val encoded = params.singleOrNull { it.startsWith("r=") }?.substring(2) ?: return null
        val raw = Base64.getDecoder().decode(encoded).decodeToString(throwOnInvalidSequence = true)
        val fields = Json.parseToJsonElement(raw) as? JsonObject ?: return null
        val time = OffsetDateTime.parse(fields.value("dt") ?: return null)
        val seconds = fields.value("et")?.toLongOrNull()?.takeIf { it in 0..Long.MAX_VALUE / 1000 } ?: return null
        LifeFitnessSummary(
            time, seconds, fields.metric("d").nonNegative(), fields.metric("as").nonNegative(),
            fields.metric("ap")?.takeIf { it.matches(Regex("[0-9]{1,5}:[0-5][0-9]")) }, raw,
        )
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: DateTimeParseException) {
        null
    } catch (_: java.nio.charset.CharacterCodingException) {
        null
    }
}

/** Average small blocks on a second pass to suppress the console LCD pixel grid in photos. */
internal fun readConsoleQr(width: Int, height: Int, pixels: IntArray): String? {
    fun read(source: RGBLuminanceSource): String? = try {
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
    } catch (_: ReaderException) {
        null
    }
    read(RGBLuminanceSource(width, height, pixels))?.let { return it }
    if (minOf(width, height) < 300) return null
    val reducedWidth = width / 3
    val reducedHeight = height / 3
    val reduced = IntArray(reducedWidth * reducedHeight)
    for (y in 0 until reducedHeight) for (x in 0 until reducedWidth) {
        var sum = 0
        for (dy in 0..2) for (dx in 0..2) {
            val color = pixels[(3 * y + dy) * width + 3 * x + dx]
            sum += ((color shr 16) and 255) + 2 * ((color shr 8) and 255) + (color and 255)
        }
        reduced[y * reducedWidth + x] = (sum / 36) * 0x010101
    }
    return read(RGBLuminanceSource(reducedWidth, reducedHeight, reduced))
}
