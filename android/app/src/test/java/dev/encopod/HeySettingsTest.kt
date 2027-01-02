package dev.encopod

import java.io.DataInputStream
import java.io.InputStream
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

// These devices report their capabilities but regularly skip the model ID.
// Queue responses only after their matching request, including unsolicited events.
class HeySettingsTest {
    private val nord4 = "OnePlus Nord Buds 4"
    private val nord3r = "OnePlus Nord Buds 3r"
    private val sent = mutableListOf<ByteArray>()
    private val writes get() = sent.filter { it.u(5)==4 }

    private fun run(name:String, caps:String, change:BudChange?=null, id:String?=null,
                    battery:String?="030164026403ff", onlyBattery:Boolean=false, replyOffset:Int=0,
                    answer:(Int,ByteArray)->String?):BudReply {
        sent.clear()
        val profile=hardwareProfile(name)!!
        val queue=java.util.ArrayDeque<Int>()
        val input=object:InputStream() {
            override fun available()=queue.size
            override fun read()=queue.pollFirst() ?: -1
        }
        fun reply(cmd:Int,seq:Int,hex:String) {
            val data=hexBytes(hex)
            (bytes(170,data.size+7,0,0,cmd,cmd shr 8,seq,data.size,0)+data)
                .forEach { queue.addLast(it.toInt() and 255) }
        }
        val wire=BudWire(DataInputStream(input),change,onlyBattery) { frame ->
            sent.add(frame)
            val cmd=frame.le(4)
            assertEquals(frame.size,frame.u(1)+2)
            assertEquals(frame.size,frame.le(7)+9)
            val body=when(cmd) {
                0x100 -> "00"+caps
                0x103 -> {
                    if (id==null) reply(0x0204,0,"01010264")
                    id
                }
                0x106 -> battery?.let { "00"+it }
                else -> answer(cmd,frame.copyOfRange(9,frame.size))
            }
            if (body!=null) reply(cmd or 0x8000,frame.u(6)+replyOffset,body)
        }
        return profile.run(wire,profile.services.first())
    }

    @Test fun chargingSurvivesASettingsReadbackWithoutInventingMissingCells() {
        val initial=run(nord4,"ff77d0ab4514028e",battery="0301e402ff0389",onlyBattery=true) { _,_ -> null }
        assertEquals(mapOf("Left" to 100,"Case" to 9),initial.battery)
        assertEquals(setOf("Left","Case"),initial.charging)
        val change=BudChange(BudControl(GAME,offOn,0),1)
        assertEquals(initial.charging,initial.afterChange(change,BudReply()).charging)
        val next=BudReply(battery=mapOf("Left" to 98))
        assertTrue(initial.afterChange(change,next).charging.isEmpty())
    }

    @Test fun realmeT310HasItsOwnModeCodesAndPresetOrder() {
        val name="realme Buds T310"
        val caps="bf1f5a2045044000"
        var noise="01"
        fun peer(cmd:Int,body:ByteArray):String? = when(cmd) {
            0x10c -> "000101"+noise
            0x10f -> "0002"
            0x10d -> "00050500060111011a011b01"
            0x404 -> { assertArrayEquals(bytes(1,1,8),body); noise="08"; "00" }
            else -> null
        }
        val info=run(name,caps,id="00123c06",answer=::peer)
        assertEquals("Model ID · 063C12",info.detail)
        assertEquals("Clear Vocals",info.controls.single { it.title==ONBOARD_EQ }.current)
        assertTrue(info.controls.any { it.title=="Wind noise reduction" })
        val before=info.controls.single { it.title==NOISE }
        assertEquals("Off",before.current)
        val after=run(name,caps,BudChange(before,1),"00123c06",answer=::peer)
        assertTrue(after.confirmed)
        assertEquals("ANC",after.controls.single().current)
        assertEquals(1,writes.size)
    }

