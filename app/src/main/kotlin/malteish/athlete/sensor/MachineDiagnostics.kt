package malteish.athlete.sensor

import java.util.UUID

internal val lfControl = UUID.fromString("fb694b90-f49e-4597-8306-171bba78f846")
internal val lfProfile = UUID.fromString("fb694b91-f49e-4597-8306-171bba78f846")

/** Allowlist for optional, serialized queries. No serial number, account, profile or workout summary. */
internal enum class MachineProbe(val service: UUID, val field: UUID, val notify: Boolean = false) {
    FEATURES(bleUuid("1826"), bleUuid("2acc")),
    TRAINING(bleUuid("1826"), bleUuid("2ad3")),
    TRAINING_EVENTS(bleUuid("1826"), bleUuid("2ad3"), true),
    MACHINE_EVENTS(bleUuid("1826"), bleUuid("2ada"), true),
    MANUFACTURER(bleUuid("180a"), bleUuid("2a29")),
    MODEL(bleUuid("180a"), bleUuid("2a24")),
    FIRMWARE(bleUuid("180a"), bleUuid("2a26")),
    LF_STATE(lfControl, UUID.fromString("5da551de-9cb2-11e5-8994-feff819cdc9f"), true),
    LF_EVENT(lfControl, UUID.fromString("5da55aa8-9cb2-11e5-8994-feff819cdc9f"), true);

    fun describe(bytes: ByteArray): String = when (this) {
        MANUFACTURER, MODEL, FIRMWARE -> bytes.take(64).toByteArray().decodeToString()
            .filter { it.isLetterOrDigit() || it in " .-_/+" }.trim().ifEmpty { "?" }
        FEATURES -> if (bytes.size == 8) bytes.toHexString() else "length=${bytes.size}"
        // The optional training description and vendor payloads can contain arbitrary strings.
        TRAINING, TRAINING_EVENTS -> bytes.getOrNull(1)?.toHexString() ?: "?"
        else -> bytes.firstOrNull()?.toHexString() ?: "?"
    }
}

internal fun List<GattService>.hasLifeFitnessProfile() =
    any { it.uuid == lfControl } && any { it.uuid == lfProfile }

internal data class MachineDiagnostics(
    val replies: Map<MachineProbe, String> = emptyMap(),
    val fragments: Long = 0,
    val invalid: Long = 0,
    val statusChanges: Long = 0,
    val lastShape: String? = null,
) {
    fun measurement(bytes: ByteArray, invalidFrame: Boolean, complete: Boolean, flagBytes: Int = 2): MachineDiagnostics = copy(
        fragments = fragments + if (!invalidFrame && !complete) 1 else 0,
        invalid = invalid + if (invalidFrame) 1 else 0,
        lastShape = "bytes=${bytes.size} flags=${bytes.toHexString(0, minOf(flagBytes, bytes.size))}",
    )
}

/** Keep the beginning and the most recent part of long tests at fixed memory cost. */
internal class MachineTrace(private val startMs: Long) {
    private val first = mutableListOf<String>()
    private val recent = ArrayDeque<String>()
    private var dropped = 0
    private var lastSample = Long.MIN_VALUE

    fun add(now: Long, event: String) {
        val line = "+${now - startMs}ms ${event.take(192)}"
        if (first.size < 40) first.add(line)
        else {
            if (recent.size == 1440) {
                recent.removeFirst()
                dropped++
            }
            recent.addLast(line)
        }
    }

    fun frame(now: Long, bytes: ByteArray, kind: String) {
        // At most one successful frame per 5 seconds. Always retain failures and fragments in the ring.
        if (kind == "sample") {
            if (now < lastSample + 5000) return
            lastSample = now
        }
        add(now, "$kind ${bytes.size}B ${bytes.toHexString(0, minOf(bytes.size, 64))}")
    }

    fun render() = buildString {
        first.forEach { appendLine(it) }
        if (dropped > 0) appendLine("… $dropped omitted …")
        recent.forEach { appendLine(it) }
    }
}

internal val NearbyMachine.ftms get() = connectable && MachineChannel.TREADMILL.service in advertised

// Match the pair advertised in the studio. Never resolve a tie by signal strength.
internal fun MachineState.soleConsole(): NearbyMachine? {
    if (phase != MachinePhase.FOUND) return null
    return results.filter { it.ftms }.singleOrNull()?.takeIf { it.rssi in -65..-1 && bleUuid("fe13") in it.advertised }
}

internal fun MachineState.treadmillScanReport() = buildString {
    appendLine("Scan $phase · devices=${results.size} FTMS=${results.count { it.ftms }}" + (code?.let { " error=$it" } ?: ""))
    results.filter { it.ftms }.forEachIndexed { index, device ->
        appendLine("FTMS #${index + 1} rssi=${device.rssi} FE13=${bleUuid("fe13") in device.advertised}")
    }
}

internal enum class TreadmillAction { WAIT, GUEST, RECORD, FALLBACK }

internal fun MachineState.treadmillAction(): TreadmillAction = when {
    selected == null -> TreadmillAction.WAIT
    channel != null && channel != MachineChannel.TREADMILL -> TreadmillAction.FALLBACK
    phase == MachinePhase.LIVE -> TreadmillAction.RECORD
    phase == MachinePhase.WAITING -> when (guestStatus) {
        GuestStatus.READY -> TreadmillAction.GUEST
        GuestStatus.ACCEPTED, GuestStatus.DECLINED, GuestStatus.FAILED -> TreadmillAction.RECORD
        else -> TreadmillAction.WAIT
    }
    phase in setOf(MachinePhase.CONNECTING, MachinePhase.DISCOVERING, MachinePhase.SUBSCRIBING) -> TreadmillAction.WAIT
    else -> TreadmillAction.FALLBACK
}
