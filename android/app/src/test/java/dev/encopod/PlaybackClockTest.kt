package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class PlaybackClockTest {
    private val clock = PlaybackClock()

    @Test fun oneShotTimerCannotBeRestartedOrExtendedAfterItsDeadline() {
        assertFalse(clock.start(1000L, 0))
        assertFalse(clock.start(1000L, 190))
        assertTrue(clock.start(1000L, 5))
        assertFalse(clock.start(5000L, 60))
        val due = 1000L + 5 * MINUTE_MS
        assertEquals(due, clock.deadline)
        assertFalse(clock.expire(due - 1))
        assertFalse(clock.extend(due))
        assertTrue(clock.expire(due))
        assertFalse(clock.expire(due + 100))
        assertEquals(0L, clock.started)
    }

    @Test fun extendKeepsTheOriginalStartAndCancelClearsTheTimer() {
        assertTrue(clock.start(250L, 170))
        assertTrue(clock.extend(1250L))
        assertEquals(250L + 180 * MINUTE_MS, clock.deadline)
        assertFalse(clock.extend(2000L))
        clock.cancel()
        assertFalse(clock.expire(500 * MINUTE_MS))
        assertTrue(clock.start(500 * MINUTE_MS, 15))
    }

    @Test fun breaksCountContiguousPlaybackAndExcludeIdleAndSuspendedTime() {
        assertFalse(clock.sample(1000, true, 1))
        assertFalse(clock.sample(6000, true, 1))
        assertFalse(clock.sample(8000, false, 1))
        assertFalse(clock.sample(12000, true, 1))
        assertFalse(clock.sample(95000, true, 1))
        assertEquals(5000L, clock.listening)
        repeat(10) { assertFalse(clock.sample(100000L + it * 5000, true, 1)) }
        assertTrue(clock.sample(150000, true, 1))
        assertEquals(0L, clock.listening)
        assertFalse(clock.sample(152000, true, 1))
        clock.resetListening()
        assertEquals(0L, clock.listening)
        assertFalse(clock.recentlyPlaying(152001))
    }

    @Test fun disconnectPauseRequiresRecentPlaybackEvenWithoutReminders() {
        assertFalse(clock.recentlyPlaying(1L))
        assertFalse(clock.sample(1000L, true, 0))
        assertTrue(clock.recentlyPlaying(3500L))
        assertFalse(clock.recentlyPlaying(9999L))
        assertFalse(clock.sample(10000L, false, 0))
        assertFalse(clock.recentlyPlaying(10001L))
        assertEquals(0L, clock.listening)
    }
}
