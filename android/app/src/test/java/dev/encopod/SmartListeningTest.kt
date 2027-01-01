package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class SmartListeningTest {
    @Test fun pauseNeedsAPositiveDockEventFromTwoKnownLooseBuds() {
        val gate = DockTransition()
        fun sample(left:Boolean?,right:Boolean?)=gate.changed(left,right)
        assertFalse(sample(true,false))
        assertFalse(sample(false,false))
        assertFalse(sample(null,false))
        assertFalse(sample(true,false))
        assertFalse(sample(false,false))
        assertTrue(sample(true,false))
        assertFalse(sample(true,false))
        assertFalse(sample(true,true))
        assertFalse(sample(false,false))
        assertTrue(sample(false,true))
        assertFalse(sample(false,false))
        assertFalse(sample(true,true))
    }

    @Test fun weeklyTotalsIgnoreIdleGapsAndForgetExpiredDates() {
        val t = PlaybackWeek()
        t.sample(0,100,true)
        t.sample(5000,100,true)
        t.sample(15000,100,false)
        t.sample(20000,100,true)
        t.sample(35000,100,true)
        assertEquals(5000L,t.duration(100))
        t.sample(40000,101,true)
        assertEquals(5000L,t.duration(101))
        val restored=PlaybackWeek(t.encode(),101)
        assertEquals(10000L,restored.week(101).sum())
        restored.sample(0,107,true)
        restored.sample(5000,107,true)
        assertEquals(0L,restored.duration(100))
        assertEquals(10000L,restored.week(107).sum())
        assertEquals(7,restored.week(107).size)
        assertEquals(0L,PlaybackWeek("bad;102,-1;100,999999999;invalid;109,50",107).week(107).sum())
        restored.clear()
        assertEquals(0L,restored.week(107).sum())
    }

    @Test fun customRoutineIsAnIndependentValidatedCopyAndSurvivesPunctuation() {
        val curve = PhoneCurve("Film | A", ListeningPolicy.presets.getValue("Cinema"))
        val raw = setOf("video.app|${curve.routineKey()}","empty.app|mix:","broken.app|mix:A\t0,0",
            "other.app|Double","game.app|Dynamic","|Soft")
        val rules = soundRules(raw)
        assertEquals(setOf("video.app","game.app"),rules.keys)
        assertEquals(curve,routineCurve(rules.getValue("video.app")))
        assertEquals("Film | A · Custom",routineTitle(rules.getValue("video.app")))
        val gate=AppProfileGate()
        assertEquals(curve.routineKey(),gate.choose("video.app",rules))
        gate.override()
        assertNull(gate.choose("video.app",rules))
        assertEquals("Dynamic",gate.choose("game.app",rules))
        assertEquals(curve.routineKey(),gate.choose("video.app",rules))
    }

    @Test fun routineAppliesOnlyForTheRequestedAppAndManualChoiceWins() {
        val gate=AppProfileGate()
        val match = mapOf("media.app" to "Dialogue","game.app" to "Dynamic")
        assertNull(gate.choose(null,match))
        assertNull(gate.choose("unknown",match))
        assertEquals("Dialogue",gate.choose("media.app",match))
        gate.override()
        assertNull(gate.choose("media.app",match))
        assertNull(gate.choose("media.app",match))
        assertEquals("Dynamic",gate.choose("game.app",match))
        assertNull(gate.choose("game.app",emptyMap()))
        assertNull(gate.choose("game.app",mapOf("game.app" to "arbitrary")))
        assertNull(gate.choose(null,match))
        assertEquals("Dialogue",gate.choose("media.app",match))
    }
}
