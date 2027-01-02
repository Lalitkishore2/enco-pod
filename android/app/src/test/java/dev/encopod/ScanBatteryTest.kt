package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class ScanBatteryTest {
    private val pair=PairedOutput("03:00:00:00:00:01","AirPods Pro",true)
    private val connected=Status(audio=true,deviceName=pair.title,batteryAddress=pair.address)
    private val reading=RadioBattery(pair.title,mapOf("Right" to 0,"Case" to 50),setOf("Right"),true)

    @Test fun matchedReadingsCarryOnlyReportedPartsAndFlags() {
        val result=connected.withScannedBattery(pair,pair,reading)
        assertEquals(reading.cells,result.hardwareBattery)
        assertEquals(reading.charging,result.hardwareCharging)
        assertTrue(result.hardwareApproximate)
    }

    @Test fun reconnectsSwitchesAndDisconnectionsRejectLateReadings() {
        assertSame(connected,connected.withScannedBattery(pair,pair.copy(),reading))
        assertSame(connected,connected.withScannedBattery(pair,null,reading))
        for (state in listOf(connected.copy(audio=false),connected.copy(deviceName="Other"),
            connected.copy(batteryAddress="03:00:00:00:00:02"))) {
            assertSame(state,state.withScannedBattery(pair,pair,reading))
        }
    }
}
