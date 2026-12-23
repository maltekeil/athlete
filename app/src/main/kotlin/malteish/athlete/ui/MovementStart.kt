package malteish.athlete.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import malteish.athlete.R
import malteish.athlete.recording.StartRequest

/** Starts a movement from its setup or straight from the training list. */
class MovementStart internal constructor(val starting: Boolean, val start: (StartRequest) -> Unit)

/** Asks for the permissions a recording needs, offers to go without GPS, and opens the live view once it runs. */
@Composable
fun rememberMovementStart(app: AppViewModel, navigator: Navigator): MovementStart {
    val context = LocalContext.current
    val live by app.live.collectAsStateWithLifecycle()
    var starting by rememberSaveable { mutableStateOf(false) }
    var asked by remember { mutableStateOf<StartRequest?>(null) }
    var askNoLocation by remember { mutableStateOf(false) }
    LaunchedEffect(live.sessionId, live.startError, starting) {
        if (starting && live.sessionId != null && live.part?.pulseOnly != true) {
            starting = false
            navigator.push(Route.Live)
        } else if (live.startError != null) starting = false
    }

    fun begin(request: StartRequest) {
        if (app.morningLive.value.measurementId != null || (app.live.value.sessionId != null && app.live.value.part?.pulseOnly != true)) return
        if (request.outdoor && !context.granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            asked = request
            askNoLocation = true
            return
        }
        app.start(request)
        starting = true
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { asked?.let(::begin) }

    if (askNoLocation) AlertDialog(
        onDismissRequest = { askNoLocation = false },
        title = { Text(stringResource(R.string.location_denied_title)) },
        text = { Text(stringResource(R.string.location_denied_text)) },
        confirmButton = {
            TextButton(onClick = {
                askNoLocation = false
                asked?.let { begin(it.copy(outdoor = false)) }
            }) { Text(stringResource(R.string.action_start_without_gps)) }
        },
        dismissButton = {
            Column {
                TextButton(onClick = {
                    askNoLocation = false
                    context.openAppSettings()
                }) { Text(stringResource(R.string.action_app_settings)) }
                TextButton(onClick = { askNoLocation = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
    return MovementStart(starting) { request ->
        val needed = buildList {
            if (!context.granted(Manifest.permission.POST_NOTIFICATIONS)) add(Manifest.permission.POST_NOTIFICATIONS)
            if (request.outdoor && !context.granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        asked = request
        if (needed.isEmpty()) begin(request) else permissions.launch(needed.toTypedArray())
    }
}
