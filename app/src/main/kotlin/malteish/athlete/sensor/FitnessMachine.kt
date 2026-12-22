package malteish.athlete.sensor

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import malteish.athlete.recording.MachineSample

internal data class NearbyMachine(
    val address: String,
    val name: String?,
    val rssi: Int,
    val advertised: List<UUID>,
    val connectable: Boolean,
) {
    val fitness get() = MachineChannel.entries.any { it.service in advertised }
}

internal data class GattField(val uuid: UUID, val properties: Int)
internal data class GattService(val uuid: UUID, val fields: List<GattField>)
internal enum class MachinePhase {
    IDLE, SCANNING, FOUND, PERMISSION, NO_ADAPTER, OFF, SCAN_FAILED,
    CONNECTING, DISCOVERING, SUBSCRIBING, UNSUPPORTED, WAITING, LIVE, STALE,
    INVALID_DATA, CONNECTION_FAILED, DISCOVERY_FAILED, SUBSCRIBE_FAILED, TIMEOUT, DISCONNECTED,
}

internal data class MachineState(
    val phase: MachinePhase = MachinePhase.IDLE,
    val results: List<NearbyMachine> = emptyList(),
    val selected: NearbyMachine? = null,
    val services: List<GattService> = emptyList(),
    val channel: MachineChannel? = null,
    val code: Int? = null,
    val reading: MachineSample? = null,
    val packets: Long = 0,
)

internal data class MachineReading(val elapsedNs: Long, val connectionId: Long, val sample: MachineSample)

/**
 * Independent of the Polar SDK. Only an explicit tap connects, and the sole GATT write subscribes
 * to a known measurement's CCCD. All platform callbacks are serialized on the main looper.
 */
