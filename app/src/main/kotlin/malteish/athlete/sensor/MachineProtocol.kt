package malteish.athlete.sensor

import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import malteish.athlete.recording.MachineSample
import malteish.athlete.recording.MachineSource

internal fun bleUuid(short: String): UUID = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")

internal enum class MachineChannel(serviceId: String, dataId: String, val source: MachineSource) {
    TREADMILL("1826", "2acd", MachineSource.TREADMILL),
    BIKE("1826", "2ad2", MachineSource.BIKE),
    RUN_SENSOR("1814", "2a53", MachineSource.RUN_SENSOR);

    val service = bleUuid(serviceId)
    val data = bleUuid(dataId)
}

/** FTMS 1.0 §§4.4, 4.9, 4.19 and RSCS 1.0 §3.1. One decoder per subscribed characteristic. */
internal class MachineProtocol(private val channel: MachineChannel) {
    private var partial: MachineSample? = null
    private var partialAt = 0L
    var invalid = false
        private set

    fun accept(bytes: ByteArray, nowMs: Long): MachineSample? {
        invalid = false
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val earlier = partial?.takeIf { nowMs - partialAt in 0L..1500L }
        partial = null
        return try {
            if (channel == MachineChannel.RUN_SENSOR) {
                val flags = b.u8()
                val speed = b.u16() / 256.0
                val cadence = b.u8().toDouble()
                if (flags.has(0)) b.short
                val distance = if (flags.has(1)) Integer.toUnsignedLong(b.int) / 10.0 else null
                MachineSample(channel.source, speed, distance, cadence = cadence)
            } else {
                val flags = b.u16()
                require(flags and 0xe000 == 0)
                val more = flags.has(0)
                val speed = if (more) null else b.u16().also { require(it != 0xffff) } / 360.0
                if (flags.has(1)) b.short // Average speed
                val v = if (channel == MachineChannel.TREADMILL) b.treadmill(flags) else b.bike(flags)
                require(!b.hasRemaining())
                val combined = v.copy(
                    speedMps = speed,
                    distanceM = v.distanceM ?: earlier?.distanceM,
                    watts = v.watts ?: earlier?.watts,
                    gradePercent = v.gradePercent ?: earlier?.gradePercent,
                    energyKj = v.energyKj ?: earlier?.energyKj,
                    cadence = v.cadence ?: earlier?.cadence,
                )
                // The *last* fragment has More Data clear and contains instantaneous speed.
                if (more) {
                    partial = combined
                    partialAt = nowMs
                    null
                } else combined
            }
        } catch (_: BufferUnderflowException) {
            invalid = true
            null
        } catch (_: IllegalArgumentException) {
            invalid = true
            null
        }
    }

    private fun ByteBuffer.treadmill(f: Int): MachineSample {
        val distance = if (f.has(2)) metres() else null
        val grade = if (f.has(3)) {
            val incline = short.toInt()
            short // ramp angle
            incline / 10.0
        } else null
        if (f.has(4)) int // two elevation fields
        val paceFields = listOf(5, 6).count { f.has(it) }
        // Older FTMS consoles use one byte per pace field, newer GATT tables specify two.
        val trailingBytes = tailSize(f, 7) + if (f.has(12)) 4 else 0
        if (paceFields > 0) {
            val size = remaining() - trailingBytes
            require(size == paceFields || size == 2 * paceFields)
            repeat(size) { get() }
        }
        val energy = tail(f, 7)
        val watts = if (f.has(12)) {
            short // force on belt
            short.toInt()
        } else null
        return MachineSample(channel.source, null, distance, watts, grade, energy)
    }

    private fun ByteBuffer.bike(f: Int): MachineSample {
        val cadence = if (f.has(2)) u16() / 2.0 else null
        if (f.has(3)) short
        val distance = if (f.has(4)) metres() else null
        if (f.has(5)) {
            val trailingBytes = tailSize(f, 8) + (if (f.has(6)) 2 else 0) + (if (f.has(7)) 2 else 0)
            val resistanceBytes = remaining() - trailingBytes
            require(resistanceBytes in 1..2)
            repeat(resistanceBytes) { get() }
        }
        val watts = if (f.has(6)) short.toInt() else null
        if (f.has(7)) short
        return MachineSample(channel.source, null, distance, watts, energyKj = tail(f, 8), cadence = cadence)
    }

    private fun tailSize(f: Int, first: Int) =
        listOf(5, 1, 1, 2, 2).mapIndexed { i, size -> if (f.has(first + i)) size else 0 }.sum()

    private fun ByteBuffer.tail(f: Int, first: Int): Double? {
        val energy = if (f.has(first)) {
            val kcal = u16()
            short
            get()
            kcal.takeIf { it != 0xffff }?.times(4.184)
        } else null
        // Ignore the console's HR. The strap remains the independent pulse source.
        if (f.has(first + 1)) get()
        if (f.has(first + 2)) get()
        if (f.has(first + 3)) short
        if (f.has(first + 4)) short
        return energy
    }

    private fun Int.has(bit: Int) = this and (1 shl bit) != 0
    private fun ByteBuffer.u8() = get().toInt() and 0xff
    private fun ByteBuffer.u16() = short.toInt() and 0xffff
    private fun ByteBuffer.metres() = (u16() or (u8() shl 16)).takeIf { it != 0xffffff }?.toDouble()
}
