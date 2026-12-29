package malteish.athlete.sensor

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test

class LifeFitnessQrTest {
    private val payload = """{"dt":"2020-05-06T09:10:11+02:00","et":"600","id":"sample","bs":"demo","d":{"u":"1","v":"1.5"},"as":{"u":"1","v":"9"},"ap":{"u":"1","v":"6:40"}}"""
    private fun link(json: String = payload) =
        "https://halo.fitness/q?t=c&r=" + Base64.getEncoder().encodeToString(json.toByteArray())

    @Test
    fun metricConsoleSummaryPreservesAllIdentifiersAndOriginalOffset() {
        val summary = assertNotNull(lifeFitnessSummary("  ${link()}\n"))
        assertEquals(payload, summary.originalJson)
        assertEquals(7200, summary.consoleTime.offset.totalSeconds)
        assertEquals(600L, summary.seconds)
        assertEquals(1.5, summary.distanceKm)
        assertEquals(9.0, summary.speedKmh)
        assertEquals("6:40", summary.pace)
    }

    @Test
    fun unknownUnitsAreNeverPresentedAsMetric() {
        val raw = payload.replace(""""u":"1"""", """"u":"99"""")
        val summary = assertNotNull(lifeFitnessSummary(link(raw)))
        assertNull(summary.distanceKm)
        assertNull(summary.speedKmh)
        assertNull(summary.pace)
        assertEquals(raw, summary.originalJson)
    }

    @Test
    fun wrongOriginLoginCodeAndInvalidParametersFailClosed() {
        val invalid = listOf(
            link().replace("halo.fitness", "halo.fitness.example"),
            link().replace("t=c", "t=login"),
            link() + "&r=x", link("[]"), link("{"), link("{}"), link(payload.replace("600", "-1")),
            link(payload.replace("2020-", "unknown-")), link() + "=", link() + "n".repeat(4097),
            "https://halo.fitness/q?t=c&r=%FF", "https://halo.fitness/q?t=c&r=/w==",
        )
        for (text in invalid) assertNull(lifeFitnessSummary(text))
    }

    @Test
    fun offlinePhotoRoundTripAndEmptyPhoto() {
        val size = 512
        val matrix = QRCodeWriter().encode(link(), BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size) { if (matrix[it % size, it / size]) 0 else 0xffffff }
        assertEquals(link(), readConsoleQr(size, size, pixels))
        assertNull(readConsoleQr(size, size, IntArray(size * size)))
    }
}
