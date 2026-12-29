package malteish.athlete.sensor

internal fun String.isPolarH10(): Boolean = trim().let { it.equals("Polar H10", true) || it.startsWith("Polar H10 ", true) }

/** Polar PFC control point, H10 subset. No general BLE-mode, pairing or security commands. */
internal enum class H10Radio(val query: Byte, val change: Byte) {
    BROADCAST(0x02, 0x01),
    GYMLINK(0x04, 0x03),
    DUAL_BLE(0x09, 0x08),
    ANT_PLUS(0x0b, 0x0a),
}

internal data class RadioChange(val setting: H10Radio, val enabled: Boolean)

/** One transaction. The sensor is authoritative, including after a successful write acknowledgement. */
internal suspend fun h10RadioSettings(
    change: RadioChange?,
    exchange: suspend (ByteArray) -> ByteArray,
): Map<H10Radio, Boolean?> {
    suspend fun request(command: ByteArray): ByteArray {
        val response = exchange(command)
        check(response.size >= 3 && response[0] == 0xf0.toByte() && response[1] == command[0])
        return response
    }
    suspend fun read(setting: H10Radio): Boolean? {
        val reply = request(byteArrayOf(setting.query))
        if (reply[2] != 1.toByte()) return null
        check(reply.size == 4 && reply[3].toInt() in 0..1)
        return reply[3].toInt() == 1
    }
    if (change != null) {
        val setting = change.setting
        val current = checkNotNull(read(setting))
        if (current != change.enabled) {
            val reply = request(byteArrayOf(setting.change, if (change.enabled) 1 else 0))
            check(reply[2].toInt() == 1)
        }
        check(read(setting) == change.enabled)
    }
    return H10Radio.entries.associateWith { if (it == change?.setting) change.enabled else read(it) }
}
