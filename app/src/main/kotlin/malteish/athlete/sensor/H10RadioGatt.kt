package malteish.athlete.sensor

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Polar SDK 9.0.0 only exposes dual BLE via its public API. Use a short-lived GATT client on the
 * connected H10 for PFC alone. Never disconnect the SDK client or touch its HR subscription.
 * UUIDs and frame layout cross-checked against Polar BlePfcClient and Gadgetbridge PolarH10DeviceSupport.
 */
@SuppressLint("MissingPermission") // The sensor checks permissions before entry. Revocation fails the transaction.
internal class H10RadioGatt : BluetoothGattCallback() {
    private val service = UUID.fromString("6217ff4b-fb31-1140-ad5a-a45545d7ecf3")
    private val control = UUID.fromString("6217ff4d-91bb-91d0-7e2a-7cd3bda8a1f3")
    private val notifications = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private enum class Step { CONNECT, DISCOVER, SUBSCRIBE, WRITE }
    private val steps = Channel<Step>(Channel.BUFFERED)
    private val replies = Channel<ByteArray>(Channel.BUFFERED)

    private fun report(step: Step, status: Int) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
            steps.trySend(step)
        } else {
            steps.close(IllegalStateException("GATT status $status"))
            replies.close(IllegalStateException("GATT status $status"))
        }
    }

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        report(Step.CONNECT, if (newState == BluetoothProfile.STATE_CONNECTED) status else BluetoothGatt.GATT_FAILURE)
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = report(Step.DISCOVER, status)

    override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
        if (descriptor.uuid == notifications && descriptor.characteristic.uuid == control) report(Step.SUBSCRIBE, status)
    }

    override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
        if (characteristic.uuid == control) report(Step.WRITE, status)
    }

    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        if (characteristic.uuid == control) replies.trySend(value.copyOf())
    }

    suspend fun run(context: Context, address: String, change: RadioChange?, checkConnection: () -> Unit): Map<H10Radio, Boolean?> {
        val adapter = checkNotNull(context.getSystemService(BluetoothManager::class.java)?.adapter)
        val device = adapter.getRemoteDevice(address)
        val gatt = checkNotNull(device.connectGatt(context, false, this, BluetoothDevice.TRANSPORT_LE))
        try {
            check(steps.receive() == Step.CONNECT)
            check(gatt.discoverServices() && steps.receive() == Step.DISCOVER)
            val point = checkNotNull(gatt.getService(service)?.getCharacteristic(control))
            val config = checkNotNull(point.getDescriptor(notifications))
            val subscription = when {
                point.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0 -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                point.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0 -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                else -> error("PFC does not offer responses")
            }
            check(gatt.setCharacteristicNotification(point, true))
            check(gatt.writeDescriptor(config, subscription) == BluetoothStatusCodes.SUCCESS)
            check(steps.receive() == Step.SUBSCRIBE)
            val mode = when {
                point.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0 -> BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                point.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0 -> BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                else -> error("PFC does not accept commands")
            }
            return h10RadioSettings(change) { command ->
                currentCoroutineContext().ensureActive()
                checkConnection()
                check(gatt.writeCharacteristic(point, command, mode) == BluetoothStatusCodes.SUCCESS)
                // Both events are required, in either order. Never retry a write on timeout.
                check(steps.receive() == Step.WRITE)
                replies.receive()
            }
        } finally {
            gatt.close()
        }
    }
}
