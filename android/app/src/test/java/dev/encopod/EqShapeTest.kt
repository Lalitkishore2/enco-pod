package dev.encopod

import org.junit.Test
import org.junit.Assert.*

class EqShapeTest {
    @Test fun factoryCurvesMatchTheSixBandLayoutAndOtherBudLimits() {
        val edited=Protocol.newEq.copy(id=4,name="Sound | A",min=-2,max=3,frequencies=listOf(30,250,900,16000,20000))
        for ((name,gains) in EqShape.ideas) {
            assertEquals(gains,EqShape.start(Protocol.newEq,name).gains)
            val actual=EqShape.start(edited,name)
            assertEquals(5,actual.gains.size)
            assertTrue(actual.gains.all { it in -2..3 })
            assertEquals(actual,EqShape.decode(EqShape.encode(actual)))
        }
    }
    @Test fun bassLeavesTrebleAndVoicesAlone() {
        val initial=EqShape.start(Protocol.newEq,"Cinema")
        assertEquals(listOf(4,2,-1,2,1,2),EqShape.adjust(initial,listOf(0,1),3).gains)
        assertEquals(listOf(-6,-6,-1,2,1,2),EqShape.adjust(initial,listOf(0,1),-6).gains)
        assertEquals(listOf(3,1,-1,2,1,-3),EqShape.adjust(initial,listOf(5),-3).gains)
    }
    @Test fun firmwareNameBudgetCountsBytesAndAvoidsCollidingSlots() {
        val slots=listOf(Protocol.newEq.copy(id=3,name="Room"))
        assertNull(EqShape.invalidName(" Room ",slots,3))
        for (bad in listOf("  ","Room","room","x\ny","ü".repeat(11))) assertNotNull(EqShape.invalidName(bad,slots,0))
        assertNull(EqShape.invalidName("ü".repeat(10),slots,0))
    }
    @Test fun draftsAndConfirmationsRequireMatchingBands() {
        val preset=Protocol.newEq.copy(name="Voice")
        val cmd=Command("custom",0,preset)
        val returned=preset.copy(id=4,selected=true)
        assertTrue(cmd.matches(BudsState(eq=4,custom=listOf(returned))))
        assertFalse(cmd.matches(BudsState(eq=4,custom=listOf(returned.copy(frequencies=listOf(1))))))
        listOf("0|0|0|4|2|x","10|-6|6|30|0|x","0|-6|6|30,10|1,2|x","").forEach { assertNull(EqShape.decode(it)) }
    }

    @Test fun easySliderReachesEveryRequestedLevelForAClippedGroup() {
        val p = Protocol.newEq.copy(gains=listOf(-6,6,-2,6,-6,-6))
        for (target in -6..6) {
            val next = EqShape.adjust(p,listOf(0,1),target)
            assertEquals("Bass at $target", target, Math.round(next.gains.take(2).average()).toInt())
            assertEquals(p.gains.drop(2),next.gains.drop(2))
            assertTrue(next.gains.all { it in -6..6 })
        }
    }

    @Test fun reactivatingAnUnchangedPresetRequiresAnActiveReadback() {
        val p=Protocol.newEq.copy(id=8,name="Cinema",gains=EqShape.ideas.getValue("Cinema"))
        val cmd=Command("custom",0,p,original=p)
        assertFalse(cmd.matches(BudsState(eq=9,custom=listOf(p))))
        assertTrue(cmd.matches(BudsState(eq=8,custom=listOf(p.copy(selected=true)))))
        assertFalse(Command("custom",0,p,original=p.copy(name="Old")).matches(BudsState(eq=9,custom=listOf(p))))
    }
}
