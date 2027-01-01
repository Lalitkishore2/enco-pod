package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class PersonalTest {
    @Test fun adaptiveWaitsForSustainedChanges() {
        val gate = AmbientGate()
        val quiet = ShortArray(320) { 220 }
        val loud = ShortArray(320) { 640 }
        repeat(299) { assertNull(gate.feed(quiet)) }
        assertEquals(false,gate.feed(quiet))
        repeat(150) { assertNull(gate.feed(loud)) }
        repeat(50) { assertNull(gate.feed(quiet)) }
        repeat(199) { assertNull(gate.feed(loud)) }
        assertEquals(true,gate.feed(loud))
        repeat(599) { assertNull(gate.feed(quiet)) }
        assertEquals(false,gate.feed(quiet))
    }
    @Test fun allVolumePresetsOnlyAttenuate() {
        for (balance in -12..12) for (gain in 0..6) {
            val (l,r) = PersonalPolicy.trim(balance,gain)
            assertTrue(l <= -gain && r <= -gain)
            assertEquals(balance.toFloat(),r-l,0f)
        }
        for (max in listOf(7,15,25,100,150)) for (current in 0..max) {
            val target = PersonalPolicy.target(listOf(15,25,60,90),current,max)
            assertTrue(target == null || target in 1 until current)
        }
    }
    @Test fun learnsOnlyAfterThreeSessions() {
        assertNull(PersonalPolicy.target(listOf(10,10),12,15))
        assertEquals(5,PersonalPolicy.target(listOf(33,99,30),12,15))
        assertNull(PersonalPolicy.target(listOf(33,99,30),1,15))
        assertEquals(listOf(25,75),PersonalPolicy.parse("0,25,x,75,200"))
        assertEquals("Night",PersonalPolicy.period(23))
        assertEquals("Night",PersonalPolicy.period(4))
        assertEquals("Morning",PersonalPolicy.period(6))
    }
    @Test fun acknowledgementsDoNotCountAsReadback() {
        val empty = BudsState()
        listOf("noise","eq","dual","game","touch:1","custom").forEach {
            assertFalse(Command(it,0).matches(empty))
        }
        assertTrue(Command("noise",1).matches(empty.copy(noise=1)))
        assertFalse(Command("noise",1).matches(empty.copy(noise=2)))
        assertTrue(Command("touch:1",6).matches(empty.copy(touches=listOf(Touch(1,"",6,emptyMap())))))
    }
}
