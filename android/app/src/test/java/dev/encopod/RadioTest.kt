package dev.encopod

import java.io.DataInputStream
import org.junit.Assert.*
import org.junit.Test

class RadioTest {
    @Test fun airPodsReportUsesOrientationAndDoesNotInventUnknownCells() {
        fun report(body:String)=airPodsReport(hexBytes("071901"+body).copyOf(27))
        val normal=report("1420208315")!!
        assertEquals(normal,report("1420003825"))
        assertEquals(setOf("Left"),normal.charging)
        assertEquals(mapOf("Left" to 30,"Right" to 80,"Case" to 50),normal.cells)
        assertEquals(mapOf("Device" to 100),report("0a2000fa1f")!!.cells)
        assertNull(report("142020ffee"))
        assertNull(report("a420201342"))
        assertNull(airPodsReport(bytes(7,25,1)))
    }

    @Test fun advertisementsAcceptTheAndroidRangeWithoutChangingClassicLinkRules() {
        val radio=NearbyReports("OnePlus Nord Buds 4")
        val id="46:11:22:33:44:55"
        for (level in listOf(-128,127,32767)) radio.accept(id,"OnePlus Nord Buds 4",level,1,null)
        assertTrue(radio.fresh(1).isEmpty())
        for (level in listOf(-127,-53,0,20,126)) {
            radio.accept(id,"OnePlus Nord Buds 4",level,2,null)
            assertEquals(level,radio.fresh(2).single().level)
        }
        assertFalse(signalMatches(id,id,20))
        assertFalse(signalMatches(id,id,0))
    }

    @Test fun radioCandidatesStaySeparateAndExpire() {
        val radio=NearbyReports("Enco Buds3 Pro+")
        val first="46:11:22:33:44:55"
        val second="47:11:22:33:44:55"
        radio.accept(first,"Other", -38,100,null)
        radio.accept(second,null, -30,100,null)
        assertTrue(radio.fresh(100).isEmpty())
        radio.accept(first,"OPPO Enco Buds3 Pro+",-47,250,null)
        radio.accept(second,"OPPO Enco Buds3 Pro+",-50,260,null)
        val cells=RadioBattery("Fast Pair",mapOf("Left" to 82))
        radio.accept(first,null,-45,280,cells)
        assertEquals(listOf(cells,null),radio.fresh(300).map { it.battery })
        assertEquals(first,radio.fresh(4770).single().id)
        assertTrue(radio.fresh(5000).isEmpty())
    }
    @Test fun signalWithoutFreshBatteryDoesNotKeepAnOldReadingAlive() {
        val radio=NearbyReports("AirPods Pro")
        val id="46:11:22:33:44:55"
        val cell=RadioBattery("AirPods Pro", mapOf("Case" to 50),approximate=true)
        radio.accept(id,null,-46,20,cell)
        radio.accept(id,"AirPods Pro",-47,4200,null)
        assertEquals(cell,radio.fresh(4201).single().battery)
        assertNull(radio.fresh(4600).single().battery)
    }

