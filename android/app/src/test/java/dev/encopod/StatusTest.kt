package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class StatusTest {
    @Test fun companionLinkRequiresTheSelectedSupportedModel() {
        val selected = "03:00:00:00:00:00"
        fun device(name:String) = PairedOutput(selected,name,true)
        assertFalse(offersHeyMelody(null,null))
        assertFalse(offersHeyMelody(selected,null))
        assertFalse(offersHeyMelody(selected,device("Sesh ANC")))
        assertFalse(offersHeyMelody(selected,device("Unknown speaker")))
        assertFalse(offersHeyMelody(null,device(MODEL)))
        assertFalse(offersHeyMelody(selected,device(MODEL).copy(address="04:00:00:00:00:00")))
        assertFalse(offersHeyMelody(selected,device(MODEL).copy(leSpeaker=true)))
        assertTrue(offersHeyMelody(selected,device(MODEL)))
        assertTrue(offersHeyMelody(selected,device("OnePlus Buds 3")))
    }

    @Test fun nearbyRequiresAReadingFromTheSelectedDevice() {
        val address = "03:01:23:45:67:AB"
        assertTrue(signalMatches(address,address.lowercase(),-53))
        assertFalse(signalMatches(address,"02:00:00:00:00:00",-55))
        assertFalse(signalMatches(address,"04:01:23:45:67:AB",-45))
        for (invalid in listOf(-32768,-128,0,127)) assertFalse(signalMatches(address,address,invalid))
    }

    @Test fun playerPanelCannotReplaceAPlayerWithTheSameSessionNumber() {
        val sessions=PlayerSessions()
        assertFalse(sessions.register("player",0))
        assertTrue(sessions.register("player",12))
        assertTrue(sessions.register("player",12))
        assertFalse(sessions.register("other",12))
        assertEquals(setOf(12),sessions.ids)
        assertTrue(sessions.change("player",12,false))
        assertTrue(sessions.ids.isEmpty())
    }
    @Test fun unknownBrandHasPhoneToolsWithoutPhantomHardwareControls() {
        val state = Status(audio=true, stage="Audio connected", deviceName="TWS")
        assertEquals("TWS",state.title)
        assertEquals("Audio connected",state.summary)
        assertEquals("Battery 0%",state.copy(standardBattery=0).summary)
        assertEquals("Battery 78%",state.copy(standardBattery=78).summary)
        for (key in Shortcut.entries) {
            assertEquals(key==Shortcut.PHONE_EQ,key.describe(state,phoneLinked=true).available)
        }
    }

    @Test fun bluetoothBatteryReportIsOnePercentageOnly() {
        assertEquals(0,standardLevel(byteArrayOf(0)))
        assertEquals(100,standardLevel(byteArrayOf(100)))
        for (bad in listOf(null,byteArrayOf(),byteArrayOf(-1),byteArrayOf(101),byteArrayOf(10,90)))
            assertNull(standardLevel(bad))
    }

    @Test fun batterySourcesBelongToOneConnectionAndKeepZeroDistinctFromUnknown() {
        val pair = "03:00:00:00:00:00"
        val connected = Status(audio=true,stage="Audio connected",deviceName="TWS",batteryAddress=pair)
        val current = connected.withSystemLevel(pair,0)
        assertEquals("Battery 0%",current.summary)
        assertEquals(current,current.withSystemLevel("04:00:00:00:00:00",96))
        assertEquals(current,current.withSystemLevel(pair,101))
        assertEquals(connected,current.withSystemLevel(pair,-1))
        val cells = current.withCells(pair,mapOf("Left" to 51, "Right" to 0,"Case" to 255))
        assertEquals("L 51%   R 0%",cells.summary)
        assertEquals(cells,cells.withCells("04:00:00:00:00:00",mapOf("Left" to 75)))
        assertEquals("Battery 0%",cells.withCells(pair,emptyMap()).summary)
        assertEquals("Disconnected",Status().withSystemLevel(pair,78).summary)
    }

    @Test fun locatorIsShortPulsedAndBounded() {
        val samples = locatorSamples()
        assertEquals(6*AuditionNoise.RATE,samples.size)
        assertTrue(samples.all { it.toInt() in -8192..8192 })
        for (second in samples.toList().chunked(AuditionNoise.RATE)) {
            assertEquals(0,second.first().toInt())
            assertTrue(second.any { it.toInt() > 1000 })
            assertTrue(second.takeLast(5000).all { it.toInt() == 0 })
        }
    }
    @Test fun pairedNameIsModelSpecific() {
        assertTrue(isModel("OPPO Enco Buds3 Pro+"))
        assertTrue(isModel("Enco Buds 3 Pro+"))
        assertFalse(isModel("OPPO Enco Buds3 Pro"))
        assertFalse(isModel("OPPO Enco Air4 Pro"))
        assertFalse(isModel(null))
        assertFalse(isModel("OPPO Enco Buds3 Pro+ copy"))
    }

    @Test fun statusDoesNotInventMissingBatteryOrPower() {
        assertEquals("Disconnected", Status().summary)
        val buds = BudsState(Cell(83,false),null,Cell(42,true))
        assertEquals("L 83%   Case 42% ↑", Status(audio=true,buds=buds).summary)
    }

    @Test fun selectedPairUsesBondAndAddressIndependentlyOfBrand() {
        val id = "01:23:45:67:89:AB"
        for (name in listOf("TWS i12", null, "Air 2", "Enco Buds3 Pro", MODEL)) {
            assertTrue("A chosen bonded pair should work for $name", matchesPair(id,id,true))
            assertFalse(matchesPair(id,"02:23:45:67:89:AB",true))
            assertFalse(matchesPair(id,id,false))
            assertFalse(matchesPair(null,id,true))
            assertEquals(name==MODEL,isModel(name))
        }
    }

    @Test fun bluetoothMediaSupportsHeadphonesAndSpeakersButExcludesCallsAndPhoneAudio() {
        assertTrue(bluetoothMedia(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertTrue(bluetoothMedia(android.media.AudioDeviceInfo.TYPE_BLE_HEADSET))
        assertTrue(bluetoothMedia(android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER))
        assertFalse(bluetoothMedia(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        assertFalse(bluetoothMedia(android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
    }
}
