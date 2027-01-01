package dev.encopod

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class BackgroundNoiseTest {
    @Test fun timersUseMonotonicDeadlinesAndFadeAtBothEnds() {
        val options = SoundOptions(minutes = 15, level = 50)
        assertEquals(905_000L, options.deadline(5000))
        assertEquals(Long.MAX_VALUE, options.copy(minutes = 0).deadline(50))
        assertEquals(0f, options.gain(0, 100_000, false), .001f)
        assertEquals(.5f, options.gain(1500, 100_000, false), .001f)
        assertEquals(.25f, options.gain(1500, 7500, false), .001f)
        assertEquals(0f, options.gain(1500, 0, true), .001f)
        assertEquals(0f, options.gain(1500, -1, false), .001f)
    }

    @Test fun duckOnlyLowersTheBackgroundLevel() {
        val options = SoundOptions(level = 60)
        assertEquals(.18f, options.gain(2000, Long.MAX_VALUE, true), .001f)
        assertEquals(.60f, options.copy(duck = false).gain(2000, Long.MAX_VALUE, true), .001f)
        assertEquals(1f, options.copy(level = 120).gain(2000, Long.MAX_VALUE, false), .001f)
    }

    @Test fun scenesAreDistinctBoundedAndNeverSilentAtFullLevel() {
        val frame = ShortArray(960)
        val fingerprints = mutableSetOf<Int>()
        for (scene in SoundScene.values()) {
            val generator = BackgroundNoise(184)
            repeat(100) {
                generator.render(frame, scene, 1f)
                assertTrue(frame.all { abs(it.toInt()) <= BackgroundNoise.PEAK + 1 })
                assertTrue(frame.any { abs(it.toInt()) > 300 })
            }
            fingerprints.add(frame.contentHashCode())
        }
        assertEquals(SoundScene.values().size, fingerprints.size)
    }

    @Test fun darkHasLessHighFrequencyEnergyThanBright() {
        fun roughness(scene: SoundScene): Long {
            val generator = BackgroundNoise(87)
            val samples = ShortArray(960)
            repeat(3) { generator.render(samples, scene, 1f) }
            return (2 until samples.size).sumOf { abs(samples[it] - samples[it - 2]).toLong() }
        }
        assertTrue(roughness(SoundScene.DARK) < roughness(SoundScene.BRIGHT))
    }

    @Test fun muteRampsToZeroAndSceneChangesStayBounded() {
        val stereo = ShortArray(960)
        val noise = BackgroundNoise(0)
        noise.render(stereo, SoundScene.RAIN, 1f)
        noise.render(stereo, SoundScene.WAVES, 0f)
        noise.render(stereo, SoundScene.BRIGHT, 0f)
        assertTrue(stereo.all { it == 0.toShort() })
    }
}