    @Test fun companionLinksOnlyAppearForRelevantDevices() {
        assertEquals("com.heytap.headset",deviceGuide("OnePlus Nord Buds 4")?.app)
        assertEquals("com.boAt.hearables",deviceGuide("boAt Nirvana Ion")?.app)
        assertNull(deviceGuide("boAt Rockerz 518")?.app)
        assertTrue(deviceGuide("Rockerz 518")!!.help!!.contains("rockerz-518"))
        assertFalse(deviceGuide("Apple AirPods Max 2")!!.detail.contains("case"))
        assertEquals("com.noise.audio",deviceGuide("Noise Master Buds Max")?.app)
        assertEquals("com.samsung.android.app.watchmanager",deviceGuide("Galaxy Buds3 (A1C3)")?.app)
        assertEquals("com.noise.audio",deviceGuide("Noise Buds 1")?.app)
        assertEquals("com.noise.audio",deviceGuide("Master Buds Open")?.app)
        assertNull(deviceGuide("Noise Buds VS102")?.app)
        assertTrue(deviceGuide("Alex's AirPods Pro")?.help?.startsWith("https://support.apple.com/")==true)
        assertNull(deviceGuide("NoAirPods"))
        assertEquals("app.skullcandy",deviceGuide("Sesh ANC")?.app)
        assertEquals("com.realme.link",deviceGuide("realme Buds T310")?.app)
        assertEquals("com.oceanwing.soundcore",deviceGuide("Anker soundcore Space A40")?.app)
        assertEquals("com.corelink.earfun",deviceGuide("EarFun Air Pro 4")?.app)
        assertEquals("com.hihonor.magichome",deviceGuide("HONOR Earbuds 3 Pro")?.app)
        assertTrue(deviceGuide("boAt Airdopes 141 Elite ANC")!!.detail.contains("Balanced"))
        assertFalse(deviceGuide("boAt Airdopes 141")!!.detail.contains("Balanced"))
        assertTrue(deviceGuide("JBL Live Beam 3")!!.detail.contains("case screen"))
        assertFalse(deviceGuide("JBL Live Buds 3")!!.detail.contains("case screen"))
        assertFalse(deviceGuide("AirPods 4")!!.detail.contains("stem"))
        assertEquals("com.noise.audio",deviceGuide("ALT Buds Open")?.app)
        assertNull(hardwareProfile("ALT Buds Open"))
        assertNull(hardwareProfile("JBL Live Beam 3"))
        assertNull(deviceGuide("Unknown"))
    }

    private fun events(s:String): FastPairInfo {
        val result=FastPairInfo()
        DataInputStream(hexBytes(s).inputStream()).use { input ->
            runCatching { while (input.available()>0) result.read(input) }.getOrElse {
                if (it !is java.io.IOException) throw it
            }
        }
        return result
    }

    @Test fun readsTheSelectedHeadsetWithoutSendingCommands() {
        // Same framing and cell bytes as the physical pair. Synthetic IDs.
        val hello="03010003 013246 03020006 461122334455 "
        val report=events(hello+"03030003 6464ff")
        assertEquals("46:11:22:33:44:55",report.address)
        assertEquals(mapOf("Left" to 100,"Right" to 100),report.cells)
        assertEquals(mapOf("Device" to 0),events("03030001 80").cells)
        assertEquals(mapOf("Left" to 87,"Right" to 65),events("03030003 57417f").cells)
        assertTrue(events("03030003 6464").cells.isEmpty())
        assertTrue(events("0303ffff 00").cells.isEmpty())
        assertNull(events("03020006 000000000000").address)
    }

    @Test fun fastPairChargingFlagsBelongOnlyToValidCurrentCells() {
        val report=events("03030003 8089ff")
        assertEquals(mapOf("Left" to 0,"Right" to 9),report.cells)
        assertEquals(setOf("Left","Right"),report.charging)
        assertEquals(setOf("Device"),events("03030001 e4").charging)
        val new=events("03030003 8089ff 03030003 647fda")
        assertEquals(mapOf("Left" to 100,"Case" to 90),new.cells)
        assertEquals(setOf("Case"),new.charging)
    }

    @Test fun parsesOnlyWellFormedBatteryFields() {
        val observed="00 70 01020304050607 11 88 34 6464ff"
        assertEquals(mapOf("Left" to 100,"Right" to 100),fastPairCells(hexBytes(observed)))
        assertEquals(mapOf("Left" to 0,"Case" to 90),fastPairCells(hexBytes("00 20 1234 21 ffff 33 807fda")))
        for (bad in listOf(observed.dropLast(2),observed+"ff",observed.replace("34 64","35 64"),
            "0033646464","003312","123456","00 20 1234 11 55 33 70feff")) {
            assertTrue(bad,fastPairCells(hexBytes(bad)).isEmpty())
        }
    }
}
