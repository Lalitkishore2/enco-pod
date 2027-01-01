package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class StatusTest {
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
