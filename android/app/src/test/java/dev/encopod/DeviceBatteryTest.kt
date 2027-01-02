package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class DeviceBatteryTest {
    private val id="03:00:00:00:00:01"
    private val connected=Status(audio=true,deviceName="Bluetooth device",batteryAddress=id,standardBattery=54)

    @Test fun combinedBatteryAndCaseStayVisibleWithoutGuessingEitherEar() {
        val both=connected.withCells(id,mapOf("Case" to 72,"Device" to 0))
        assertEquals(listOf("Device" to Cell(0,false),"Case" to Cell(72,false)),both.batteryParts())
        assertEquals("Battery 0%   Case 72%",both.batterySummary)
        assertEquals("Battery 54%   Case 0%",connected.withCells(id,mapOf("Case" to 0)).batterySummary)
        assertTrue(both.copy(audio=false).batteryParts().isEmpty())
    }

    @Test fun partialEarbudReportsNeverCopyThePhoneLevelToTheMissingSide() {
        val right=connected.withCells(id,mapOf("Right" to 100,"Case" to 127),setOf("Right","Case"),true)
        assertEquals(listOf("Left" to null,"Right" to Cell(100,true)),right.batteryParts())
        assertEquals("R 100% ↑",right.batterySummary)
        assertEquals(setOf("Right"),right.hardwareCharging)
        val plugged=right.afterBatteryPoll(id,mapOf("Right" to 99),null,setOf("Right","Case"))
        assertEquals(setOf("Right"),plugged.hardwareCharging)
        assertEquals("R 99% ↑",plugged.summary)
        val fresh=right.afterBatteryPoll(id,mapOf("Right" to 97),null)
        assertEquals("R 97%",fresh.summary)
        assertFalse(fresh.hardwareApproximate)
        assertTrue(fresh.hardwareCharging.isEmpty())
    }

    @Test fun missedPollMarksLastReadingsUntilAnotherReadingOrDisconnection() {
        val first=connected.withCells(id,mapOf("Left" to 37,"Right" to 58))
        val old=first.afterBatteryPoll(id,emptyMap(),null)
        assertEquals("Last reported · L 37%   R 58%",old.summary)
        assertEquals(old,old.afterBatteryPoll("other",mapOf("Right" to 25),null))
        assertEquals("Battery 51%",old.afterBatteryPoll(id,emptyMap(),51).summary)
        assertEquals("L 44%",old.afterBatteryPoll(id,mapOf("Left" to 44),null).summary)
        assertEquals("Battery 54%",connected.afterBatteryPoll(id,emptyMap(),null).summary)
    }
}
