package dev.encopod

import java.io.DataInputStream
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class SoundcoreProfileTest {
    private val a40="Soundcore Space A40"
    private val sent=mutableListOf<ByteArray>()
    private fun frame(cmd:Int, body:ByteArray=byteArrayOf(), ok:Int=1):ByteArray {
        val packet=bytes(9,255,0,0,ok,cmd shr 8,cmd,body.size+10,(body.size+10) shr 8)+body
        return packet+packet.sum().toByte()
    }
    private fun session(frames:ByteArray, change:BudChange?=null, name:String=a40, batteryOnly:Boolean=false):BudReply {
        sent.clear()
        val profile=hardwareProfile(name)!!
        return profile.run(BudWire(DataInputStream(frames.inputStream()),change,batteryOnly) { sent.add(it) },serialPort)
    }
    private fun state(id:String,size:Int,serial:Int=16,firmware:String="06.43")=ByteArray(size).apply {
        this[2]=5; this[3]=3
        val versions=if (serial==16 || serial==14) firmware+firmware else firmware
        (versions+id).toByteArray().copyInto(this,serial-versions.length)
    }
    private fun space()=state("3936",143).apply {
        bytes(2,48,1,0,1,0).copyInto(this,117)
        this[123]=1; this[124]=15; this[127]=1
    }

    @Test fun exactIdentityAndServiceAreRequired() {
        val p=hardwareProfile("ANKER Soundcore Space A40")!!
        val expected=UUID.fromString("0cf12d31-fac3-4553-bd80-d6832e7b3936")
        assertEquals(expected,p.select(listOf(serialPort,expected)))
        assertNull(p.select(listOf(serialPort,hardwareProfile("soundcore Liberty 4 NC")!!.services.first())))
        assertNull(hardwareProfile("Soundcore Space A40 Max"))
        assertNull(hardwareProfile("A40"))
        val result=session(frame(0x101,space()))
        assertArrayEquals(bytes(8,238,0,0,0,1,1,10,0,2),sent.single())
        assertEquals("Model A3936 · Firmware 06.43",result.detail)
        assertEquals(mapOf("Left" to 100,"Right" to 60,"Case" to 15),result.battery)
        assertEquals(listOf(NOISE,GAME,"Dual connection","Touch tones"),result.controls.map { it.title })
        val battery=session(frame(0x101,space()),batteryOnly=true)
        assertTrue(battery.controls.isEmpty())
        assertEquals(result.battery,battery.battery)
    }

    @Test fun preserveNoiseBytesAndConfirmOnlyFromNewState() {
        val old=space()
        val reply=frame(0x101,old)
        val control=session(reply).controls.first()
        assertEquals("Off",control.current)
        val change=BudChange(control,1)
        val updated=old.clone().apply { this[117]=0 }
        val ack=frame(0x681)
        assertFalse(session(reply+ack,change).confirmed)
        assertFalse(session(reply+ack+reply,change).confirmed)
        assertFalse(session(reply+frame(0x681,ok=0)+frame(0x101,updated),change).confirmed)
        assertTrue(session(reply+ack+frame(0x601,bytes(0,48,1,0,1,0))+frame(0x101,updated),change).confirmed)
        assertEquals(3,sent.size)
        assertArrayEquals(bytes(0,48,1,0,1,0),sent[1].copyOfRange(9,15))
        assertEquals(6,sent[1].u(5)); assertEquals(129,sent[1].u(6))
        assertFalse(session(frame(0x101,updated),change).writeAttempted)
        assertEquals(1,sent.size)
    }

    @Test fun malformedFramesWrongModelsAndOldFirmwareFailClosed() {
        val change=BudChange(session(frame(0x101,space())).controls.first(),1)
        for (bad in listOf(frame(0x101,space().copyOf(130)),frame(0x101,space().apply { this[16]=0 }),
                frame(0x101,space().apply { this[6]=0; this[11]=0 }),
                frame(0x101,space()).apply { this[12]=0 },frame(0x101,space()).dropLast(2).toByteArray())) {
            assertTrue(session(bad,change).empty)
            assertEquals(1,sent.size)
        }
        fun game(version:String)=session(frame(0x101,state("3959",91,firmware=version)),
            name="soundcore R50i NC").controls.any { it.title==GAME }
        assertFalse(game("01.59"))
        assertTrue(game("01.60"))
        assertFalse(session(frame(0x101,space().apply { this[126]=1 })).controls.any { it.title=="Dual connection" })
    }

    @Test fun steppedBatteriesAndMissingCaseAreNotConfused() {
        val clip=state("3388",66,14).apply { this[2]=0; this[3]=9; this[35]=-1 }
        assertEquals(mapOf("Left" to 10,"Right" to 100),
            session(frame(0x101,clip),name="soundcore AeroClip").battery)
        val r50=state("3959",91).apply { this[2]=7; this[3]=10 }
        assertEquals(mapOf("Left" to 70,"Right" to 100),
            session(frame(0x101,r50),name="soundcore P30i").battery)
        val q30=state("3028",67,44).apply { this[0]=4 }
        assertEquals(mapOf("Device" to 80),session(frame(0x101,q30),name="soundcore Life Q30").battery)
    }

    @Test fun gameModeIsIndependentlyReadBackOnP20i() {
        val name="soundcore P20i"
        val data=state("3949",88)
        val reply=frame(0x101,data)
        val change=BudChange(session(reply,name=name).controls.single { it.title==GAME },1)
        data[71]=1
        assertTrue(session(reply+frame(0x187)+frame(0x101,data),change,name).confirmed)
        assertArrayEquals(bytes(1,135,11,0,1),sent[1].copyOfRange(5,10))
    }
}
