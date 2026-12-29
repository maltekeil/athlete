package malteish.athlete.ui

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import malteish.athlete.R
import malteish.athlete.backup.RestoreSwitch
import malteish.athlete.recording.H10Recorder
import malteish.athlete.recording.MorningGate
import malteish.athlete.recording.RecordingEngine
import malteish.athlete.sensor.H10Radio
import malteish.athlete.sensor.PolarHeartRateSensor
import malteish.athlete.sensor.RadioChange
import malteish.athlete.sensor.SensorConnection
import malteish.athlete.sensor.SensorStatus

@HiltViewModel
class H10RadioViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val sensor: PolarHeartRateSensor,
    private val recorder: H10Recorder,
    private val engine: RecordingEngine,
    private val morning: MorningGate,
) : ViewModel() {
    internal var settings by mutableStateOf<Map<H10Radio, Boolean?>>(emptyMap())
        private set
    internal var generation by mutableLongStateOf(-1L)
        private set
    internal var busy by mutableStateOf(false)
        private set
    internal var message by mutableStateOf<Int?>(null)
        private set

    internal var deviceId: String? = null
        private set

    internal fun request(id: String, connection: Long, change: RadioChange? = null) {
        if (busy) return
        if (change != null && (generation != connection || settings[change.setting] != !change.enabled)) return
        busy = true
        message = null
        deviceId = id
        generation = connection
        settings = emptyMap()
        viewModelScope.launch {
            try {
                settings = withContext(Dispatchers.IO) {
                    withTimeout(15_000) {
                        RestoreSwitch.recordingStart.withLock {
                            check(!RestoreSwitch.pending(context.filesDir))
                            if (morning.running || engine.live.value.sessionId != null) throw RecordingActive()
                            recorder.whileIdle(id) { sensor.radioSettings(id, connection, change) }
                        }
                    }
                }
                if (change != null) message = R.string.h10_radio_verified
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                message = if (e is RecordingActive) R.string.h10_blocked else R.string.h10_radio_failed
            } finally {
                busy = false
            }
        }
    }

    private class RecordingActive : IllegalStateException()
}

@Composable
internal fun H10RadioPanel(status: SensorStatus, vm: H10RadioViewModel = viewModel()) {
    val id = status.device?.id ?: return
    val generation = status.radioGeneration
    val ready = status.memoryReady && status.connection in setOf(SensorConnection.CONNECTED, SensorConnection.STREAMING)
    Disclosure(stringResource(R.string.h10_radio_title), summary = stringResource(R.string.h10_radio_summary)) {
        Muted(stringResource(R.string.h10_radio_hint))
        if (vm.deviceId == id && vm.message == R.string.h10_radio_failed) Text(stringResource(R.string.h10_radio_failed))
        if (!ready) {
            Muted(stringResource(R.string.h10_connect))
            return@Disclosure
        }
        if (generation == vm.generation) {
            vm.settings.forEach { (radio, value) ->
                val label = stringResource(
                    when (radio) {
                        H10Radio.BROADCAST -> R.string.h10_radio_public
                        H10Radio.DUAL_BLE -> R.string.h10_radio_dual
                        H10Radio.GYMLINK -> R.string.h10_radio_gym
                        H10Radio.ANT_PLUS -> R.string.h10_radio_ant
                    },
                )
                if (value == null) {
                    Muted(stringResource(R.string.h10_radio_unavailable, label))
                } else {
                    Row(
                        Modifier.fillMaxWidth().toggleable(value, enabled = !vm.busy, role = Role.Switch) {
                            vm.request(id, generation, RadioChange(radio, it))
                        }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, Modifier.weight(1f))
                        Switch(checked = value, onCheckedChange = null)
                    }
                }
            }
            vm.message?.takeUnless { it == R.string.h10_radio_failed }?.let { Text(stringResource(it)) }
        }
        if (vm.busy) Muted(stringResource(R.string.h10_busy))
        else OutlinedButton(onClick = { vm.request(id, generation) }) { Text(stringResource(R.string.h10_radio_read)) }
    }
}
