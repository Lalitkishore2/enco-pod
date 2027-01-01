package dev.encopod

import java.io.DataInputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class EarFunProfileTest {
    private val air = "earfun air pro 4"
    private val nc = "earfun air 2 nc"
    private val gaiaBuds = "ff040002000a83060055 ff040002000a83070050 "
    private val efBuds = "ef1014025550a7fe "
    private val sent = mutableListOf<String>()

    private fun packet(frames: String) =
        frames.filterNot(Char::isWhitespace).chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun replay(
        name: String, frames: String, change: BudChange? = null,
        batteryOnly: Boolean = false, settingsOnly: Boolean = false
    ): BudReply {
        sent.clear()
        val wire = BudWire(DataInputStream(packet(frames).inputStream()), change, batteryOnly, settingsOnly = settingsOnly) {
            sent.add(it.joinToString("") { b -> "%02x".format(b) })
        }
        return earFunProfile(name)!!.run(wire, serialPort)
    }

    @Test fun exactNamesAndOnlyTheStandardSerialService() {
        val other = UUID.fromString("00007034-0000-1000-8000-00805f9b34fb")
        for (name in listOf("air pro 4", "air pro 4i", "air 2 nc", "air life", "openjump",
            "clip", "clip 2", "wave life", "tune pro", "wave pro 2")) {
            val profile = earFunProfile("earfun $name")!!
            assertEquals("EarFun", profile.brand)
            assertEquals(listOf(serialPort), profile.services)
            assertNull(profile.select(listOf(other)))
            assertTrue(profile.run(BudWire(DataInputStream(byteArrayOf().inputStream()), null) {
                fail("Wrong service")
            }, other).empty)
        }
        for (otherName in listOf("air pro 4", "earfun air pro 4+", "earfun air pro 4 limited",
            "earfun air pro 3", "earfun free 2s", "earfun wave pro", "earfun clip 2x", "earfun uboom x"))
            assertNull(earFunProfile(otherName))
    }

    @Test fun airPro4ReadsSettingsWithTheirOwnWireValues() {
        val result = replay(air, gaiaBuds + "ff040002000a83170064 " +
            "ff040002000a83150001 ff040002000a834a0000 ff040002000a833b0003 " +
            "ff040002000a833d0001 ff040002000a83350002 ff040002000a83390001 " +
            "ff040002000a832f0003 ff040002000a83130000 ff040002000a834800ff")
        assertEquals(mapOf("Left" to 85, "Right" to 80, "Case" to 100), result.battery)
        assertEquals(listOf("ANC", "On", "Balanced", "Natural", "Right only", "75%", "Off", "Never"),
            result.controls.map { it.current })
        assertTrue(sent.all { it.startsWith("ff040000000a03") })
        assertFalse(result.writeAttempted)
        assertEquals(result.battery, replay(air, gaiaBuds + "ff030002000a83170064", batteryOnly = true).battery)
        assertEquals(listOf("ff040000000a0306", "ff040000000a0307", "ff040000000a0317"), sent)
    }

    @Test fun wearIsInvertedAndOnlyAGetCanConfirmTheChange() {
        val change = BudChange(BudControl(WEAR, offOn, 1), 0)
        val before = gaiaBuds + "ff040002000a834a0000 "
        val ack = "ff040001000a834900 "
        val event = "ff040002000a034a0001 "
        assertFalse(replay(air, before + ack + event, change).confirmed)
        assertEquals(listOf("ff040000000a0306", "ff040000000a0307", "ff040000000a034a",
            "ff040001000a034901", "ff040000000a034a"), sent)
        assertTrue(replay(air, before + ack + event + "ff040002000a834a0001", change).confirmed)
        val unchanged = replay(air, before + "ff040002000a834a0000", change)
        assertFalse(unchanged.confirmed)
        assertEquals("On", unchanged.controls.single().current)
    }

    @Test fun airPro4SettingWritesMatchThePublishedVirtualPeerCaptures() {
        // The status replies here are synthetic. Only the outgoing SET frames were captured.
        val before = replay(air, "ff040002000a83150000 ff040002000a834a0000 ff040002000a833b0002 " +
            "ff040002000a833d0000 ff040002000a83350000 ff040002000a83390000", settingsOnly = true)
        fun checkWrite(title: String, choice: String, status: String, expected: String) {
            val control = before.controls.single { it.title == title }
            val change = BudChange(control, control.options.indexOf(choice))
            val result = replay(air, gaiaBuds + status, change)
            assertTrue(result.confirmed)
            assertEquals(expected, sent[3])
            assertEquals(sent[2], sent[4])
            assertEquals(5, sent.size)
        }
        checkWrite("ANC mode", "Wind", "ff040002000a833b0002 ff040002000a833b0001", "ff040001000a033a01")
        checkWrite("Ambient mode", "Natural", "ff040002000a833d0000 ff040002000a833d0001", "ff040001000a033c01")
        checkWrite("Touch controls", "Left only", "ff040002000a83350000 ff040002000a83350003", "ff040001000a033403")
        checkWrite("Voice prompt volume", "25%", "ff040002000a83390000 ff040002000a83390003", "ff040001000a033803")
    }

    @Test fun staleUnsupportedOrUnsolicitedGaiaStatusCannotAuthorizeAWrite() {
        val change = BudChange(BudControl(NOISE, listOf("Off", "ANC", "Ambient"), 1), 2)
        for (bad in listOf("ff040002000a83150000", "ff040002000a83150009", "ff040002000a83150101",
            "ff040002000a03150001", "ff040002000a83140001", "ff040002001d83150001",
            "ff040102000a83150001", "ff050002000a83150001", "ff040003000a8315000100", "ff040002000a831500")) {
            val result = replay(air, gaiaBuds + bad, change)
            assertFalse(result.writeAttempted)
            assertTrue(sent.all { it.startsWith("ff040000") })
        }
        val before = gaiaBuds + "ff040002000a83150001 "
        for (bad in listOf(change.copy(index = 3), change.copy(index = 1),
            change.copy(before = change.before.copy(options = offOn))))
            assertFalse(replay(air, before, bad).writeAttempted)
        assertTrue(replay(air, before + "ff040002000a83150002", change).confirmed)
        assertEquals("ff040001000a031402", sent[3])
    }

    @Test fun gameModeRequiresKnownCompatibleQualityOnConflictingModels() {
        val change = BudChange(BudControl(GAME, offOn, 0), 1)
        for (quality in listOf("08", "80", "02")) {
            assertFalse(replay(air, gaiaBuds + "ff040002000a832f00$quality ff040002000a83130000", change).writeAttempted)
            assertEquals("ff040000000a032f", sent.last())
        }
        assertTrue(replay(air, gaiaBuds + "ff040002000a832f0000 ff040002000a83130000 ff040002000a83130001", change).confirmed)
        assertEquals("ff040001000a031201", sent[4])
        for (name in listOf("earfun clip 2", "earfun air pro 4i")) {
            assertFalse(replay(name, efBuds + "ef2100010405fe ef2030010102fe", change).writeAttempted)
            assertEquals(listOf("ef10140000fe", "ef21000000fe"), sent)
            assertTrue(replay(name, efBuds + "ef2100010001fe ef2030010102fe ef2030010203fe", change).confirmed)
            assertEquals("ef2035010203fe", sent[3])
        }
    }

    @Test fun earFunFramesUsePerModelNoiseAndPromptTables() {
        val result = replay(nc, efBuds + "ef1018016465fe ef2080010304fe ef2030010102fe " +
            "ef2190010203fe ef2120010304fe ef2130010506fe")
        assertEquals(mapOf("Left" to 85, "Right" to 80, "Case" to 100), result.battery)
        assertEquals(listOf("Wind", "Off", "On", "50%", "90 min"), result.controls.map { it.current })
        assertEquals(listOf("50%", "75%", "100%"), result.controls[3].options)
        val change = BudChange(result.controls.first(), 1)
        val before = efBuds + "ef2080010304fe "
        assertTrue(replay(nc, before + "ef2085010405fe ef2080010405fe", change).confirmed)
        assertEquals(listOf("ef10140000fe", "ef20800000fe", "ef2085010405fe", "ef20800000fe"), sent)
        assertFalse(replay(nc, before + "ef2085010405fe", change).confirmed)
        assertFalse(replay(nc, before + "ef2080010400fe", change).confirmed)
        assertEquals("ANC", replay("earfun air pro 4i", "ef2080010304fe", settingsOnly = true).controls.single().current)
        assertEquals("ef20800000fe", sent.first())
    }

    @Test fun invalidBatteryOrMalformedEarFunFramesBlockWrites() {
        val change = BudChange(BudControl(GAME, offOn, 0), 1)
        for (bad in listOf("ef1014015556fe", "ef101402ffff00fe", "ef10140255ff56fe", "ef101402555000fe",
            "ef1014025550a700", "ee1014025550a7fe", "ef1018025550a7fe")) {
            assertFalse(replay("earfun air life", "$bad ef2030010102fe", change).writeAttempted)
            assertEquals(listOf("ef10140000fe"), sent)
        }
        for (bad in listOf("ef2030010001fe", "ef2030010103fe", "ef2030010102ff",
            "ef203002010003fe", "ef20300101", "ef2035010102fe", "ef2030010203fe")) {
            assertFalse(replay("earfun air life", efBuds + bad, change).writeAttempted)
            assertEquals(listOf("ef10140000fe", "ef20300000fe"), sent)
        }
    }

    @Test fun bufferedStatusOnALiveSocketCannotAuthorizeOrConfirmAWrite() {
        for (staleBeforeWrite in listOf(true, false)) {
            val input = PipedInputStream()
            var writes = 0
            val waits = mutableListOf<Long>()
            PipedOutputStream(input).use { device ->
                val change = BudChange(BudControl(GAME, offOn, 0), 1)
                val wire = BudWire(DataInputStream(input), change, pause = { waits.add(it) }) { request ->
                    val reply = when (request.u(1) * 256 + request.u(2)) {
                        0x1014 -> if (staleBeforeWrite) efBuds + "ef2030010102fe" else efBuds
                        0x2030 -> if (staleBeforeWrite) "ef2030010203fe" else "ef2030010102fe"
                        0x2035 -> {
                            writes++
                            "ef2035010203fe ef2030010203fe"
                        }
                        else -> error("Unexpected command")
                    }
                    device.write(packet(reply))
                }
                val result = earFunProfile("earfun air life")!!.run(wire, serialPort)
                assertFalse(result.confirmed)
                assertEquals(if (staleBeforeWrite) 0 else 1, writes)
                assertEquals(!staleBeforeWrite, 3000L in waits)
                assertEquals(if (staleBeforeWrite) "On" else "Off", result.controls.single().current)
            }
        }
    }

    @Test fun noInventedCaseOrUnsupportedControlsAndOnlyKnownTimerCodes() {
        val life = replay("earfun air life", efBuds + "ef2030010203fe ef213001ff00fe")
        assertEquals(listOf("ef10140000fe", "ef20300000fe", "ef21300000fe"), sent)
        assertEquals(listOf("On", "Never"), life.controls.map { it.current })
        assertNull(life.battery["Case"])
        val clip = replay("earfun clip", "ef2340010203fe ef2030010102fe ef2120010102fe ef2130010506fe",
            settingsOnly = true)
        assertEquals(listOf("Bass enhancement", GAME, "Voice prompt volume"), clip.controls.map { it.title })
        assertTrue(clip.battery.isEmpty())
        val phones = replay("earfun wave pro 2", "ef1014015556fe ef2080010506fe ef2030010102fe " +
            "ef2190010203fe ef2120010506fe ef2130010607fe")
        assertEquals(mapOf("Device" to 85), phones.battery)
        assertEquals(listOf("ANC 1", "Off", "On", "100%", "120 min"), phones.controls.map { it.current })
        assertTrue(replay("earfun wave life", "ef2080010506fe", settingsOnly = true).empty)
        val change = BudChange(phones.controls.last(), 5)
        assertTrue(replay("earfun tune pro", "ef1014015556fe ef2130010607fe ef213001ff00fe", change).confirmed)
        assertEquals("ef213501ff00fe", sent[2])
    }
}
