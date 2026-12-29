package malteish.athlete.sensor

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

class H10RadioTest {
    @Test fun recognizesExactModelAndOptionalIdentifier() {
        assertTrue("Polar H10".isPolarH10())
        assertTrue("polar h10 123456".isPolarH10())
        assertTrue(!"Polar H100".isPolarH10())
    }

    private fun response(command: Byte, state: Int) = byteArrayOf(0xf0.toByte(), command, 1, state.toByte())

    @Test
    fun readingNeverChangesSettingsAndUnsupportedIsNotOff() = runBlocking {
        val sent = mutableListOf<Int>()
        val states = h10RadioSettings(null) {
            val command = it.single()
            sent.add(command.toInt())
            if (command.toInt() == 4) byteArrayOf(0xf0.toByte(), command, 2) else response(command, 0)
        }
        assertEquals(listOf(2, 4, 9, 11), sent)
        assertNull(states[H10Radio.GYMLINK])
        assertEquals(false, states[H10Radio.ANT_PLUS])
    }

    @Test
    fun eachSwitchChangesOnlyItsOwnSettingAndChecksTheStrapAgain() = runBlocking {
        for ((index, radio) in H10Radio.entries.withIndex()) {
            for (enabled in listOf(false, true)) {
                val sent = mutableListOf<List<Int>>()
                var value = if (enabled) 0 else 1
                val result = h10RadioSettings(RadioChange(radio, enabled)) { frame ->
                    sent.add(frame.map { it.toInt() })
                    if (frame.size == 2) value = frame[1].toInt()
                    response(frame.first(), value)
                }
                val command = listOf(1, 3, 8, 10)[index]
                val query = listOf(command + 1)
                val write = listOf(command, if (enabled) 1 else 0)
                assertEquals(listOf(query, write, query), sent.take(3))
                assertEquals(listOf(write), sent.filter { it.size > 1 })
                assertEquals(enabled, result[radio])
            }
        }
    }

    @Test
    fun missingOrCorruptPreflightNeverLeadsToAWrite() = runBlocking {
        for (frame in listOf(byteArrayOf(), response(2, 0), response(11, 2), byteArrayOf(0xf0.toByte(), 11, 2))) {
            var commands = 0
            assertFailsWith<IllegalStateException> {
                h10RadioSettings(RadioChange(H10Radio.ANT_PLUS, true)) { commands++; frame }
            }
            assertEquals(1, commands)
        }
    }

    @Test
    fun aSuccessfulWriteResponseIsInsufficientWithoutReadback() = runBlocking {
        var writes = 0
        assertFailsWith<IllegalStateException> {
            h10RadioSettings(RadioChange(H10Radio.ANT_PLUS, true)) {
                if (it.size == 2) writes++
                response(it.first(), 0)
            }
        }
        assertEquals(1, writes)
        val current = h10RadioSettings(RadioChange(H10Radio.ANT_PLUS, true)) { response(it.single(), 1) }
        assertTrue(current.getValue(H10Radio.ANT_PLUS) == true)
    }
}
