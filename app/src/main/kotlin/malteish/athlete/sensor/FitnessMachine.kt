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
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import malteish.athlete.recording.MachineSample
import malteish.athlete.ui.report
import malteish.athlete.ui.visitReport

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
    val diagnostics: MachineDiagnostics = MachineDiagnostics(),
    val detailed: Boolean = false,
    val guestStatus: GuestStatus = GuestStatus.UNAVAILABLE,
    val testProfile: Boolean = false,
)

internal data class MachineReading(val elapsedNs: Long, val connectionId: Long, val sample: MachineSample)

/**
 * Independent of the Polar SDK. The treadmill shortcut or an explicit device selection connects. Only a guest action or the shortcut
 * enables the fixed LFOpen2 exchange. No FTMS control commands. All platform callbacks are serialized on the main looper.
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
    private var guest: LifeFitnessGuest? = null
    private val subscribed = mutableSetOf<MachineProbe>()
    private val guestTimeout = Runnable {
        guest?.fail()
        log("guest timeout")
        guestStep(null)
    }
    private val pending = ArrayDeque<MachineProbe>()
    private var inFlight: MachineProbe? = null
    private var trace: MachineTrace? = null
    private val previous = MutableStateFlow<List<Pair<MachineState, String>>>(emptyList())
    internal val history = previous.asStateFlow()
    private val archiveIo = Dispatchers.IO.limitedParallelism(1)
    private val archiveScope = CoroutineScope(SupervisorJob() + archiveIo)
    private val reports = TreadmillReportFiles(archiveScope)
    internal val reportStatus = reports.status
    private val archiveFiles by lazy { TreadmillArchive(File(checkNotNull(context.noBackupFilesDir), "treadmill-logs")) }
    private val saved = MutableStateFlow(false)
    internal val hasTreadmillReports = saved.asStateFlow()
    private val storageError = MutableStateFlow(false)
    internal val treadmillStorageError = storageError.asStateFlow()
    private var scanAttempt: TreadmillAttempt? = null
    private var connectionAttempt: TreadmillAttempt? = null
    private var shortcutConnection = false

    init {
        archiveScope.launch {
            fun refresh() {
                runCatching { archiveFiles.available(System.currentTimeMillis()) }
                    .onSuccess { saved.value = it }.onFailure { storageError.value = true }
            }
            refresh()
            saved.collectLatest { present ->
                while (present) {
                    delay(60_000)
                    refresh()
                }
            }
        }
    }

    private fun persist(attempt: TreadmillAttempt, report: String) {
        archiveScope.launch {
            runCatching { archiveFiles.write(attempt, report, System.currentTimeMillis()) }
                .onSuccess { saved.value = it }.onFailure { storageError.value = true }
        }
    }

    private fun checkpoint() {
        scanAttempt?.let { persist(it, current.value.treadmillScanReport()) }
        val attempt = connectionAttempt ?: return
        persist(attempt, current.value.report() + currentTrace())
    }

    // The GATT callbacks, trace and snapshots stay on the main looper. Disk IO never runs there.
    private val snapshot = Runnable { checkpoint() }

    internal fun prepareReportPicker() = reports.preparePicker()

    internal fun exportReports(destination: Uri) {
        if (reportStatus.value.busy) return
        checkpoint()
        val history = previous.value
        val state = current.value
        val manual = if (!shortcutConnection && state.selected != null && state.detailed) state.report() + currentTrace() else ""
        reports.export(
            report = {
                val stored = archiveFiles.export(System.currentTimeMillis())
                saved.value = stored.isNotEmpty()
                listOf(stored, history.visitReport(true), manual).filter { it.isNotEmpty() }.joinToString("\n---\n")
            },
            open = { checkNotNull(context.contentResolver.openOutputStream(destination, "wt")) },
        )
    }

    internal fun clearHistory() {
        if (!reportStatus.value.busy) previous.value = emptyList()
    }

    internal fun clearReports() = reports.clear(
        reset = {
            previous.value = emptyList()
            scanAttempt = null
            connectionAttempt = null
            main.removeCallbacks(snapshot)
            if (shortcutConnection) trace = null
        },
        delete = {
            runCatching { archiveFiles.clear() }.onSuccess {
                saved.value = false
                storageError.value = false
            }.onFailure { storageError.value = true }
        },
    )

    internal fun currentTrace() = trace?.render().orEmpty()

    private fun scheduleSnapshot() {
        if ((scanAttempt != null || connectionAttempt != null) && !main.hasCallbacks(snapshot)) main.postDelayed(snapshot, 5_000)
    }

    private fun log(event: String) {
        trace?.add(SystemClock.elapsedRealtime(), event)
        scheduleSnapshot()
    }

    // A missing callback leaves Android's GATT queue in an unknown state. Stop optional probes only.
    private val probeTimeout = Runnable {
        inFlight?.let { reply(it, "timeout") }
        pending.clear()
        inFlight = null
    }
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
            checkpoint()
            main.postDelayed(release, 5_000)
        }
    }

    internal fun setRecording(active: Boolean) {
        main.post {
            recording = active
            if (active) cancelGuest() else disconnect()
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

    internal fun search(treadmill: Boolean = false) {
        disconnect()
        if (treadmill) scanAttempt = TreadmillAttempt(scan = true)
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
            scanAttempt?.let { persist(it, current.value.treadmillScanReport()) }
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
        scheduleSnapshot()
    }

    private fun closeScanner() {
        main.removeCallbacks(stop)
        val listener = scan ?: return
        scan = null
        runCatching { scanner?.stopScan(listener) }
        scanner = null
    }

    private fun finishScanReport() {
        val attempt = scanAttempt ?: return
        main.removeCallbacks(snapshot)
        persist(attempt, current.value.treadmillScanReport())
        scanAttempt = null
    }

    internal fun stopScan() {
        if (scan == null) return
        closeScanner()
        current.value = current.value.copy(
            phase = MachinePhase.FOUND,
            results = current.value.results.sortedWith(compareByDescending<NearbyMachine> { it.fitness }.thenByDescending { it.rssi }),
        )
        finishScanReport()
    }

    @Suppress("DEPRECATION") // Also supports Android 14 and 15.
    internal fun connect(device: NearbyMachine, detailed: Boolean = false, treadmill: Boolean = false) {
        if (!device.connectable) return
        stopScan()
        closeGatt()
        archive()
        shortcutConnection = treadmill
        connectionAttempt = if (treadmill) TreadmillAttempt(scan = false) else null
        trace = if (detailed) MachineTrace(SystemClock.elapsedRealtime()) else null
        log("connect")
        current.value = MachineState(phase = MachinePhase.CONNECTING, selected = device, results = current.value.results, detailed = detailed)
        checkpoint()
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
                        log("connected")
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
                val field = descriptor.characteristic
                if (field.matches(current.value.channel)) {
                    main.removeCallbacks(timeout)
                    if (status != BluetoothGatt.GATT_SUCCESS) return@post fail(MachinePhase.SUBSCRIBE_FAILED, status)
                    log("measurement subscribed")
                    if (current.value.phase == MachinePhase.SUBSCRIBING) current.value = current.value.copy(phase = MachinePhase.WAITING)
                    pending.addAll(MachineProbe.entries.filter { it.service != lfControl || current.value.services.hasLifeFitnessProfile() })
                    nextProbe(client)
                } else {
                    val probe = inFlight ?: return@post
                    if (probe.notify && field.matches(probe)) finishProbe(client, probe, if (status == 0) "subscribed" else "error $status")
                }
            }
        }

        override fun onCharacteristicRead(client: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            main.post {
                val probe = inFlight ?: return@post
                if (client !== gatt || probe.notify || !characteristic.matches(probe)) return@post
                finishProbe(client, probe, if (status == 0) probe.describe(value) else "error $status")
            }
        }

        override fun onCharacteristicWrite(client: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            main.post {
                if (client !== gatt) return@post
                val session = guest ?: return@post
                val expected = session.pending ?: return@post
                if (characteristic.service.uuid != expected.service || characteristic.uuid != expected.field) return@post
                log("guest $expected status=$status")
                guestStep(session.written(status == BluetoothGatt.GATT_SUCCESS))
            }
        }

        override fun onCharacteristicChanged(client: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            val ns = SystemClock.elapsedRealtimeNanos()
            main.post {
                if (client !== gatt) return@post
                if (!characteristic.matches(current.value.channel)) {
                    val probe = MachineProbe.entries.firstOrNull { it.notify && characteristic.matches(it) } ?: return@post
                    reply(probe, probe.describe(value), event = true)
                    if (probe.service == lfControl) guest?.let {
                        if (value.firstOrNull()?.toInt() == 4) log("guest result=${value.getOrNull(1)?.toHexString()}")
                        guestStep(it.event(value))
                    }
                    return@post
                }
                val protocol = decoder ?: return@post
                val sample = protocol.accept(value, ns / 1_000_000L)
                val flagBytes = if (current.value.channel == MachineChannel.RUN_SENSOR) 1 else 2
                val info = current.value.diagnostics.measurement(value, protocol.invalid, sample != null, flagBytes)
                scheduleSnapshot()
                trace?.frame(ns / 1_000_000L, value, when {
                    sample != null -> "sample"
                    protocol.invalid -> "invalid"
                    else -> "fragment"
                })
                if (sample != null) {
                    current.value = current.value.copy(phase = MachinePhase.LIVE, reading = sample, packets = current.value.packets + 1, diagnostics = info)
                    main.removeCallbacks(stale)
                    main.postDelayed(stale, 5_000)
                    if (recording) stream.tryEmit(MachineReading(ns, connectionId, sample))
                } else if (protocol.invalid) {
                    current.value = current.value.copy(phase = MachinePhase.INVALID_DATA, reading = null, diagnostics = info)
                } else current.value = current.value.copy(diagnostics = info)
            }
        }
    }

    private fun BluetoothGattCharacteristic.matches(channel: MachineChannel?) =
        channel != null && uuid == channel.data && service.uuid == channel.service

    private fun BluetoothGattCharacteristic.matches(probe: MachineProbe) = uuid == probe.field && service.uuid == probe.service

    private fun reply(probe: MachineProbe, result: String, event: Boolean = false) {
        log("$probe $result")
        val info = current.value.diagnostics
        current.value = current.value.copy(diagnostics = info.copy(
            replies = info.replies + (probe to result),
            statusChanges = info.statusChanges + if (event) 1 else 0,
        ))
    }

    private fun finishProbe(client: BluetoothGatt, probe: MachineProbe, result: String) {
        main.removeCallbacks(probeTimeout)
        inFlight = null
        if (probe.notify && result == "subscribed") subscribed.add(probe)
        reply(probe, result)
        nextProbe(client)
    }

    private fun nextProbe(client: BluetoothGatt) {
        while (pending.isNotEmpty()) {
            val probe = pending.removeFirst()
            val started = runCatching {
                val field = client.getService(probe.service)?.getCharacteristic(probe.field) ?: return@runCatching null
                if (!probe.notify) {
                    if (field.properties and BluetoothGattCharacteristic.PROPERTY_READ == 0) return@runCatching null
                    client.readCharacteristic(field)
                } else {
                    if (field.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0) return@runCatching null
                    val descriptor = field.getDescriptor(cccd) ?: return@runCatching false
                    client.setCharacteristicNotification(field, true) &&
                        client.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
                }
            }.getOrDefault(false) ?: continue
            if (started) {
                inFlight = probe
                main.postDelayed(probeTimeout, 5000)
                return
            }
            reply(probe, "unavailable")
        }
        if (current.value.channel == MachineChannel.TREADMILL &&
            MachineProbe.LF_EVENT in subscribed && MachineProbe.LF_STATE in subscribed) {
            current.value = current.value.copy(guestStatus = GuestStatus.READY)
        }
    }

    /** Only available for the selected console after both vendor notification subscriptions succeed. */
    internal fun tryGuest(testProfile: Boolean) {
        if (recording || current.value.guestStatus != GuestStatus.READY || current.value.phase != MachinePhase.WAITING) return
        val client = gatt ?: return
        val session = LifeFitnessGuest(testProfile)
        guest = session
        current.value = current.value.copy(testProfile = testProfile)
        log("guest testProfile=$testProfile")
        val supported = runCatching {
            GuestWrite.entries.filter { testProfile || !it.synthetic }.all { cmd ->
                val field = client.getService(cmd.service)?.getCharacteristic(cmd.field)
                field != null && field.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0
            }
        }.getOrDefault(false)
        if (!supported) session.fail()
        main.postDelayed(guestTimeout, 20_000)
        guestStep(session.start())
    }

    private fun guestStep(cmd: GuestWrite?) {
        val session = guest ?: return
        if (cmd != null) {
            val started = runCatching {
                val client = checkNotNull(gatt)
                val field = checkNotNull(client.getService(cmd.service)?.getCharacteristic(cmd.field))
                client.writeCharacteristic(field, cmd.bytes(), BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
            }.getOrDefault(false)
            if (!started) session.fail()
        }
        if (session.status != GuestStatus.REQUESTED && session.status != GuestStatus.SENDING) main.removeCallbacks(guestTimeout)
        if (current.value.guestStatus != session.status) {
            log("guest ${session.status}")
            current.value = current.value.copy(guestStatus = session.status)
        }
    }

    private fun subscribe(client: BluetoothGatt) {
        main.removeCallbacks(timeout)
        val services = client.services.map { service ->
            GattService(service.uuid, service.characteristics.map { GattField(it.uuid, it.properties) })
        }
        log("discovered ${services.size} services")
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
        closeScanner()
        log("$phase $code")
        closeGatt()
        current.value = current.value.copy(phase = phase, code = code, reading = null)
        finishScanReport()
        checkpoint()
    }

    private fun archive() {
        val state = current.value
        if (state.selected == null) return
        log("end")
        if (shortcutConnection) {
            checkpoint()
            main.removeCallbacks(snapshot)
            connectionAttempt = null
            shortcutConnection = false
        } else {
            val summary = state.copy(results = emptyList(), reading = null,
                selected = state.selected.copy(address = "", name = null))
            previous.value = (listOf(summary to currentTrace()) + previous.value).take(3)
        }
        trace = null
    }

    private fun cancelGuest() {
        main.removeCallbacks(guestTimeout)
        guest?.let {
            it.cancel()
            guestStep(null)
        }
        guest = null
    }

    private fun closeGatt() {
        cancelGuest()
        subscribed.clear()
        main.removeCallbacks(probeTimeout)
        inFlight = null
        pending.clear()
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
        archive()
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
