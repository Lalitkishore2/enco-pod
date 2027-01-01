package dev.encopod

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class AuditionNoiseTest {
    @Test fun sessionMustMatchTheRequestedBluetoothOutputBeforeEveryChunk() {
        val target = "aa"
        fun ready(
            current: String? = target, media: Int? = 5, playing: Int? = 5, call: Boolean = false
        ) = AuditionNoise.onRoute(target, current, 5, media, playing, call)
        assertTrue(ready())
        assertFalse(ready(playing = null))
        assertFalse(ready(playing = 2))
        assertFalse(ready(media = 2))
        assertFalse(ready(current = null))
        assertFalse(ready(current = "bb"))
        assertFalse(ready(call = true))
    }
    // Measure the emitted PCM independently of Android's effect metadata.
    private fun amplitude(samples: ShortArray, hz: Int): Double {
        val step = 2.0 * PI * hz / AuditionNoise.RATE
        var x = 0.0
        var y = 0.0
        for (i in samples.indices) {
            // A Hann window rejects the spectral leakage from the short fades.
            val sample = samples[i] * (1 - cos(2 * PI * i / samples.size))
            x += sample * cos(step * i)
            y += sample * sin(step * i)
        }
        return hypot(x, y) * 2 / samples.size
    }

    @Test fun cinemaAndHighContrastChangesReachTheActualSignal() {
        val phones = PhoneCurve.frequencies
        val dry = AuditionNoise.render(phones, List(10) { 0 })
        fun check(hz: List<Int>, db: List<Int>, expected: List<Int>) {
            val wet = AuditionNoise.render(hz, db)
            for ((i, centre) in phones.withIndex()) {
                val flat = amplitude(dry, centre)
                assertTrue("$centre Hz is silent", flat > 2.0)
                val change = 20 * log10(amplitude(wet, centre) / flat)
                assertEquals("$centre Hz change", expected[i].toDouble(), change, .15)
            }
        }
        check(listOf(62,250,1000,4000,8000,16000), listOf(3,1,-1,2,1,2), ListeningPolicy.presets.getValue("Cinema"))
        val extremes = List(10) { if (it % 2 == 0) -6 else 6 }
        check(phones, extremes, extremes)
    }

    @Test fun sameFlatNoiseFromEitherEditorAndNoClicksAtFullBoost() {
        val phones = PhoneCurve.frequencies
        val flat = AuditionNoise.render(phones, List(10) { 0 })
        assertArrayEquals(flat, AuditionNoise.render(listOf(62,250,1000,4000,8000,16000), List(6) { 0 }))
        val maximum = AuditionNoise.render(phones, List(10) { 6 })
        assertEquals(48_000, maximum.size)
        assertEquals(0, maximum.first().toInt())
        assertEquals(0, maximum.last().toInt())
        assertTrue(maximum.all { abs(it.toInt()) <= 3000 })
    }
}