    @Test fun realmeSilentIdRequiresBothSignatureAndBattery() {
        val name="realme Buds T300"
        val ok=run(name,"eb7550830510") { cmd,_ -> if(cmd==0x10f) "0001" else null }
        assertEquals("Bass Boost",ok.controls.single().current)
        for ((caps,level) in listOf("eb7550830511" to "010150","eb7550830510" to null)) {
            assertTrue(run(name,caps,battery=level) { _,_ -> error("No control queries") }.empty)
        }
        assertNull(hardwareProfile("realme Buds T300 Plus"))
    }

    @Test fun realmeIndependentSequenceIsLimitedToKnownModels() {
        val result=run("realme Buds T110","8f0c",id="00122806",replyOffset=24) {cmd,_ ->
            assertEquals(0x10d,cmd)
            "000205000601"
        }
        assertEquals(GAME,result.controls.single().title)
        assertTrue(run("realme Buds T310","bf1f5a2045044000",id="00123c06",replyOffset=24) { _,_ ->
            error("Stale reply")
        }.empty)
    }

    @Test fun realmeSharedIdsNeedTheRightSignature() {
        assertNotNull(hardwareProfile("realme Buds Air 6 Pro"))
        assertTrue(run("realme Buds Air 5 Pro","9b2c5080",id="00120c06") { _,_ -> error("Wrong profile") }.empty)
        assertEquals("Nature Balance",run("realme Buds Air 5 Pro","bf2f5a64",id="00120c06") {cmd,_ ->
            if(cmd==0x10f) "0000" else null
        }.controls.single().current)
    }

    @Test fun nord3rOneAwakeBudCanStillReadSettingsAndNeverOffersAnc() {
        val result=run(nord3r,"ff74d0a305140006",battery="010264") { cmd,_ ->
            when(cmd) {
                0x10d -> "00050500110106001b011e00"
                0x10f -> "0001"
                else -> fail("Unexpected command $cmd").let { null }
            }
        }
        assertEquals(mapOf("Right" to 100),result.battery)
        assertEquals(mapOf(ONBOARD_EQ to "Bass",GAME to "Off","Dual connection" to "On","3D audio" to "On"),
            result.controls.associate { it.title to it.current })
        assertTrue(writes.isEmpty())
    }

    @Test fun nord4UsesActualStatusListAndDecodesTwoByteTransparency() {
        val result=run(nord4,"ff77d0ab4514028e") { cmd,_ ->
            when(cmd) {
                0x10c -> "0001010001"
                0x10d -> "000705000400110106011b001d012800"
                0x10f -> "0001"
                else -> null
            }
        }
        assertEquals(2,result.battery.size)
        assertEquals(mapOf(NOISE to "Transparency",ONBOARD_EQ to "Serenade",GAME to "Off",WEAR to "Off",
            "Dual connection" to "On","3D audio" to "Off","BassWave" to "On"),
            result.controls.associate { it.title to it.current })
        assertTrue(writes.isEmpty())
    }

    @Test fun missingAncReplyDoesNotStarveEqOrSwitches() {
        val result=run(nord4,"ff77d0ab4514028e",id="00147006") { cmd,_ ->
            when(cmd) {
                0x10d -> "000211012801"
                0x10f -> "0002"
                else -> null
            }
        }
        assertEquals(setOf(ONBOARD_EQ,GAME,"Dual connection"),result.controls.map { it.title }.toSet())
        assertTrue(writes.isEmpty())
    }

    @Test fun gameSwitchUsesModelSpecificIdRechecksStateAndWaitsForApplication() {
        for ((model,caps,key) in listOf(Triple(nord3r,"ff74d0a305140006",6),Triple(nord4,"ff77d0ab4514028e",40))) {
            val change=BudChange(BudControl(GAME,offOn,0),1)
            var reads=0
            val result=run(model,caps,change) { cmd,data ->
                when(cmd) {
                    0x10d -> {
                        assertTrue(data.drop(1).contains(key.toByte()))
                        "0001%02x%02x".format(key,if (++reads<3) 0 else 1)
                    }
                    0x403 -> "00"
                    else -> null
                }
            }
            assertTrue(model,result.confirmed)
            assertArrayEquals(bytes(key,1),writes.single().copyOfRange(9,11))
        }
    }

