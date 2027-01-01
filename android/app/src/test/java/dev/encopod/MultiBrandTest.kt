package dev.encopod

import java.io.DataInputStream
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

internal fun hexBytes(s: String): ByteArray =
    s.filterNot(Char::isWhitespace).chunked(2).map { it.toInt(16).toByte() }.toByteArray()

class MultiBrandTest {
    private val packets = mutableListOf<ByteArray>()
    private fun run(name: String, input: String, change: BudChange? = null): BudReply {
        packets.clear()
        val profile = hardwareProfile(name)!!
        val wire = BudWire(DataInputStream(hexBytes(input).inputStream()), change) { packets.add(it) }
        return profile.run(wire,profile.services.first())
    }

    @Test fun namesAndServicesNeverAuthorizeAnUnknownDevice() {
        assertNull(hardwareProfile("Unknown earbuds"))
        assertNull(hardwareProfile("Galaxy Buds2 Pro speaker"))
        assertNull(hardwareProfile("Bose Mini II SoundLink"))
        assertNull(hardwareProfile("boAt Rockerz 518"))
        assertNull(PairedOutput("A","Sesh ANC",true,leSpeaker=true).hardware)
        assertNull(PairedOutput("A","WH-1000XM5",false).hardware)
        assertNull(hardwareProfile("Galaxy Buds2 Pro")!!.select(listOf(UUID.randomUUID())))
        assertNotNull(hardwareProfile("Galaxy Buds2 Pro (F13E)"))
        assertNotNull(hardwareProfile("CMF Buds Pro 2"))
        assertNotNull(hardwareProfile("HUAWEI FreeBuds 5i"))
        assertNotNull(hardwareProfile("Bose QuietComfort Earbuds"))
        assertNotNull(hardwareProfile("OnePlus Buds 3"))
    }

    @Test fun galaxyBasicStatusGivesOnlyBattery() {
        val body=hexBytes("60 01 38 62 00 00 00 32")
        val check=body.xmodem()
        val data=(bytes(0xfd,10,0x10)+body+bytes(check,check shr 8,0xdd)).joinToString("") { "%02x".format(it) }
        val result=run("Galaxy Buds3 Pro",data)
        assertEquals(mapOf("Left" to 56,"Right" to 98,"Case" to 50),result.battery)
        assertTrue(result.controls.isEmpty() && packets.isEmpty())
        assertTrue(run("Galaxy Buds3 Pro",data.replace("3862","3863")).empty)
    }

    @Test fun boatAirohaOnlyRequestsBattery() {
        val report="055b0400d40c0001 055d0500d60c00003c 055d04000b000033"
        val tws=run("boAt Airdopes Flex 454 ANC",report)
        assertEquals(mapOf("Right" to 60,"Case" to 51),tws.battery)
        assertTrue(tws.controls.isEmpty())
        assertEquals(3,packets.size)
        assertNull(run("boAt Airdopes Flex 454 ANC",report.dropLast(2)+"00").battery["Case"])
        assertEquals(mapOf("Device" to 60),run("Rockerz 333 Pro",report).battery)
        assertEquals(2,packets.size)
    }

    @Test fun boatWuqiHasFixedReadOrderAndRequiresReadback() {
        fun reply(id:Int,vararg data:Int):String {
            val head=bytes(9,255,0,0,1,1,id,10+data.size,0,*data)
            return (head+head.sum().toByte()).joinToString("") { "%02x".format(it) }
        }
        val hello=reply(5,80,91,45)
        val model="boAt Nirvana Ion ANC"
        val before=run(model,hello+reply(12,1)+reply(9,0)+reply(10,1))
        assertEquals(listOf("ANC","Off","On"),before.controls.map { it.current })
        assertEquals(mapOf("Left" to 80,"Right" to 91,"Case" to 45),before.battery)
        assertArrayEquals(hexBytes("08ee00000001050a0006"),packets.first())
        val change=BudChange(before.controls.first(),2)
        assertTrue(run(model,hello+reply(12,1)+reply(12,2),change).confirmed)
        assertArrayEquals(hexBytes("08ee00000002050b00020a"),packets[2])
        assertFalse(run(model,hello+reply(12,1),change).confirmed)
        assertFalse(run(model,hello+reply(12,0),change).confirmed)
        assertEquals(2,packets.size)
        assertTrue(run(model,hello.dropLast(2)+"00").empty)
        assertNull(run(model,reply(5,80,90,0)).battery["Case"])
        assertNull(hardwareProfile("boAt Nirvana Ion ANC X"))
        assertNull(hardwareProfile(model)!!.select(listOf(serialPort)))
    }

