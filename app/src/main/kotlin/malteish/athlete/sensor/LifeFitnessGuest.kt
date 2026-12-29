package malteish.athlete.sensor

import java.util.UUID

/**
 * Experimental LFOpen2 subset. Every outgoing value is a constant. There is deliberately no
 * account, token, preset, real body metric, phone identifier or FTMS control point in this interface.
 */
internal enum class GuestWrite(val service: UUID, val field: UUID) {
    REQUEST(lfControl, UUID.fromString("5da558dc-9cb2-11e5-8994-feff819cdc9f")),
    FIRST(lfProfile, bleUuid("2a8a")),
    LAST(lfProfile, bleUuid("2a90")),
    AGE(lfProfile, bleUuid("2a80")),
    GENDER(lfProfile, bleUuid("2a8c")),
    WEIGHT(lfProfile, bleUuid("2a98")),
    HEIGHT(lfProfile, bleUuid("2a8e")),
    UNIT(lfProfile, UUID.fromString("ce78e85e-9cb6-11e5-8994-feff819cdc9f")),
    FINISH(lfControl, REQUEST.field);

    val synthetic get() = this == AGE || this == GENDER || this == WEIGHT || this == HEIGHT

    fun bytes() = when (this) {
        REQUEST, UNIT -> byteArrayOf(1)
        FIRST -> "Athlete".encodeToByteArray()
        LAST -> "Gast".encodeToByteArray()
        AGE -> byteArrayOf(35, 0)
        GENDER -> byteArrayOf(0)
        WEIGHT -> byteArrayOf(0xb0.toByte(), 0x36) // 70 kg, in units of 5 g
        HEIGHT -> byteArrayOf(175.toByte(), 0) // LFOpen2 uses centimetres
        FINISH -> byteArrayOf(2)
    }
}

internal enum class GuestStatus { UNAVAILABLE, READY, REQUESTED, SENDING, ACCEPTED, DECLINED, FAILED }

/** A console event can arrive before Android acknowledges the corresponding write. */
internal class LifeFitnessGuest(private val testProfile: Boolean) {
    var status = GuestStatus.READY
        private set
    var pending: GuestWrite? = null
        private set
    private var confirmed = false
    private var result: Boolean? = null

    fun start(): GuestWrite? {
        if (status != GuestStatus.READY) return null
        status = GuestStatus.REQUESTED
        return enqueue(GuestWrite.REQUEST)
    }

    private fun enqueue(next: GuestWrite): GuestWrite {
        pending = next
        return next
    }

    fun cancel() {
        if (status == GuestStatus.REQUESTED || status == GuestStatus.SENDING) fail()
    }

    fun fail() {
        pending = null
        status = GuestStatus.FAILED
    }

    fun written(success: Boolean): GuestWrite? {
        val sent = pending ?: return null
        pending = null
        if (!success) {
            fail()
            return null
        }
        return when (sent) {
            GuestWrite.REQUEST, GuestWrite.FINISH -> advance()
            GuestWrite.FIRST -> enqueue(GuestWrite.LAST)
            GuestWrite.LAST -> enqueue(if (testProfile) GuestWrite.AGE else GuestWrite.UNIT)
            GuestWrite.AGE -> enqueue(GuestWrite.GENDER)
            GuestWrite.GENDER -> enqueue(GuestWrite.WEIGHT)
            GuestWrite.WEIGHT -> enqueue(GuestWrite.HEIGHT)
            GuestWrite.HEIGHT -> enqueue(GuestWrite.UNIT)
            GuestWrite.UNIT -> enqueue(GuestWrite.FINISH)
        }
    }

    fun event(bytes: ByteArray): GuestWrite? {
        if (status != GuestStatus.REQUESTED && status != GuestStatus.SENDING) return null
        when (bytes.firstOrNull()?.toInt()) {
            7 -> if (status == GuestStatus.REQUESTED) confirmed = true
            4 -> when (bytes.getOrNull(1)?.toInt()) {
                0 -> { pending = null; status = GuestStatus.DECLINED }
                1 -> if (status == GuestStatus.SENDING && (pending == null || pending == GuestWrite.FINISH)) result = true
            }
        }
        return advance()
    }

    private fun advance(): GuestWrite? {
        if (pending != null) return null
        if (status == GuestStatus.REQUESTED && confirmed) {
            status = GuestStatus.SENDING
            return enqueue(GuestWrite.FIRST)
        }
        if (status == GuestStatus.SENDING && result == true) status = GuestStatus.ACCEPTED
        return null
    }
}
