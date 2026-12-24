package malteish.athlete.recording

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Registration and samples are separate: an absent sensor, silence and actual zero readings differ. */
internal sealed interface BarometerEvent {
    data class Status(val state: PressureState) : BarometerEvent
    data class Reading(val elapsedNs: Long, val hPa: Float) : BarometerEvent
}

internal fun phonePressure(context: Context): Flow<BarometerEvent> = callbackFlow {
    val manager = context.getSystemService(SensorManager::class.java)
    val sensor = manager?.getDefaultSensor(Sensor.TYPE_PRESSURE)
    if (manager == null || sensor == null) {
        trySend(BarometerEvent.Status(PressureState.ABSENT))
        close()
        return@callbackFlow
    }
    val listener = object : SensorEventListener {
        private var lastNs = 0L

        override fun onSensorChanged(event: SensorEvent) {
            // Some phones deliver pressure far faster than requested. Keep the hardware timestamp.
            val pressure = event.values.firstOrNull() ?: return
            if (event.timestamp - lastNs < 900_000_000L || !pressure.isFinite()) return
            if (trySend(BarometerEvent.Reading(event.timestamp, pressure)).isSuccess) lastNs = event.timestamp
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    try {
        if (manager.registerListener(listener, sensor, 1_000_000)) {
            trySend(BarometerEvent.Status(PressureState.WAITING))
            awaitClose()
        } else {
            trySend(BarometerEvent.Status(PressureState.FAILED))
            close()
        }
    } finally {
        manager.unregisterListener(listener)
    }
}
