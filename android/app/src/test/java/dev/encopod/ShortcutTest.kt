package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class ShortcutTest {
    private val live = Status(audio=true,frames=8,buds=BudsState(noise=1,game=false))

    @Test fun repeatedControlFramesOnlyInvalidateDiagnostics() {
        val fresh=live.copy(frames=9,readings=mapOf("noise" to 9))
        assertEquals(live.displayKey(),fresh.displayKey())
        assertNotEquals(fresh.displayKey(),fresh.copy(buds=fresh.buds.copy(game=true)).displayKey())
        assertNotEquals(fresh.displayKey(),fresh.copy(frames=0).displayKey())
        assertNotEquals(fresh.displayKey(),fresh.copy(issue="Retry").displayKey())
        assertNotEquals(fresh.displayKey(),fresh.copy(awaiting=true).displayKey())
    }

    @Test fun staleNotificationsCannotToggleANewerReading() {
        assertEquals(2, Shortcut.NOISE.freshTarget(live,2))
        assertEquals(1, Shortcut.GAME.freshTarget(live,1))
        val changed = live.copy(buds=BudsState(noise=2,game=true))
        assertNull(Shortcut.NOISE.freshTarget(changed,2))
        assertNull(Shortcut.GAME.freshTarget(changed,1))
        assertNull(Shortcut.CHAT.freshTarget(live,1))
        assertNull(Shortcut.PHONE_EQ.freshTarget(live,1))
        for (state in listOf(Status(),live.copy(frames=0),live.copy(ringing=true),
            live.copy(audio=false),live.copy(awaiting=true),live.copy(connecting=true),live.copy(buds=BudsState()))) {
            assertNull(Shortcut.NOISE.describe(state).target)
            assertNull(Shortcut.GAME.describe(state).target)
            assertNull(Shortcut.CHAT.describe(state).target)
        }
    }

    @Test fun chatOnlyEndsItsOwnTimer() {
        val other = ModeProgress("Conversation", running=true, timed=true)
        val chat = other.copy(quick=true)
        val talking = live.copy(buds=live.buds.copy(noise=2))
        assertEquals(1,Shortcut.CHAT.describe(live).target)
        assertNull(Shortcut.CHAT.describe(live,other).target)
        assertNull(Shortcut.CHAT.describe(talking).target)
        assertNull(Shortcut.CHAT.describe(talking,other).target)
        assertEquals(0,Shortcut.CHAT.describe(talking,chat).target)
        assertNull(Shortcut.CHAT.describe(talking,chat.copy(timed=false)).target)
    }

    @Test fun phoneEffectWaitsForVerificationAndRespectsPreview() {
        val eq = Shortcut.PHONE_EQ
        assertNull(eq.describe(live,phoneLinked=false).target)
        assertNull(eq.describe(live,phoneLinked=true,preview=true).target)
        assertEquals(1,eq.describe(live,phoneLinked=true).target)
        val pending=eq.describe(live,phoneLinked=true,eqEnabled=true)
        assertFalse(pending.active)
        assertEquals(0,pending.target)
        val playing=eq.describe(live,phoneLinked=true,profile="Dialogue",verified=true)
        assertTrue(playing.active)
        assertEquals("Dialogue",playing.subtitle)
        assertEquals(0,playing.target)
    }
}
