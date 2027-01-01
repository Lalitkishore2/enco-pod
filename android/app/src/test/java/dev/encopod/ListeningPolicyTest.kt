package dev.encopod

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class ListeningPolicyTest {
    @Test fun voiceGateRejectsImpulsesAndReleasesAfterSilence() {
        val frame = ShortArray(320) { (3500 * sin(2 * PI * 180 * it / 16000)).toInt().toShort() }
        val quiet = ShortArray(320)
        val gate = VoiceGate()
        assertFalse(gate.update(ShortArray(320) { if (it == 8) 10000 else 0 }, 0))
        repeat(4) { assertFalse(gate.update(frame, 20L * (it + 1))) }
        assertTrue(gate.update(frame, 100L))
        assertTrue(gate.update(quiet, 2499L))
        assertFalse(gate.update(quiet, 2500L))
        repeat(150) { assertFalse(gate.update(quiet, 2520L + 20L * it)) }
    }

    @Test fun manualChangesIncludingMuteAndReroutingCancelRestore() {
        val volume = ConversationVolume()
        assertNull(volume.start(0))
        assertNull(volume.start(1))
        assertEquals(6, volume.start(12))
        assertNull(volume.start(6))
        volume.observe(0)
        assertNull(volume.finish(6, 15, true))
        assertEquals(5, volume.start(10))
        assertNull(volume.finish(5, 15, false))
        assertEquals(5, volume.start(10))
        assertNull(volume.finish(4, 15, true))
        assertEquals(5, volume.start(10))
        assertEquals(8, volume.finish(5, 8, true))
        assertNull(volume.finish(5, 8, true))
    }

    @Test fun ceilingsAlwaysRoundDown() {
        assertEquals(11, ListeningPolicy.ceiling(15, 75))
        assertEquals(15, ListeningPolicy.ceiling(15, 120))
        assertEquals(0, ListeningPolicy.ceiling(15, -1))
    }

    @Test fun equalizerIsBoundedAndMalformedStateIsNeutral() {
        assertEquals(List(10) { 0 }, ListeningPolicy.parseBands("0,8"))
        assertEquals(listOf(6, -6, 0, 0, 6, 0, 0, 0, 0, 0),
            ListeningPolicy.parseBands("42,-14,no,0,6,0,0,0,0,0"))
        assertTrue(ListeningPolicy.edges.zipWithNext().all { (a, b) -> a < b })
        ListeningPolicy.presets.values.forEach {
            assertEquals(10, it.size)
            assertTrue(it.all { gain -> gain in -6..6 })
        }
    }

    @Test fun announcementsRequireAllPrivacyConditions() {
        fun allowed(flags: List<Boolean>) = ListeningPolicy.canAnnounce(
            flags[0], flags[1], flags[2], flags[3], flags[4], flags[5], flags[6])
        val ready = listOf(true, true, true, true, false, true, false)
        assertTrue(allowed(ready))
        for (i in ready.indices) {
            assertFalse(allowed(ready.toMutableList().apply { this[i] = !this[i] }))
        }
    }
}