    @Test fun galaxyRequiresAnActualValueAfterWriting() {
        val status = "fd1010610a04645a0100113800031122012155dd"
        val model = "Galaxy Buds2 Pro"
        val before = run(model,status)
        assertTrue(packets.isEmpty())
        assertEquals(listOf("ANC","Dynamic","Off"),before.controls.map { it.current })
        assertEquals(mapOf("Left" to 100,"Right" to 90,"Case" to 56),before.battery)
        val change = BudChange(before.controls.first(),2)
        assertFalse(run(model,status+status,change).confirmed)
        assertFalse(run(model,status,change).confirmed)
        assertTrue(run(model,status+"fd05104278027fd2dd",change).confirmed)
        assertArrayEquals(hexBytes("fd04007802b2a1dd"),packets.single())
        assertTrue(run(model,status+"fd1010610a04645a0100113800031122024265dd",change).confirmed)
        assertTrue(run(model,status.replace("2155","0055"),change).empty)
        assertTrue(packets.isEmpty())
    }

    @Test fun seshCanChangeASettingWithOneReadAndOneVerification() {
        val status = "055b0600010905000002"
        val before = run("Sesh ANC",status+"055b0600010906000001")
        assertEquals(listOf("ANC","On"),before.controls.map { it.current })
        val change = BudChange(before.controls.first(),2)
        val after = run("Sesh ANC",status+"055b0300060e00"+"055b0600010905000009",change)
        assertTrue(after.confirmed)
        assertEquals(3,packets.size)
        assertArrayEquals(hexBytes("055a0700060e000a040401"),packets[1])
        assertFalse(run("Sesh ANC","055b0600010905000009",change).confirmed)
        assertEquals(1,packets.size)
    }

    @Test fun seshUsesOnlyExistingPresetGroupsAndVerifiesTheActiveGroup() {
        val prefix = "055b0600010905000002 055b0600010906000000"
        val chip = "055b0a00000a0600414231353632"
        val path = "055b0a00000a06000100000034f2"
        val table = "055b1800000a140003000100000060f20100000061f20100000062f2"
        val music = "055b0600010900000001"
        val state = chip+path+table+music
        val control = run("Sesh ANC",prefix+state).controls.last()
        assertEquals(listOf("Music","Podcast","Movie"),control.options)
        assertEquals("Bass boost",run("Sesh ANC Active",prefix+state).controls.last().options[2])
        val change = BudChange(control,2)
        assertTrue(run("Sesh ANC",state+"055b05000009000000 055b0600010900000003",change).confirmed)
        assertArrayEquals(hexBytes("055a05000009000003"),packets[4])
        assertTrue(packets.none { it.le(4) == 0x0a01 })
        for (bad in listOf(state.replace("60f2","7cf2"),state.replace("34f2","0100"),
            state.replace("61f2","60f2"),state.dropLast(2)+"04")) {
            assertTrue(run("Sesh ANC",bad,change).empty)
            assertTrue(packets.none { it.le(4) == 0x0900 })
        }
    }

    @Test fun seshFourGroupLayoutKeepsCustomAvailableWithoutProgrammingIt() {
        // AB1562 layout with two sample-rate entries on the first two groups.
        val status = "055b08000109050000020000 055b0600010906000001"
        val chip = "055b0b00000a070041423135363200"
        val path = "055b0a00000a06000100000034f2"
        val table = "055b2600000a220004000200000060f201007af20200000061f201007af2"+
            "0100000062f2010000007cf2"
        val reply = run("Sesh ANC",status+chip+path+table+"055b0600010900000004")
        assertEquals(listOf("ANC","On","Custom"),reply.controls.map { it.current })
        assertEquals(listOf("Music","Podcast","Movie","Custom"),reply.controls.last().options)
        assertEquals(listOf(0x901,0x901,0xa00,0xa00,0xa00,0x901),packets.map { it.le(4) })
    }

