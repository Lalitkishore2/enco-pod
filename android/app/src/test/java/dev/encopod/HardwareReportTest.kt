package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class HardwareReportTest {
    private val address="03:00:00:00:00:01"
    private val title="OnePlus Nord Buds 3r"
    private val connected=Status(audio=true,deviceName=title,batteryAddress=address,
        hardwareBattery=mapOf("Right" to 78))
    private val eq=BudControl(ONBOARD_EQ,listOf("Balanced","Bass","Serenade"),2)
    private val reply=BudReply(listOf(eq,BudControl(GAME,offOn,0)),detail="Model ID · 065854")

    @Test fun diagnosticsOnlyKeepTheNamesOfSettingsWithAReading() {
        val data=reply.copy(controls=reply.controls+eq+BudControl(NOISE,offOn,-1))
        val state=connected.withHardwareReport(address,title,data)
        assertEquals(listOf(ONBOARD_EQ,GAME),state.hardwareSettings)
        assertEquals(reply.detail,state.hardwareDetail)
        assertEquals(connected.summary,state.summary)
        assertEquals(connected.displayKey(),state.displayKey())
        val changed=reply.afterChange(BudChange(eq,1),BudReply(writeAttempted=true))
        assertEquals(listOf(GAME),state.withHardwareReport(address,title,changed).hardwareSettings)
    }

    @Test fun staleDeviceRepliesAndRejectedIdentitiesDoNotLeakAcrossSessions() {
        val state=connected.withHardwareReport(address,title,reply)
        assertEquals(state,state.withHardwareReport("03:00:00:00:00:02",title,BudReply()))
        assertEquals(connected,state.withHardwareReport(address,"OnePlus Nord Buds 4",reply))
        assertEquals(connected,state.withHardwareReport(address,title,BudReply(issue="Model mismatch")))
        assertEquals(connected.copy(audio=false),state.copy(audio=false).withHardwareReport(address,title,reply))
        val enco=Status(audio=true,buds=BudsState(noise=1))
        assertEquals(enco,enco.withHardwareReport(address,title,reply))
    }
}
