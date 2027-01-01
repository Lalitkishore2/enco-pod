package dev.encopod

import java.io.DataInputStream
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class HonorProfileTest {
    // Synthetic MBB frames. The fixed frames have checksums calculated independently of BudWire.
    private val pro = "honor earbuds 3 pro"
    private val cells = "5a001000010801014a020364544a03030000005536"
    private val ultra = "5a0007002b2a010202016372"
    private val off = "5a0007002b2a010200001531"
    private val wear = "5a0006002b11010101dfe2"
    private val cycle = "5a0009002b190101020201021ca6"
    private val eq = "5a000b002b6d0101050203040506aa56"
    private val sent = mutableListOf<String>()

    private fun frame(command: Int, body: String): String {
        val data = hexBytes(body)
        val packet = bytes(0x5a,0,3+data.size,0,0x2b,command) + data
        val crc = packet.xmodem()
        return (packet + bytes(crc shr 8,crc)).joinToString("") { "%02x".format(it) }
    }

    private fun run(name: String, input: String, change: BudChange? = null,
                    batteryOnly: Boolean = false, settingsOnly: Boolean = false): BudReply {
        sent.clear()
        val wire = BudWire(DataInputStream(hexBytes(input).inputStream()),change,batteryOnly,
            settingsOnly=settingsOnly) { packet -> sent.add(packet.joinToString("") { "%02x".format(it) }) }
        return honorProfile(name)!!.run(wire,serialPort)
    }

    @Test fun exactNamesOnlyAndNoHuaweiFallback() {
        for (name in listOf("honor","honor earbuds","earbuds x3","honor earbuds 3 pro 2",
            "honor choice earbuds x7i","honor choice earbuds clip","huawei freebuds 3 pro","honor speaker"))
            assertNull(name,honorProfile(name))
        assertNull(huaweiProfile(pro))
        for (name in listOf(pro,"honor earbuds se","honor earbuds x3 lite","honor earbuds x3 se",
            "honor earbuds a2","honor earbuds clip x5")) {
            val profile = honorProfile(name)!!
            assertEquals("HONOR",profile.brand)
            assertNull(profile.select(listOf(UUID.randomUUID())))
            assertEquals(serialPort,profile.select(listOf(serialPort)))
        }
    }

    @Test fun batterySettingsAndBatteryOnlyHaveDifferentRequests() {
        val all = run(pro,cells+ultra+wear+cycle)
        assertEquals(mapOf("Left" to 100,"Right" to 84,"Case" to 74),all.battery)
        assertEquals(listOf("ANC · Ultra","On","All three"),all.controls.map { it.current })
        assertEquals(listOf("5a0009000108010002000300fbb9","5a0005002b2a0100427e",
            "5a0005002b110100772a","5a0007002b1901000200ff0f"),sent)
        assertEquals(all.battery,run(pro,cells+ultra,batteryOnly=true).battery)
        assertEquals(1,sent.size)
        assertEquals(all.controls,run(pro,ultra+wear+cycle,settingsOnly=true).controls)
        assertEquals(3,sent.size)
        assertTrue(run(pro,cells.dropLast(2)+"00",batteryOnly=true).empty)
    }

    @Test fun levelAndModeChangeOrderAndOnlyFreshReadbackConfirms() {
        val noise = run(pro,ultra,settingsOnly=true).controls.single()
        val change = BudChange(noise,0)
        val ack = "5a0009002b047f04000186a08420"
        assertTrue(run(pro,ultra+ack+off,change).confirmed)
        assertEquals(listOf("5a0005002b2a0100427e","5a0007002b0401020002f26f","5a0005002b2a0100427e"),sent)
        assertFalse(run(pro,ultra+ack,change).confirmed)
        assertFalse(run(pro,ultra+frame(3,"01020000"),change).confirmed)
        assertFalse(run(pro,ultra+ultra,change).confirmed)
        val intelligent = BudChange(noise.copy(selected=0),4)
        assertTrue(run(pro,off+"5a0007002b2a010203015043",intelligent).confirmed)
        assertEquals("5a0007002b0401020103d17f",sent[1])
        for (bad in listOf(off,ultra.dropLast(2)+"00",frame(0x2a,"01020401"),frame(0x2a,"01020203"),
            frame(0x2a,"0102020101020201"),frame(0x2a,"0102020181020201"),frame(0x2a,"01030201"))) {
            assertFalse(run(pro,bad,change).writeAttempted)
            assertEquals(1,sent.size)
        }
    }

    @Test fun x3ReadsListedIdsAndGameWhileX3iOnlyReadsListedIds() {
        val x3 = "honor earbuds x3"
        val x3i = "honor earbuds x3i"
        val game = "5a0006002b70010100e0a5"
        val all = run(x3,ultra+eq+game,settingsOnly=true)
        assertEquals(listOf("ANC · Ultra","Bass boost","Off"),all.controls.map { it.current })
        assertEquals(listOf("5a0005002b2a0100427e","5a0007002b6d010001003edc","5a0005002b700100db71"),sent)
        val change = BudChange(all.controls.last(),1)
        assertTrue(run(x3,game+"5a0006002b70010101f084",change).confirmed)
        assertEquals("5a0006002b710101018630",sent[1])
        assertTrue(run(x3i,game,change).empty)
        assertTrue(sent.isEmpty())
        val preset = run(x3i,eq,settingsOnly=true).controls.single()
        assertEquals(listOf("Default","Bass boost","Treble boost"),preset.options)
        assertEquals(1,sent.size)
        val pick = BudChange(preset,2)
        assertTrue(run(x3i,eq+"5a000b002b6d010106020304050664b6",pick).confirmed)
        assertEquals("5a0006002b6e010106399e",sent[1])
        assertFalse(run(x3i,eq+frame(0x6d,"0101060203000506"),pick).confirmed)
        assertFalse(run(x3i,eq+frame(0x6f,"010106"),pick).confirmed)
        for (body in listOf("010105","010105020105","0101050203040505","010105020304050b",
            "0101050203040607","0101050203060504","01010502030405067f0400000001")) {
            assertFalse(run(x3i,frame(0x6d,body),pick).writeAttempted)
            assertEquals(1,sent.size)
        }
    }

    @Test fun oneBasedStrengthsDoNotInheritTheZeroBasedLayout() {
        val model = "honor earbuds 4"
        val setting = run(model,ultra,settingsOnly=true).controls.single()
        assertEquals("ANC · Moderate",setting.current)
        val change = BudChange(setting,3)
        assertTrue(run(model,ultra+frame(0x2a,"01020301"),change).confirmed)
        assertEquals(frame(4,"01020103"),sent[1])
        assertFalse(run(model,frame(0x2a,"01020001"),change).writeAttempted)
        assertEquals(1,sent.size)
        assertFalse(run(model,ultra,BudChange(setting,8)).writeAttempted)
        assertEquals(1,sent.size)
    }

    @Test fun wearSwitchAndHoldCycleRequireTheDocumentedLayouts() {
        val controls = run(pro,off+wear+cycle,settingsOnly=true).controls
        val detect = BudChange(controls[1].copy(selected=0),1)
        assertTrue(run(pro,"5a0006002b11010100cfc3"+wear,detect).confirmed)
        assertEquals("5a0006002b10010101a956",sent[1])
        assertFalse(run(pro,frame(0x11,"010102"),detect).writeAttempted)
        val hold = BudChange(controls.last(),2)
        assertTrue(run(pro,cycle+"5a0009002b190101030201037a33",hold).confirmed)
        assertEquals("5a0009002b18010103020103c252",sent[1])
        assertFalse(run(pro,frame(0x19,"010102020103"),hold).writeAttempted)
        assertFalse(run(pro,cycle+frame(0x19,"010103020102"),hold).confirmed)
    }

    @Test fun ecoUsesModelSpecificIdsAndNoLegacySwitches() {
        val name = "honor choice earbuds x5 pro"
        val bass = frame(0x6d,"010102")
        val settings = run(name,ultra+bass,settingsOnly=true)
        assertEquals(listOf("ANC · Moderate","Bass boost"),settings.controls.map { it.current })
        assertEquals(2,sent.size)
        val treble = BudChange(settings.controls.last(),2)
        assertTrue(run(name,bass+frame(0x6d,"010164"),treble).confirmed)
        assertEquals(frame(0x6e,"010164"),sent[1])
        assertFalse(run(name,frame(0x6d,"0101020203000102"),treble).writeAttempted)
        assertTrue(run(name,wear,BudChange(BudControl(WEAR,offOn,1),0)).empty)
        assertTrue(sent.isEmpty())
        val x5e = "honor choice earbuds x5e"
        val high = run(x5e,frame(0x6d,"0101c8"),settingsOnly=true).controls.single()
        assertEquals("Standard",high.current)
        assertTrue(run(x5e,frame(0x6d,"0101c8")+frame(0x6d,"0101cb"),BudChange(high,7)).confirmed)
        assertEquals(frame(0x6e,"0101cb"),sent[1])
        assertEquals(listOf("Off","ANC"),run("honor choice earbuds x7e",off,settingsOnly=true).controls.single().options)
    }
}