    @Test fun boseUsesSignedBandRangesAndRejectsOtherProductIds() {
        val name = "Bose QC Ultra Headphones"
        val hello = "0001030131 00030303406601"
        val low = "01070308 f60afe00 f60a0602"
        val reply = run(name,hello+"0202030441ffff00"+low+"0118040104 011b030101")
        assertEquals(listOf("-2","+6","On"),reply.controls.map { it.current })
        assertEquals(65,reply.battery["Device"])
        val change = BudChange(reply.controls.first(),13)
        val high = "01070308 f60a0300 f60a0602"
        assertTrue(run(name,hello+low+high+high,change).confirmed)
        assertArrayEquals(hexBytes("010702020300"),packets[3])
        assertFalse(run(name,hello.replace("4066","4039")+low,change).confirmed)
        assertEquals(2,packets.size)
        assertFalse(run(name,hello+low+"0107040105"+high,change).confirmed)
    }

    @Test fun cmfVerifiesProductSequenceAndIntegrity() {
        fun response(cmd: Int, seq: Int, value: String): String {
            val data = hexBytes(value)
            val frame = bytes(0x55,0x20,1,cmd,cmd shr 8,data.size,0,seq)+data
            val crc = frame.modbus()
            return (frame+bytes(crc,crc shr 8)).joinToString("") { "%02x".format(it) }
        }
        assertEquals(0x4b37,"123456789".toByteArray().modbus())
        val hello = response(0x4001,0,"01")+response(0x401c,1,"84b1")
        val status = hello + response(0x4007,2,"0302D80342043C") + "5520011e4006000301070002040011ba" +
            response(0x4041,4,"02")+response(0x400e,5,"010101")
        val model = "CMF Buds 2 Plus"
        val result = run(model,status)
        assertEquals(listOf("Transparency","Off","On"),result.controls.map { it.current })
        assertEquals(88,result.battery["Left"])
        val change = BudChange(result.controls.first(),0)
        val noise = response(0x401e,2,"010700020400")
        assertTrue(run(model,hello+noise+response(0x700f,3,"")+response(0x401e,4,"010500"),change).confirmed)
        assertArrayEquals(hexBytes("0ff0030003010500"),packets[3].copyOfRange(3,11))
        assertTrue(run("CMF Buds Pro 2",status).empty)
        assertEquals(2,packets.size)
        assertFalse(run(model,hello+noise.dropLast(2)+"aa",change).confirmed)
        assertEquals(3,packets.size)
    }

    @Test fun nord4BatteryRefreshStopsAfterCorrelatedBatteryWithMatchingSignature() {
        val hello="aa100000008101090000ff77d0ab4514028e"
        val battery="aa0f00000681030800000302da016403ff"
        val model="OnePlus Nord Buds 4"
        val profile=hardwareProfile(model)!!
        val stream=java.io.PipedInputStream()
        java.io.PipedOutputStream(stream).use { out ->
            val wire=BudWire(DataInputStream(stream),null,batteryOnly=true) {
                packets.add(it)
                when (it.le(4)) {
                    0x0100 -> out.write(hexBytes(hello))
                    0x0106 -> out.write(hexBytes(battery))
                    0x0103 -> Unit
                    else -> fail("Unexpected command")
                }
            }
            val result=profile.run(wire,profile.services.first())
            assertEquals(mapOf("Left" to 100,"Right" to 90),result.battery)
            assertTrue(result.controls.isEmpty())
            assertEquals(listOf(0x100,0x103,0x106),packets.map { it.le(4) })
        }
        val valid="aa0b0000038102040000147006"
        assertTrue(run(model,hello+valid.replace("147006","146806")+battery).empty)
        assertEquals(2,packets.size)
        assertEquals(90,run(model,hello+valid+battery).battery["Right"])
        assertTrue(run(model,hello+valid+battery.replace("02da","01da")).battery.isEmpty())
        assertTrue(run(model,hello.replace("ff77","fe77")).empty)
        assertEquals(2,packets.size)
        assertTrue(run(model,hello,BudChange(BudControl(GAME,offOn,0),1)).empty)
        assertEquals(listOf(0x100,0x103,0x106),packets.map { it.le(4) })
    }

