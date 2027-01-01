package dev.encopod

import org.junit.Assert.*
import org.junit.Test
import java.io.DataInputStream
import java.util.UUID

class HeadphoneSettingsTest {
    private val sent=mutableListOf<ByteArray>()
    private fun run(name:String,stream:ByteArray,change:BudChange?=null,serviceIndex:Int=0,batteryOnly:Boolean=false):BudReply {
        sent.clear()
        val profile=hardwareProfile(name)!!
        val wire=BudWire(DataInputStream(stream.inputStream()),change,batteryOnly) { sent.add(it) }
        return profile.run(wire,profile.services[serviceIndex])
    }

    private fun info(body:String,seq:Int=0,part:Int=0):ByteArray {
        val data=hexBytes(body)
        return bytes(seq,0x27,2,part,data.size)+data
    }
    private val headset="boAt Rockerz Plus 450 ANC"
    private val status="0101D0 0203010203 0C0100 180101 190100"

    @Test fun boatWritesOneSettingAndNeedsIndependentReadback() {
        for (model in listOf(headset,"boAt Nirvana Eutopia 2 ANC","Airdopes Prime 702 ANC")) {
            val data=if (model== "Airdopes Prime 702 ANC") status.replace("0101D0","0103D04B30") else status
            val read=run(model,info(data))
            assertEquals(listOf("Off","On","Off"),read.controls.map { it.current })
            assertEquals(if (model.startsWith("Air")) mapOf("Left" to 80,"Right" to 75,"Case" to 48)
                else mapOf("Device" to 80),read.battery)
            val changes=listOf("0C0100" to "0C0101","180101" to "180100","190100" to "190101")
            val frames=listOf("0135010003010101","013201000100","0133010003010101")
            changes.forEachIndexed { i,(old,next) ->
                val change=BudChange(read.controls[i],1-read.controls[i].selected)
                val after=run(model,info(data)+info(data.replace(old,next),2),change)
                assertTrue(after.confirmed)
                assertEquals(3,sent.size)
                assertArrayEquals(hexBytes(frames[i]),sent[1])
                assertEquals(0x27,sent[2].u(1))
                assertFalse(run(model,info(data)+info(data,2),change).confirmed)
                assertFalse(run(model,info(data.replace(old,next)),change).writeAttempted)
                assertFalse(run(model,info(data)+info(data.replace(old,next),1),change).confirmed)
            }
        }
    }

    @Test fun boatRejectsBadFramesAndWrongModels() {
        val profile=hardwareProfile(headset)!!
        assertNull(profile.select(listOf(UUID.randomUUID())))
        assertNull(hardwareProfile("boAt Rockerz 450"))
        assertNull(hardwareProfile("boAt Rockerz Plus 550 ANC"))
        assertEquals(3,run(headset,info("0101D002",part=16)+info("03010203 0C0100 180101 190100",part=17)).controls.size)
        assertTrue(run(headset,info(status,part=17)).empty)
        assertTrue(run(headset,info(status+"0101D0")).empty)
        assertTrue(run(headset,info(status+"0A02FF")).empty)
        assertTrue(run(headset,info("0C0100 180101 190100")).empty)
        assertTrue(run(headset,info(status),batteryOnly=true).controls.isEmpty())
        assertEquals("Dual connection",run("boAt Airdopes ProClip",info(status)).controls.single().title)
        val change=BudChange(run(headset,info(status)).controls.first(),1)
        assertFalse(run(headset,info(status)+info(status.replace("010203","010204"),2),change).confirmed)
        assertFalse(run(headset,info(status)+hexBytes("013502000100"),change).confirmed)
        assertEquals(3,sent.size)
    }

    private fun round(n:Int,data:String,seq:Int=n) =
        sonyFrame(1,seq xor 1,byteArrayOf()) + sonyFrame(12,n,hexBytes(data))

    @Test fun sonyUsesAdvertisedFactoryIdsAndPreservesCustomSlots() {
        val model="WH-1000XM4"
        val hello=round(0,"01007000")+round(1,"07000151")
        val caps=round(0,"510106150C 0000 1000 1100 1200 1300 1400 1500 1600 1700 A000 A100 A200")
        val query=hello+caps+round(1,"570100060A0A0A0A0A0A")
        val start=run(model,query,serviceIndex=1).controls.single()
        assertEquals(9,start.options.size)
        val change=BudChange(start,start.options.indexOf("Bass boost"))
        val ack=sonyFrame(1,1,byteArrayOf())
        val after=run(model,query+ack+round(0,"570116060E0A0A0A0A0A",1),change,1)
        assertTrue(after.confirmed)
        assertArrayEquals(sonyFrame(12,0,hexBytes("58011600")),sent[8])
        assertFalse(run(model,query+ack,change,1).confirmed)
        // A repeated device sequence after the write is a retransmission, even with a matching preset.
        assertFalse(run(model,query+ack+round(1,"570116060E0A0A0A0A0A"),change,1).confirmed)
        val custom=run(model,hello+caps+round(1,"5701A006110D0C0D0C0C"),change,1)
        assertFalse(custom.writeAttempted)
        assertTrue(custom.detail!!.contains("custom"))
        assertTrue(run(model,hello+round(0,"510106150200000000"),change,1).empty)
        assertTrue(run(model,hello+round(0,"510106150200001003FF"),change,1).empty)
        assertTrue(run(model,hello+caps+round(1,"570100060A0A"),change,1).empty)
    }

    @Test fun eqOnlySonyHeadphonesDoNotShowNoiseControls() {
        val hello=round(0,"0100030000000000")+round(1,"0700015001")
        val stream=hello+round(0,"5100061503000010001600")+round(1,"570010060A0A0A0A0A0A")
        for (name in listOf("WH-CH520","Sony WH-CH530","WH-XB700","WH-H910N","WH-XB910N")) {
            assertEquals("Bright",run(name,stream).controls.single().current)
            assertTrue(run(name,hello,batteryOnly=true).empty)
            assertEquals(4,sent.size)
        }
        assertNull(hardwareProfile("WH-CH520 Pro"))
    }
}
