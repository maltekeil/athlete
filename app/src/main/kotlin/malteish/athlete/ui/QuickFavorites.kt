package malteish.athlete.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import malteish.athlete.R
import malteish.athlete.recording.Sport

internal const val BIKE_PRESET = "preset:ebike"
internal const val BIKE_NAME = "E-Bike"

internal fun isEBike(name: String): Boolean =
    name.filter { it.isLetterOrDigit() }.equals("ebike", ignoreCase = true)

internal fun defaultPins(bike: String) = listOf(Sport.WALKING.name, Sport.RUNNING.name, bike)

internal class QuickFavorites(
    val bike: String,
    val keys: List<String>,
    val toggle: (String) -> Unit,
    val select: (String, (String) -> Unit) -> Unit,
)

internal fun favoriteKeys(saved: Set<String>?, bike: String): List<String> {
    val defaults = defaultPins(bike)
    val pins = (saved ?: defaults.toSet()).map { if (it == BIKE_PRESET) bike else it }.toSet()
    return defaults.filter { it in pins } + (pins - defaults.toSet()).sorted()
}

/** Store activity and exercise references together. Resolve the bike preset only on first use. */
@Composable
internal fun quickFavorites(): QuickFavorites {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences("quick_favorites", Context.MODE_PRIVATE) }
    val types = LocalActivityTypes.current
    val bike = types.values.firstOrNull { isEBike(it.name) }?.ref ?: BIKE_PRESET
    fun read() = prefs.getStringSet("refs", null)?.toSet()
    var saved by remember(prefs) { mutableStateOf(read()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> saved = read() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        saved = read()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val keys = favoriteKeys(saved, bike)
    val pins = keys.toSet()
    val scope = rememberCoroutineScope()
    val vm: ActivityTypeViewModel = viewModel()
    var pending by remember { mutableStateOf(false) }
    return QuickFavorites(bike, keys, { key ->
        val next = if (key in pins) pins - key else pins + key
        saved = next
        prefs.edit().putStringSet("refs", next).apply()
    }, { key, pick ->
        if (!pending) {
            if (key != BIKE_PRESET) pick(key)
            else scope.launch {
                pending = true
                try { pick(vm.ensureBike()) } finally { pending = false }
            }
        }
    })
}

@Composable
internal fun QuickFavorites.Star(key: String, name: String) {
    val pinned = key in keys
    val label = stringResource(if (pinned) R.string.pin_remove else R.string.pin_add, name)
    IconButton(onClick = { toggle(key) }, modifier = Modifier.semantics { contentDescription = label }) {
        Text(if (pinned) "★" else "☆", style = MaterialTheme.typography.headlineSmall,
            color = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
