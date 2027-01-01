package dev.encopod

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class PhoneCurveTest {
    @Test fun interpolationUsesOctavesAndHoldsBothEnds() {
        val mapped = PhoneCurve.fromBands(" Home ", listOf(250, 1000, 4000), listOf(4, 0, -4))
        assertEquals(PhoneCurve("Home", listOf(4, 4, 4, 4, 2, 0, -2, -4, -4, -4)), mapped)
        val single = PhoneCurve.fromBands("Soft", listOf(150), listOf(-3))
        assertEquals(List(10) { -3 }, single?.gains)
    }

    @Test fun invalidCurvesAreRejectedBeforeAlteringTheActiveEq() {
        assertNull(PhoneCurve.fromBands("Bad", emptyList(), emptyList()))
        assertNull(PhoneCurve.fromBands("Bad", listOf(20, 40), listOf(0)))
        assertNull(PhoneCurve.fromBands("Bad", listOf(20, 20), listOf(0, 0)))
        assertNull(PhoneCurve.fromBands("Bad", listOf(160, 40), listOf(1, 0)))
        assertNull(PhoneCurve.fromBands("Bad", listOf(0), listOf(1)))
        assertNull(PhoneCurve.fromBands("Bad", listOf(40), listOf(8)))
        assertNull(PhoneCurve.fromBands(" ", listOf(40), listOf(-1)))
    }

    @Test fun namesAndBandsRoundTripWithoutLosingPunctuation() {
        val saved = PhoneCurve("Music, low · 日", ListeningPolicy.presets.getValue("Warm"))
        assertEquals(saved, PhoneCurve.decode(saved.encode()))
        assertNull(PhoneCurve.decode("short\t0,0"))
        assertNull(PhoneCurve.decode(saved.encode() + ",1"))
        assertNull(PhoneCurve.decode("x".repeat(33) + "\t" + saved.gains.joinToString(",")))
        assertFalse(PhoneCurve.validName("x\ty"))
        assertFalse(PhoneCurve.validName("\n"))
    }

    @Test fun simpleSlidersStayInRangeAndLeaveOtherFrequenciesUntouched() {
        val random = Random(7)
        repeat(100) {
            val original = List(10) { random.nextInt(-6, 7) }
            for ((_, group) in PhoneCurve.ranges) {
                for (gain in -7..7) {
                    val changed = PhoneCurve.adjust(original, group, gain)
                    assertEquals(gain.coerceIn(-6, 6), PhoneCurve.level(changed, group))
                    changed.indices.forEach { index ->
                        assertTrue(changed[index] in -6..6)
                        if (index !in group) assertEquals(original[index], changed[index])
                    }
                }
                assertEquals(original, PhoneCurve.adjust(original, group, PhoneCurve.level(original, group)))
            }
        }
    }
}
