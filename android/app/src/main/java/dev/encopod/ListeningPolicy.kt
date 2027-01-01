package dev.encopod

import kotlin.math.sqrt

internal object ListeningPolicy {
    val bands = listOf("31", "63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    // Android EqBand expects upper cutoffs rather than the displayed centre frequencies.
    val edges = listOf(44, 88, 177, 354, 707, 1414, 2828, 5657, 11314, 20000)
    val presets = linkedMapOf(
        "Flat" to List(10) { 0 },
        "Voices" to listOf(-2, -2, -1, 0, 1, 3, 4, 2, 0, -1),
        "Warm" to listOf(2, 3, 3, 2, 0, 0, -1, -1, -2, -2),
        "Bright" to listOf(-1, -1, 0, 0, 0, 1, 1, 2, 3, 2),
        "Deep bass" to listOf(4, 4, 3, 2, 1, 0, 0, -1, 0, 1),
        "Cinema" to listOf(3, 3, 2, 1, 0, -1, 1, 2, 1, 2),
        "Dialogue" to listOf(-4, -3, -2, -1, 0, 2, 3, 2, 0, -1),
        "Dynamic" to listOf(3, 3, 2, 0, -1, -1, 0, 2, 2, 2),
        "Soft" to listOf(0, 1, 1, 1, 0, 0, -1, -2, -3, -3),
        "Acoustic" to listOf(-1, 0, 1, 1, 0, 1, 2, 1, 1, 0)
    )

    fun parseBands(saved: String?): List<Int> {
        val parts = saved?.split(",") ?: emptyList()
        return if (parts.size == bands.size) parts.map { it.toIntOrNull()?.coerceIn(-6, 6) ?: 0 }
        else presets.getValue("Flat")
    }

    fun ceiling(max: Int, percent: Int): Int =
        (max.coerceAtLeast(0) * percent.coerceIn(0, 100)) / 100

    fun canAnnounce(
        enabled: Boolean,
        chosen: Boolean,
        regular: Boolean,
        userPresent: Boolean,
        quiet: Boolean,
        singleOutput: Boolean,
        micOn: Boolean
    ) = enabled && chosen && regular && userPresent && !quiet && singleOutput && !micOn
}

/** Restores only an unchanged, temporary adjustment on the original route. */
internal class ConversationVolume {
    private var original = 0
    private var target: Int? = null

    fun start(current: Int): Int? {
        if (target != null || current < 2) return null
        original = current
        return (current / 2).also { target = it }
    }

    fun observe(current: Int) {
        if (target != current) target = null
    }

    fun finish(current: Int, ceiling: Int, sameRoute: Boolean): Int? {
        val canRestore = sameRoute && target == current
        target = null
        return if (canRestore) minOf(original, ceiling).takeIf { it > current } else null
    }
}

/**
 * On-device heuristic for 20 ms frames at 16 kHz. Require sustained periodic
 * energy in the voiced speech range. This cannot identify the wearer.
 */
internal class VoiceGate {
    private var noise = 95.0
    private var score = 0
    private var lastVoice = -10_000L

    fun update(samples: ShortArray, now: Long): Boolean {
        var square = 0.0
        var crossings = 0
        for (n in samples.indices) {
            val value = samples[n].toDouble()
            square += value * value
            if (n > 0 && (samples[n] < 0) != (samples[n - 1] < 0)) crossings++
        }
        val rms = sqrt(square / samples.size)
        val voiced = rms > maxOf(noise * 2.4, 220.0) && crossings in 3..92 && pitched(samples)
        if (voiced) {
            score = minOf(7, score + 1)
            if (score >= 5) lastVoice = now
        } else {
            score = maxOf(0, score - 2)
            noise += (minOf(rms, 1500.0) - noise) * 0.035
        }
        return now - lastVoice < 2400
    }

    private fun pitched(samples: ShortArray): Boolean {
        for (lag in 46..200 step 2) {
            var correlation = 0.0
            var energy = 0.0
            for (i in lag until samples.size step 2) {
                val a = samples[i].toDouble()
                val b = samples[i - lag].toDouble()
                correlation += a * b
                energy += a * a + b * b
            }
            if (energy > 0 && 2 * correlation > energy * 0.55) return true
        }
        return false
    }
}
