package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class SoundMatchTest {
    @Test fun aChoiceNeedsTwoVerifiedPreviewsOfThisRound() {
        val round = SoundMatchRound(0)
        val first = round.sample(0)
        val second = round.sample(1)
        assertFalse(round.confirm(0, null).ready)
        assertFalse(round.confirm(0, second).confirm(1, second).ready)
        val half = round.confirm(0, first)
        assertFalse(half.confirm(0, first).ready)
        assertThrows(IllegalStateException::class.java) { half.choose(null) }
        val whole = half.confirm(1, second)
        assertTrue(whole.ready)
        val next = whole.choose(0)
        assertFalse(next.ready)
        assertFalse(next.confirm(0, first).confirm(1, second).ready)
    }

    @Test fun sideOrderIsBlindAndNoPreferenceLeavesTheResultFlat() {
        assertEquals(SoundMatchRound(0).sample(0), SoundMatchRound(1).sample(1))
        var trial = SoundMatchRound(7)
        repeat(3) {
            trial = trial.confirm(0, trial.sample(0)).confirm(1, trial.sample(1)).choose(null)
        }
        assertTrue(trial.complete)
        assertEquals(List(10) { 0 }, trial.result)
        assertThrows(IllegalStateException::class.java) { trial.sample(0) }
    }

    @Test fun allPreferenceCombinationsProduceValidCurvesWithMatchedPreviewHeadroom() {
        for (flip in 0..7) {
            for (sequence in 0..26) {
                var trial = SoundMatchRound(flip)
                var choices = sequence
                val gains = MutableList(10) { 0 }
                repeat(3) {
                    val a = trial.sample(0)
                    val b = trial.sample(1)
                    assertNotEquals(a, b)
                    assertEquals(a.max(), b.max())
                    assertEquals(a.sum(), b.sum())
                    val pick = (choices % 3).takeIf { it < 2 }
                    if (pick != null) trial.sample(pick).forEachIndexed { i, gain -> gains[i] += gain }
                    trial = trial.confirm(0, a).confirm(1, b).choose(pick)
                    choices /= 3
                }
                assertEquals(gains, trial.result)
                assertTrue(trial.result.all { it in -6..6 })
            }
        }
    }
}
