package malteish.athlete.ui

import android.bluetooth.BluetoothGattCharacteristic
import java.util.UUID
import malteish.athlete.sensor.GattField
import malteish.athlete.sensor.MachineState
import malteish.athlete.sensor.MachineProbe
import malteish.athlete.sensor.hasLifeFitnessProfile

// Keep the SIG names next to the short UUID, and preserve vendor UUIDs verbatim.
private val assigned = mapOf(
    "1800" to "Generic Access", "1801" to "Generic Attribute", "180A" to "Device Information",
    "180D" to "Heart Rate", "180F" to "Battery", "1814" to "Running Speed and Cadence",
    "1816" to "Cycling Speed and Cadence", "1818" to "Cycling Power", "1826" to "Fitness Machine (FTMS)",
    "2A00" to "Device Name", "2A19" to "Battery Level", "2A24" to "Model Number",
    "2A26" to "Firmware Revision", "2A29" to "Manufacturer", "2A37" to "Heart Rate Measurement",
    "2A53" to "RSC Measurement", "2A5B" to "CSC Measurement", "2A63" to "Cycling Power Measurement",
    "2ACC" to "Fitness Machine Feature", "2ACD" to "Treadmill Data", "2ACE" to "Cross Trainer Data",
    "2ACF" to "Step Climber Data", "2AD0" to "Stair Climber Data", "2AD1" to "Rower Data",
    "2AD2" to "Indoor Bike Data", "2AD3" to "Training Status", "2AD9" to "Fitness Machine Control Point",
    "2ADA" to "Fitness Machine Status",
)

internal fun UUID.bluetoothLabel(): String {
    val raw = toString()
    if (!raw.startsWith("0000") || !raw.endsWith("-0000-1000-8000-00805f9b34fb")) return raw
    val code = raw.substring(4, 8).uppercase()
    return assigned[code]?.let { "$it · 0x$code" } ?: "0x$code"
}

internal fun GattField.line(): String {
    val flags = buildList {
        if (properties and BluetoothGattCharacteristic.PROPERTY_READ != 0) add("Read")
        if (properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) add("Notify")
        if (properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) add("Indicate")
        if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) add("Write")
        if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) add("Write NR")
    }
    return listOf(uuid.bluetoothLabel(), flags.joinToString(" / ")).filter { it.isNotEmpty() }.joinToString(" · ")
}

/** Deliberately omit the scan list, device identifiers, names, and measured values. */
internal fun MachineState.report(): String = buildString {
    appendLine("Athlete BLE · $phase" + (code?.let { " #$it" } ?: ""))
    appendLine("Advertising")
    selected?.advertised?.forEach { appendLine(it.bluetoothLabel()) }
    appendLine("GATT · ${services.size}")
    services.forEach { service ->
        appendLine(service.uuid.bluetoothLabel())
        service.fields.forEach { appendLine("  " + it.line()) }
    }
    if (services.hasLifeFitnessProfile()) appendLine("Life Fitness · LFOpen2 services · guest=$guestStatus testProfile=$testProfile")
    channel?.let {
        appendLine("${it.data.bluetoothLabel()} · $packets samples")
        with(diagnostics) {
            appendLine("notifications=${packets + fragments + invalid} fragments=$fragments invalid=$invalid statusEvents=$statusChanges")
            lastShape?.let { shape -> appendLine(shape) }
            // Device Information strings are untrusted and may embed identifiers. Keep them out of standard reports.
            for ((probe, result) in replies) {
                if (probe.service == MachineProbe.MODEL.service) continue
                appendLine("$probe $result")
            }
        }
    }
}

/** One manually copied report for the whole visit, newest attempt first. */
internal fun List<Pair<MachineState, String>>.visitReport(detailed: Boolean) = joinToString("\n---\n") { (state, trace) ->
    state.report() + if (detailed) trace else ""
}
