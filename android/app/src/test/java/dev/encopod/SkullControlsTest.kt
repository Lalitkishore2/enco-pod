package dev.encopod

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException

class SkullControlsTest {
    private fun module(id: Int, value: Int, error: Int = 0) =
        byteArrayOf(5,0x5b,6,0,1,9,id.toByte(),0,error.toByte(),value.toByte())
    private val output = ByteArrayOutputStream()
    private fun link(input: ByteArray, ready: () -> Boolean = { true }) =
        SkullLink(DataInputStream(input.inputStream())) { check(ready()); output.write(it) }

    private fun SkullLink.change(before: SkullMode, after: SkullMode) =
        change(before.module) { after.takeIf { _ -> it == before } }

    @Test fun exactModelAndAudioClassOnly() {
        val pair = PairedOutput("A","Sesh ANC",true)
        assertEquals("Skullcandy",pair.hardware?.brand)
        assertEquals("Skullcandy",pair.copy(name="Skullcandy Sesh ANC Active").hardware?.brand)
        assertNull(pair.copy(name="Sesh ANC clone").hardware)
        assertNull(pair.copy(name="Sesh ANC",leSpeaker=true).hardware)
        assertNull(pair.copy(name="Skullcandy").hardware)
        assertNull(pair.copy(audio=false).hardware)
    }

    @Test fun readsTwoSettingsWithoutMakingChanges() {
        val link=link(module(5,2)+module(6,1))
        assertEquals(SkullMode.ANC,link.read(5))
        assertEquals(SkullMode.GAME_ON,link.read(6))
        assertArrayEquals(byteArrayOf(5,90,4,0,1,9,5,0,5,90,4,0,1,9,6,0),output.toByteArray())
    }

    @Test fun staleReadFailedStatusAndUnknownValuesNeverAuthorizeAWrite() {
        assertEquals(SkullMode.OFF, link(module(5,0)).change(SkullMode.ANC,SkullMode.AWARE))
        assertNull(link(module(6,1,1)).change(SkullMode.GAME_OFF,SkullMode.GAME_ON))
        assertNull(link(module(5,200)).change(SkullMode.OFF,SkullMode.ANC))
        assertEquals(24,output.size())
    }

    @Test fun returnsReadbackEvenWhenDifferentFromRequest() {
        val ack = byteArrayOf(5,91,3,0,6,14,0)
        val link = link(module(5,1)+ack+module(5,1))
        assertEquals(SkullMode.ANC,link.change(SkullMode.ANC,SkullMode.AWARE))
        assertArrayEquals(byteArrayOf(5,90,7,0,6,14,0,10,4,4,1),output.toByteArray().copyOfRange(8,19))
        assertEquals(27,output.size())
    }

    @Test fun stopsIfRouteChangesBetweenReadAndWrite() {
        var checks = 0
        val result = runCatching { link(module(6,1)) { ++checks == 1 }.change(SkullMode.GAME_ON,SkullMode.GAME_OFF) }
        assertTrue(result.isFailure)
        assertEquals(8,output.size())
    }

    @Test fun ignoresOtherFramesBoundsLengthsAndFailsClosedOnTruncation() {
        assertEquals(SkullMode.AWARE,link(module(6,0)+module(5,9)).read(5))
        for (input in listOf(byteArrayOf(5,91,-1,-1),module(5,1).copyOf(9),byteArrayOf(4,91,1,0))) {
            assertTrue(runCatching { link(input).read(5) }.exceptionOrNull() is IOException)
        }
    }
}