@Singleton
@SuppressLint("MissingPermission") // Checked on entry. Revocation is also handled at each platform call.
class FitnessMachine @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val current = MutableStateFlow(MachineState())
    internal val state = current.asStateFlow()
    private val stream = MutableSharedFlow<MachineReading>(extraBufferCapacity = 128)
    internal val readings = stream.asSharedFlow()

    private var scan: ScanCallback? = null
    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private var decoder: MachineProtocol? = null
    private var connectionId = 0L
    private var preview = false
    private var recording = false
    private val release = Runnable { if (!recording && !preview) disconnect() }
    private val stop = Runnable { stopScan() }
    private val timeout = Runnable { fail(MachinePhase.TIMEOUT) }
    private val stale = Runnable {
        if (current.value.phase == MachinePhase.LIVE) current.value = current.value.copy(phase = MachinePhase.STALE, reading = null)
    }

    /** Give the foreground service time to take over from the start screen. */
    internal fun previewVisible(visible: Boolean) {
        preview = visible
        main.removeCallbacks(release)
        if (!visible) {
            stopScan()
            main.postDelayed(release, 5_000)
        }
    }

    internal fun setRecording(active: Boolean) {
        main.post {
            recording = active
            if (!active) disconnect()
        }
    }

    private fun available(): Boolean {
        val phase = when {
            permissions.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED } -> MachinePhase.PERMISSION
            adapter == null -> MachinePhase.NO_ADAPTER
            adapter?.isEnabled != true -> MachinePhase.OFF
            else -> return true
        }
        fail(phase)
        return false
    }

    internal fun search() {
        disconnect()
        guarded(MachinePhase.SCAN_FAILED) {
            if (!available()) return@guarded
            val le = adapter?.bluetoothLeScanner ?: return@guarded fail(MachinePhase.OFF)
            val listener = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    main.post {
                        if (scan !== this) return@post
                        guarded(MachinePhase.SCAN_FAILED) { found(result) }
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    main.post { if (scan === this) fail(MachinePhase.SCAN_FAILED, errorCode) }
                }
            }
            current.value = MachineState(phase = MachinePhase.SCANNING)
            scan = listener
            scanner = le
            main.postDelayed(stop, 12_000)
            // A service filter would hide consoles that publish their UUIDs only after connection.
            le.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), listener)
        }
    }

    private fun found(result: ScanResult) {
        val device = result.device
        val rows = current.value.results
        val index = rows.indexOfFirst { it.address == device.address }
        val old = rows.getOrNull(index)
        val uuids = result.scanRecord?.let { record ->
            record.serviceUuids.orEmpty().map { it.uuid } + record.serviceData.orEmpty().keys.map { it.uuid }
        }.orEmpty()
        val row = NearbyMachine(
            device.address, (result.scanRecord?.deviceName ?: old?.name ?: device.name)?.takeIf { it.isNotBlank() },
            result.rssi, (old?.advertised.orEmpty() + uuids).distinct(), result.isConnectable,
        )
        // Stable positions while tapping. Rank by profile and signal only at the end of the scan.
        val next = if (index < 0) rows + row else rows.toMutableList().apply { set(index, row) }
        current.value = current.value.copy(results = next)
    }

    internal fun stopScan() {
        main.removeCallbacks(stop)
        val listener = scan ?: return
        scan = null
        runCatching { scanner?.stopScan(listener) }
        scanner = null
        current.value = current.value.copy(
            phase = MachinePhase.FOUND,
            results = current.value.results.sortedWith(compareByDescending<NearbyMachine> { it.fitness }.thenByDescending { it.rssi }),
        )
    }

    @Suppress("DEPRECATION") // Also supports Android 14 and 15.
    internal fun connect(device: NearbyMachine) {
        if (!device.connectable) return
        stopScan()
        closeGatt()
        current.value = MachineState(phase = MachinePhase.CONNECTING, selected = device, results = current.value.results)
        guarded(MachinePhase.CONNECTION_FAILED) {
            if (!available()) return@guarded
            connectionId++
            gatt = adapter?.getRemoteDevice(device.address)?.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            if (gatt == null) fail(MachinePhase.CONNECTION_FAILED) else armTimeout()
        }
    }

    private fun armTimeout() {
        main.removeCallbacks(timeout)
        main.postDelayed(timeout, 12_000)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(client: BluetoothGatt, status: Int, newState: Int) {
            main.post {
                if (client !== gatt) return@post
                when {
                    status != BluetoothGatt.GATT_SUCCESS -> fail(MachinePhase.CONNECTION_FAILED, status)
                    newState == BluetoothProfile.STATE_DISCONNECTED -> fail(MachinePhase.DISCONNECTED)
                    newState == BluetoothProfile.STATE_CONNECTED -> guarded(MachinePhase.DISCOVERY_FAILED) {
                        current.value = current.value.copy(phase = MachinePhase.DISCOVERING)
                        armTimeout()
                        if (!client.discoverServices()) fail(MachinePhase.DISCOVERY_FAILED)
                    }
                }
            }
        }

        override fun onServicesDiscovered(client: BluetoothGatt, status: Int) {
            main.post {
                if (client !== gatt) return@post
                if (status != BluetoothGatt.GATT_SUCCESS) fail(MachinePhase.DISCOVERY_FAILED, status)
                else guarded(MachinePhase.SUBSCRIBE_FAILED) { subscribe(client) }
            }
        }

        override fun onDescriptorWrite(client: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            main.post {
                if (client !== gatt || descriptor.uuid != cccd) return@post
                main.removeCallbacks(timeout)
                if (status != BluetoothGatt.GATT_SUCCESS) fail(MachinePhase.SUBSCRIBE_FAILED, status)
                else if (current.value.phase == MachinePhase.SUBSCRIBING) current.value = current.value.copy(phase = MachinePhase.WAITING)
            }
        }

        override fun onCharacteristicChanged(client: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            val ns = SystemClock.elapsedRealtimeNanos()
            main.post {
                if (client !== gatt || characteristic.uuid != current.value.channel?.data) return@post
                val protocol = decoder ?: return@post
                val sample = protocol.accept(value, ns / 1_000_000L)
                if (sample != null) {
                    current.value = current.value.copy(phase = MachinePhase.LIVE, reading = sample, packets = current.value.packets + 1)
                    main.removeCallbacks(stale)
                    main.postDelayed(stale, 5_000)
                    if (recording) stream.tryEmit(MachineReading(ns, connectionId, sample))
                } else if (protocol.invalid) {
                    current.value = current.value.copy(phase = MachinePhase.INVALID_DATA, reading = null)
                }
            }
        }
    }

    private fun subscribe(client: BluetoothGatt) {
        main.removeCallbacks(timeout)
        val services = client.services.map { service ->
            GattService(service.uuid, service.characteristics.map { GattField(it.uuid, it.properties) })
        }
        current.value = current.value.copy(services = services)
        val (channel, field) = MachineChannel.entries.firstNotNullOfOrNull { ch ->
            client.getService(ch.service)?.getCharacteristic(ch.data)?.let { ch to it }
        } ?: return fail(MachinePhase.UNSUPPORTED)
        current.value = current.value.copy(phase = MachinePhase.SUBSCRIBING, channel = channel)
        val config = field.getDescriptor(cccd) ?: return fail(MachinePhase.SUBSCRIBE_FAILED)
        val value = when {
            field.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0 -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            field.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0 -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            else -> return fail(MachinePhase.SUBSCRIBE_FAILED)
        }
        decoder = MachineProtocol(channel)
        if (!client.setCharacteristicNotification(field, true)) return fail(MachinePhase.SUBSCRIBE_FAILED)
        armTimeout()
        val result = client.writeDescriptor(config, value)
        if (result != BluetoothStatusCodes.SUCCESS) fail(MachinePhase.SUBSCRIBE_FAILED, result)
    }

    private inline fun guarded(error: MachinePhase, action: () -> Unit) {
        try {
            action()
        } catch (_: SecurityException) {
            fail(MachinePhase.PERMISSION)
        } catch (_: RuntimeException) {
            fail(error)
        }
    }

    private fun fail(phase: MachinePhase, code: Int? = null) {
        stopScan()
        closeGatt()
        current.value = current.value.copy(phase = phase, code = code, reading = null)
    }

    private fun closeGatt() {
        main.removeCallbacks(timeout)
        main.removeCallbacks(stale)
        decoder = null
        val client = gatt ?: return
        gatt = null
        runCatching { client.disconnect() }
        runCatching { client.close() }
    }

    internal fun disconnect() {
        stopScan()
        closeGatt()
        current.value = MachineState()
    }

    internal fun showResults() {
        val results = current.value.results
        disconnect()
        current.value = MachineState(phase = MachinePhase.FOUND, results = results)
    }

    companion object {
        val permissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        private val cccd = bleUuid("2902")
    }
}