    @Test fun heyMelodyChecksModelCapabilityAndModelSpecificPresetIndex() {
        val hello = "aa 0a0000 0081 01 0300 008005 aa 0b0000 0381 02 0400 00143c06"
        val status = hello+"aa0f0000068103080000030164025a033c" +
            "aa0b00000c8104040000010102 aa0900000f810502000001 aa0b00000d8106040000010601"
        val model = "OnePlus Buds 3"
        val result = run(model,status)
        assertEquals(listOf("ANC","Bass","On"),result.controls.map { it.current })
        assertEquals(60,result.battery["Case"])
        val change = BudChange(result.controls[1],2)
        val eq = "aa0900000f810302000001 aa080000068404010000 aa0900000f810502000002"
        assertTrue(run(model,hello+eq,change).confirmed)
        assertArrayEquals(hexBytes("aa080000060404010002"),packets[3])
        assertTrue(run("OnePlus Buds Pro 2",status).empty)
        assertEquals(2,packets.size)
        assertFalse(run(model,hello.replace("8005","8001")+eq,change).confirmed)
        assertEquals(2,packets.size)
        val nord = hello.replace("143c06","145006")
        val read = run("OnePlus Nord Buds 3",nord+status.drop(hello.length).replace("0502000001","0502000003"))
        assertEquals(listOf("Off","Balanced","On"),read.controls.map { it.current })
    }

    @Test fun sonyNegotiatesFunctionsAndPreservesVoiceAndLevel() {
        fun round(seq: Int, data: String, sent: Int = seq): String {
            val packet = sonyFrame(1,sent xor 1,byteArrayOf())+sonyFrame(12,seq,hexBytes(data))
            return packet.joinToString("") { "%02x".format(it) }
        }
        val model = "WF-1000XM5"
        val hello = round(0,"0100030000000000")+round(1,"07000221016b01")
        val mode = "6717010100010f"
        val reply = run(model,hello+round(0,"23013e003c00")+round(1,mode))
        assertArrayEquals(hexBytes("3e0c000000000200000e3c"),packets[0])
        assertArrayEquals(hexBytes("3e010100000000023c"),packets[1])
        assertEquals(mapOf("Left" to 62,"Right" to 60),reply.battery)
        assertEquals("ANC",reply.controls.single().current)
        val change = BudChange(reply.controls.first(),2)
        val after = run(model,hello+round(0,mode)+"3e010000000000013c"+round(1,"6717010101010f",sent=0),change)
        assertTrue(after.confirmed)
        assertArrayEquals(hexBytes("6817010101010f"),packets[6].copyOfRange(7,14))
        assertTrue(run(model,round(0,"0100030000000000")+round(1,"070000"),change).empty)
        assertEquals(4,packets.size)
    }

    @Test fun batteryOnlyCheckEndsBeforeSettingsQueries() {
        val input = hexBytes("5A001000010801014A020364544A03030000005536")
        val profile = hardwareProfile("HUAWEI FreeBuds 5i")!!
        val wire = BudWire(DataInputStream(input.inputStream()),null,batteryOnly=true) { packets.add(it) }
        val result = profile.run(wire,serialPort)
        assertEquals(84,result.battery["Right"])
        assertTrue(result.controls.isEmpty())
        assertEquals(1,packets.size)
    }

    @Test fun skullBatteryMapsRolesValidatesThePeerAndKeepsPartialResults() {
        fun read(data: String): Map<String,Int> {
            packets.clear()
            val profile = hardwareProfile("Sesh ANC")!!
            val wire = BudWire(DataInputStream(hexBytes(data).inputStream()),null,true) { packets.add(it) }
            return profile.run(wire,profile.services.first()).battery
        }
        val first = "055b0400d40c0001 055b0300d60c00 055d0500d60c00003c"
        val peers = "055b0a00000a0600414231353632 055b0600000d00000508"
        val partner = "055d0d00010d0508055d0500d60c000058"
        val box = "055d04000b000033"
        assertEquals(mapOf("Left" to 88,"Right" to 60,"Case" to 51),read(first+peers+partner+box))
        assertArrayEquals(hexBytes("055a0b00010d0508055a0300d60c00"),packets[4])
        assertEquals(mapOf("Right" to 60),read(first+peers+partner.replace("0508","0507")+box.replace("33","ff")))
        assertEquals(mapOf("Left" to 60),read(first.replace("0c0001","0c0000")))
        assertTrue(read(first.replace("0c0001","0c0002")).isEmpty())
        assertEquals(1,packets.size)
        val other = "055b0a00000a0600414231353638 055d0500d60c000100"
        assertEquals(mapOf("Right" to 60,"Left" to 0),read(first+other+box.replace("33","00")))
    }

