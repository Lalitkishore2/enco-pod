package dev.encopod

import kotlin.math.cos
import kotlin.math.PI

internal enum class SoundScene(val label: String) {
    BALANCED("Balanced"), DARK("Dark"), BRIGHT("Bright"), WAVES("Waves"), RAIN("Rain")
}

internal data class SoundOptions(
    val scene: SoundScene = SoundScene.BALANCED,
    val level: Int = 30,
    val duck: Boolean = true,
    val minutes: Int = 30
) {
    companion object {
        val timers = listOf(0, 15, 30, 60, 90)
    }

    fun deadline(startMs: Long) = if (minutes in timers && minutes > 0)
        startMs + minutes * 60_000L else Long.MAX_VALUE

    fun gain(elapsedMs: Long, remainingMs: Long, otherMedia: Boolean): Float {
        val fade = minOf(elapsedMs / 1400f, remainingMs / 15_000f).coerceIn(0f, 1f)
        val levelFactor = level.coerceIn(0, 100) / 100f
        return fade * levelFactor * (if (otherMedia && duck) .3f else 1f)
    }
}

/** Locally generated filtered noise. No microphone, samples, track loops or network. */
internal class BackgroundNoise(seed: Int) {
    companion object {
        const val RATE = 24_000
        const val PEAK = 5600
    }
    private var random = if (seed == 0) 1 else seed
    private fun white(): Float {
        var x = random
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        random = x
        return x * (1f / 2147483648f)
    }

    private class Filter {
        var bass = 0f
        var middle = 0f
        var air = 0f
        var drift = 0f
        var drop = 0f

        fun advance(x: Float, event: Float) {
            bass += .023f * (x - bass)
            drift += .003f * (bass - drift)
            middle += .19f * (x - middle)
            air += .76f * (x - air)
            drop = if (event > .995f) (event - .995f) * 180f else drop * .992f
        }

        fun sample(scene: SoundScene, swell: Float): Float = when (scene) {
            SoundScene.BALANCED -> .52f * middle + 1.15f * (bass - drift) + .11f * air
            SoundScene.DARK -> 2.85f * (bass - drift) + .24f * middle
            SoundScene.BRIGHT -> (air - .55f * middle) * .46f
            SoundScene.WAVES -> (2f * (bass - drift) + .42f * middle + .14f * air) * swell
            SoundScene.RAIN -> .42f * middle + (.23f + .55f * drop) * (air - middle)
        }
    }

    private val left = Filter()
    private val right = Filter()
    private var level = 0f
    private var playing: SoundScene? = null
    private var previous: SoundScene? = null
    private var mix = 1f
    private var wavePhase = 0.0
    private var waveSeconds = 7.5

    fun render(stereo: ShortArray, scene: SoundScene, target: Float) {
        require(stereo.isNotEmpty() && stereo.size % 2 == 0)
        if (scene != playing) {
            previous = playing
            playing = scene
            mix = if (previous == null) 1f else 0f
        }
        val old = previous ?: scene
        val frames = stereo.size / 2
        wavePhase += frames / (RATE * waveSeconds)
        if (wavePhase >= 1.0) {
            wavePhase -= 1.0
            waveSeconds = 8.0 + 2.5 * white()
        }
        val swell = (.64 - .35 * cos(wavePhase * 2 * PI)).toFloat()
        val step = (target.coerceIn(0f, 1f) - level) / frames
        for (i in stereo.indices step 2) {
            val centre = white() * .80f
            left.advance(centre + white() * .55f, white())
            right.advance(centre + white() * .55f, white())
            mix = minOf(1f, mix + 1f / (RATE * .45f))
            level += step
            val l = left.sample(scene, swell) * mix + left.sample(old, swell) * (1f - mix)
            val r = right.sample(scene, swell) * mix + right.sample(old, swell) * (1f - mix)
            stereo[i] = (l.coerceIn(-1f, 1f) * level * PEAK).toInt().toShort()
            stereo[i + 1] = (r.coerceIn(-1f, 1f) * level * PEAK).toInt().toShort()
        }
        level = target.coerceIn(0f, 1f)
    }
}