    @Test fun noiseReportsAndSettersUseDifferentMasks() {
        val options=listOf("Off","ANC","Transparency")
        val result=run(nord4,"ff77d0ab4514028e",BudChange(BudControl(NOISE,options,1),2)) { cmd,_ ->
            when(cmd) {
                0x10c -> if(writes.isEmpty()) "00010120" else "0001010001"
                0x404 -> "00"
                else -> null
            }
        }
        assertTrue(result.confirmed)
        assertArrayEquals(bytes(1,1,4),writes.single().copyOfRange(9,12))
    }

    @Test fun optionalIdentityStillRequiresAnExactSignatureAndLiveBattery() {
        val change=BudChange(BudControl(GAME,offOn,0),1)
        val good="ff74d0a305140006"
        for ((signature,id,level) in listOf(Triple(good,"00147006","010150"),Triple(good,"01","010150"),
                Triple(good,"0054","010150"),Triple("ff77d0ab4514028e",null,"010150"),
                Triple(good,null,"0101ff"),Triple(good,null,"0201500160"))) {
            val result=run(nord3r,signature,change,id,level) { cmd,_ ->
                if(cmd==0x10d) "00010600" else "00"
            }
            assertFalse(result.confirmed)
            assertTrue(writes.isEmpty())
        }
        assertTrue(run(nord4,"ff77d0ab4514028e",onlyBattery=true) { _,_ -> error("Unexpected settings query") }.controls.isEmpty())
        assertEquals(listOf(0x100,0x103,0x106),sent.map { it.le(4) })
    }

    @Test fun ackWithoutNewStateIsNotConfirmationAndStaleValuesPreventWrites() {
        val change=BudChange(BudControl(ONBOARD_EQ,listOf("Balanced","Bass","Serenade"),0),1)
        for (current in listOf("0000","0002")) {
            val result=run(nord3r,"ff74d0a305140006",change) { cmd,_ ->
                if(cmd==0x10f) current else "00"
            }
            assertFalse(result.confirmed)
            assertEquals(if(current=="0000") 1 else 0,writes.size)
        }
    }

    @Test fun otherObservedProfilesCanReadSwitchesWithoutAModelResponse() {
        val devices=mapOf("OnePlus Nord Buds 2r" to "eb7450830510",
            "OPPO Enco Buds2 Pro" to "eb7450830510", "OPPO Enco Buds3 Pro" to "ff74d0a305140202",
            "OPPO Enco Air3i" to "cb74508b0108", "OPPO Enco Air5" to "ff77d0ab0514028e")
        for ((name,signature) in devices) {
            val result=run(name,signature) { cmd,_ -> if (cmd==0x10d) "000206012801" else null }
            assertEquals(name,BudControl(GAME,offOn,1),result.controls.single())
            assertTrue(writes.isEmpty())
        }
    }

    @Test fun refusedNoiseChangeShowsTheReasonWithoutASecondWrite() {
        val change=BudChange(BudControl(NOISE,listOf("Off","ANC","Transparency"),0),1)
        val result=run(nord4,"ff77d0ab4514028e",change) { cmd,_ ->
            if (cmd==0x10c) "00010108" else "0e"
        }
        assertTrue(result.issue.orEmpty().contains("earbud"))
        assertEquals(1,writes.size)
        assertFalse(result.confirmed)
        assertTrue(result.controls.isEmpty())
    }

    @Test fun secondaryHeyServiceIsRestrictedToDocumentedModels() {
        val alt=UUID.fromString("00001107-d102-11e1-9b23-00025b00a5a5")
        for (name in listOf("OnePlus Nord Buds 2r","OnePlus Nord Buds 2","OPPO Enco Buds2 Pro","OnePlus Buds Z2")) {
            val model=hardwareProfile(name)!!
            assertEquals(alt,model.select(listOf(alt,UUID.fromString(Protocol.UUID))))
            assertNull(model.select(listOf(serialPort)))
        }
        assertNull(hardwareProfile(nord4)!!.select(listOf(alt)))
    }
}