    @Test fun deviceRefreshCanBypassANonresponsiveBatteryQuery() {
        val profile=hardwareProfile("HUAWEI FreeBuds 5i")!!
        val input=hexBytes("5A 00 07 00 2B 2A 01 02 02 02 53 11").inputStream()
        val wire=BudWire(DataInputStream(input),null,settingsOnly=true) { packets.add(it) }
        val result=profile.run(wire,profile.services.first())
        assertEquals("Awareness",result.controls.single().current)
        assertEquals(0x2a2b,packets.single().le(4))
        assertTrue(result.battery.isEmpty())
    }

    @Test fun failedSettingDoesNotInventAStateOrEraseOtherRows() {
        val game=BudControl(GAME,offOn,0)
        val noise=BudControl(NOISE,listOf("Off","ANC","Transparency"),1)
        val old=BudReply(listOf(game,noise),mapOf("Left" to 63))
        val change=BudChange(game,1)
        val uncertain=old.afterChange(change,BudReply(issue="Refused"))
        assertEquals(listOf(noise),uncertain.controls)
        assertEquals(63,uncertain.battery["Left"])
        assertFalse(uncertain.confirmed)
        val next=old.afterChange(change,BudReply(listOf(game.copy(selected=1)),confirmed=true))
        assertEquals(listOf("On","ANC"),next.controls.map { it.current })
        assertTrue(next.confirmed)
    }

    @Test fun batteryOnlyProfilesDoNotPromiseHardwareSettings() {
        for (device in listOf("boAt Airdopes Flex 454 ANC","HUAWEI FreeClip"))
            assertFalse(hardwareProfile(device)!!.supportsSettings)
        for (device in listOf("boAt Nirvana Ion ANC","HUAWEI FreeBuds 5i","Sesh ANC","Galaxy Buds2 Pro"))
            assertTrue(hardwareProfile(device)!!.supportsSettings)
    }

    @Test fun huaweiBatteryAndNoiseMatchIndependentFrames() {
        val reply = run("HUAWEI FreeBuds Pro 2",
            "5A 00 10 00 01 08 01 01 4A 02 03 64 54 4A 03 03 00 00 00 55 36" +
            "5A 00 07 00 2B 2A 01 02 02 02 53 11")
        assertEquals(mapOf("Left" to 100,"Right" to 84,"Case" to 74),reply.battery)
        assertEquals("Awareness",reply.controls.first().current)
        assertArrayEquals(hexBytes("5A 00 09 00 01 08 01 00 02 00 03 00 FB B9"),packets[0])
        assertArrayEquals(hexBytes("5A 00 05 00 2B 2A 01 00 42 7E"),packets[1])
    }

    @Test fun noWriteOnStaleStateUnknownIndexOrFailedIntegrity() {
        val off = "5A 00 07 00 2B 2A 01 02 00 00 15 31"
        val name = "HUAWEI FreeBuds 6"
        val noise = run(name,"5A 00 10 00 01 08 01 01 4A 02 03 64 54 4A 03 03 00 00 00 55 36"+off).controls.first()
        for (change in listOf(BudChange(noise,9), BudChange(noise.copy(selected=1),2),BudChange(noise,0))) {
            assertFalse(run(name,off,change).confirmed)
            assertEquals(1,packets.size)
        }
        assertFalse(run(name,off.dropLast(2)+"00",BudChange(noise,2)).confirmed)
        assertEquals(1,packets.size)
        val confirmed = run(name,off+"5A 00 07 00 2B 2A 01 02 02 02 53 11",BudChange(noise,2))
        assertTrue(confirmed.confirmed)
        assertEquals("Awareness",confirmed.controls.single().current)
        assertArrayEquals(hexBytes("5A 00 07 00 2B 04 01 02 02 00 B4 4F"),packets[1])
        assertFalse(run(name,off+off,BudChange(noise,2)).confirmed)
        assertTrue(run(name,off,BudChange(noise,2)).controls.isEmpty())
    }
}
