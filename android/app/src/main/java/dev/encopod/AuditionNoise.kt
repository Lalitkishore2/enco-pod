package dev.encopod

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** Equal power per octave. Reuse the exact frequencies and phases across both samples. */
internal object AuditionNoise {
    const val RATE = 48_000

    fun onRoute(
        selected: String, current: String?, target: Int, media: Int?, playing: Int?, inCall: Boolean
    ) = current == selected && media == target && playing == target && !inCall

    fun render(hz: List<Int>, db: List<Int>): ShortArray {
        val curve = requireNotNull(PhoneCurve.fromBands("Sample", hz, db))
        val seed = java.util.Random(42)
        val sine = FloatArray(RATE) { sin(it * (2 * PI / RATE)).toFloat() }
        val samples = FloatArray(RATE)
        var low = 20
        for ((band, high) in ListeningPolicy.edges.withIndex()) {
            val gain = (25 * 10.0.pow(curve.gains[band] / 20.0)).toFloat()
            val centre = PhoneCurve.frequencies[band]
            repeat(24) { bin ->
                val from = low + (high - low) * bin / 24
                val end = low + (high - low) * (bin + 1) / 24
                val frequency = if (centre in from until end) centre else from + seed.nextInt(end - from)
                var phase = seed.nextInt(RATE)
                for (i in samples.indices) {
                    samples[i] += gain * sine[phase]
                    phase += frequency
                    if (phase >= RATE) phase -= RATE
                }
            }
            low = high
        }
        val fade = RATE / 50
        return ShortArray(RATE) { i ->
            val level = minOf(i, samples.lastIndex - i, fade) / fade.toFloat()
            (samples[i] * level).toInt().coerceIn(-3000, 3000).toShort()
        }
    }
}
