package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class CurveCopiesTest {
    private val original=EqShape.start(Protocol.newEq,"Bass").copy(id=8,selected=true)
    private val cinema=EqShape.start(Protocol.newEq,"Cinema").copy(id=8,name="Cinema")

    @Test fun aLocalCopyCannotCarryASlotOrActivation() {
        val copy=CurveCopies.store(emptyList(),original,"  My bass  ")!!.single()
        assertEquals(0,copy.id)
        assertFalse(copy.selected)
        assertEquals("My bass",copy.name)
        assertEquals(original.frequencies,copy.frequencies)
        assertEquals(original.gains,copy.gains)
        val saved=setOf(EqShape.encode(copy),EqShape.encode(original),"invalid",
            EqShape.encode(copy.copy(name="  ")),EqShape.encode(copy.copy(name="MY BASS")))
        assertEquals(1,CurveCopies.read(saved).size)
        assertNull(CurveCopies.store(emptyList(),original," ".repeat(3)))
        assertNull(CurveCopies.store(emptyList(),original,"🎧".repeat(6)))
    }

    @Test fun backupKeepsExistingNamesAndExactValuesEvenForDuplicateMyEqRecords() {
        val copy=CurveCopies.backup(emptyList(),original)!!
        assertEquals("Bass",copy.single().name)
        val next=CurveCopies.backup(copy,original.copy(name="Fresh"))!!
        assertEquals(copy,next)
        val changed=CurveCopies.backup(copy,cinema.copy(name="Bass"))!!
        assertEquals(listOf("Bass","Bass 2"),changed.map { it.name })
        assertEquals(original.gains,changed.first().gains)
        assertEquals(cinema.gains,changed.last().gains)
        val reset=CurveCopies.store(changed,cinema,"BASS")!!
        assertEquals(2,reset.size)
        assertEquals(cinema.gains,reset.first().gains)
        assertEquals("Flat -6 dB",CurveCopies.backup(copy,original.copy(gains=List(6){-6}))!!.last().name)
    }

    @Test fun capacityNeverEvictsACurveAndIncompatibleBandLayoutsStaySeparate() {
        val all=(1..CurveCopies.LIMIT).map { Protocol.newEq.copy(name="Preset $it") }
        assertNull(CurveCopies.backup(all,original))
        assertNull(CurveCopies.store(all,cinema,"New"))
        assertEquals(30,CurveCopies.store(all,cinema,"Preset 5")!!.size)
        assertTrue(CurveCopies.compatible(cinema,original))
        assertFalse(CurveCopies.compatible(cinema.copy(max=2),original))
        assertFalse(CurveCopies.compatible(cinema.copy(frequencies=listOf(90,250,1000,4000,8000,16000)),original))
    }
}
