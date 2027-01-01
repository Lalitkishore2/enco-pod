package dev.encopod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryPolicyTest {
    private fun reading(minute: Int, level: Int, session: Long = 1L) =
        BatterySample((minute + 1) * MINUTE_MS, session, level, 80, 0)
    private val steady = listOf(reading(0, 80), reading(10, 75), reading(20, 75), reading(30, 70))

    @Test fun sampleFormatRoundTripsAndRejectsMalformedData() {
        val sample = reading(1, -80)
        assertEquals(sample, BatterySample.parse(sample.encode()))
        assertNull(BatterySample.parse("1,2,3,x,5"))
        assertNull(BatterySample.parse("1,2,3,4,105"))
        assertNull(BatterySample.parse("0,1,2,3,4"))
    }

    @Test fun unchangedReadingsAreThrottledButTransitionsAreImmediate() {
        val old = listOf(reading(0, 70))
        assertSame(old, BatteryPolicy.append(old, reading(4, 70)))
        assertSame(old, BatteryPolicy.append(old, BatterySample(1, 1, 0, 0, 0)))
        assertEquals(2, BatteryPolicy.append(old, reading(5, 70)).size)
        assertEquals(2, BatteryPolicy.append(old, reading(1, -70)).size)
        assertEquals(2, BatteryPolicy.append(old, reading(1, 70, 2)).size)
        val history = (1..200).fold(old) { list, n -> BatteryPolicy.append(list, reading(n * 5, 70)) }
        assertEquals(BatteryPolicy.LIMIT, history.size)
        assertEquals(reading(1000, 70), history.last())
    }

    @Test fun estimatesRequireEnoughObservationAndIndependentDrops() {
        val now = steady.last().time
        assertEquals(210, BatteryPolicy.estimateMinutes(steady, 0, now))
        assertNull(BatteryPolicy.estimateMinutes(steady, 1, now))
        assertNull(BatteryPolicy.estimateMinutes(steady, 2, now))
        assertNull(BatteryPolicy.estimateMinutes(steady, 0, now + 11 * MINUTE_MS))
        assertNull(BatteryPolicy.estimateMinutes(steady.drop(1), 0, now))
        val once = listOf(reading(0, 80), reading(15, 80), reading(30, 60))
        assertNull(BatteryPolicy.estimateMinutes(once, 0, now))
    }

    @Test fun interruptedTrendsDoNotExtrapolate() {
        val now = steady.last().time
        for (breakPoint in listOf(reading(20, 0), reading(20, -75), reading(20, 76),
            reading(20, 75, 2), reading(29, 75))) {
            val data = steady.toMutableList().apply { set(2, breakPoint) }
            assertNull(BatteryPolicy.estimateMinutes(data, 0, now))
        }
    }

    @Test fun crossingRequiresPriorHighAndDoesNotRepeatWhileLow() {
        fun check(mask: Int, value: Int) = BatteryPolicy.check(mask, listOf(value), 20)
        assertTrue(check(0, 10).crossings.isEmpty())
        val high = check(0, 30)
        assertEquals(1, high.armed)
        val fall = check(high.armed, 20)
        assertEquals(listOf(0), fall.crossings)
        assertTrue(check(fall.armed, 10).crossings.isEmpty())
        assertEquals(0, check(fall.armed, 21).armed)
        assertEquals(1, check(fall.armed, 25).armed)
        assertEquals(0, check(high.armed, -15).armed)
    }

    @Test fun crossingsCoalesceAndAbsentCaseDoesNotTrigger() {
        val low = BatteryPolicy.check(7, listOf(20, 10, 0), 20)
        assertEquals(listOf(0, 1), low.crossings)
        assertEquals(4, low.armed)
        val chargingCase = BatteryPolicy.check(low.armed, listOf(15, 10, -10), 20)
        assertTrue(chargingCase.crossings.isEmpty())
    }

    @Test fun staleEarlyAndCancelledRemindersAreIgnored() {
        val due = 10 * MINUTE_MS + ALERT_DELAY
        assertFalse(BatteryPolicy.separationDue(0, 0, 0))
        assertFalse(BatteryPolicy.separationDue(due, 0, due))
        assertFalse(BatteryPolicy.separationDue(due, due + 500, due + 600))
        assertFalse(BatteryPolicy.separationDue(due, due, due - 1))
        assertTrue(BatteryPolicy.separationDue(due, due, due))
        assertTrue(BatteryPolicy.separationDue(due, due, due + MINUTE_MS))
        assertFalse(BatteryPolicy.separationDue(due, due, due + 31 * MINUTE_MS))
    }
}
