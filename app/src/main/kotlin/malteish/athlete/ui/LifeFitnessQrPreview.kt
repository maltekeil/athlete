package malteish.athlete.ui

import android.content.ContentResolver
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.sensor.LifeFitnessSummary
import malteish.athlete.sensor.MAX_CONSOLE_LINK_LENGTH
import malteish.athlete.sensor.lifeFitnessSummary
import malteish.athlete.sensor.readConsoleQr

@Composable
internal fun LifeFitnessQrPreview() {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }) { Text(stringResource(R.string.lf_qr_title)) }
    if (open) ConsoleDialog { open = false }
}

@Composable
private fun ConsoleDialog(close: () -> Unit) {
    // Keep the link and decoded identifiers out of saved state, history, logs and network requests.
    var link by remember { mutableStateOf("") }
    var reading by remember { mutableStateOf(false) }
    var unreadable by remember { mutableStateOf(false) }
    val summary = remember(link) { if (link.isBlank()) null else lifeFitnessSummary(link) }
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            unreadable = false
            link = ""
            val result = withContext(Dispatchers.IO) { readConsolePhoto(resolver, uri) }
            unreadable = result == null
            link = result.orEmpty()
            reading = false
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.lf_qr_title)) },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.ux_done)) } },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Muted(stringResource(R.string.lf_qr_intro))
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                    enabled = !reading,
                ) { Text(stringResource(R.string.lf_qr_photo)) }
                if (reading) LinearProgressIndicator(Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = link,
                    onValueChange = {
                        unreadable = it.length > MAX_CONSOLE_LINK_LENGTH
                        link = if (unreadable) "" else it
                    },
                    enabled = !reading,
                    label = { Text(stringResource(R.string.lf_qr_link)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (unreadable || (link.isNotBlank() && summary == null)) {
                    Text(stringResource(R.string.lf_qr_invalid), color = MaterialTheme.colorScheme.error)
                }
                if (summary != null) SummaryFields(summary)
            }
        },
    )
}

@Composable
private fun SummaryFields(summary: LifeFitnessSummary) {
    val locale = LocalConfiguration.current.locales[0]
    val date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale)
    SectionHeading(date.format(summary.consoleTime))
    Muted(stringResource(R.string.lf_qr_interpretation))
    MetricRow(stringResource(R.string.lf_qr_time), Format.duration(summary.seconds * 1000))
    summary.distanceKm?.let { MetricRow(stringResource(R.string.lf_qr_distance), String.format(locale, "%.4f km", it)) }
    summary.speedKmh?.let { MetricRow(stringResource(R.string.lf_qr_speed), String.format(locale, "%.2f km/h", it)) }
    summary.pace?.let { MetricRow(stringResource(R.string.lf_qr_pace), "$it min/km") }
    Disclosure(stringResource(R.string.lf_qr_fields)) {
        SelectionContainer { Text(summary.originalJson, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun readConsolePhoto(resolver: ContentResolver, uri: Uri): String? {
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
    return try {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > 2048) {
                val ratio = 2048.0 / longest
                decoder.setTargetSize(maxOf(1, (info.size.width * ratio).toInt()), maxOf(1, (info.size.height * ratio).toInt()))
            }
        }
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        bitmap.recycle()
        readConsoleQr(width, height, pixels)
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
