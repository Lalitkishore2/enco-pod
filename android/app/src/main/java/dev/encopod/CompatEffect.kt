package dev.encopod

import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import kotlin.math.roundToInt

private val bandCounts = 2..32

// Android reports milliHertz and millibels. There is no separate preamp or channel trim.
internal fun compatLevels(gains: List<Int>, centres: List<Int>, range: ShortArray): List<Int>? {
    if (gains.size != PhoneCurve.frequencies.size || gains.any { it !in -6..6 }) return null
    if (centres.size !in bandCounts || centres.any { it !in 10_000..24_000_000 } ||
        centres.zipWithNext().any { (low, high) -> low >= high }) return null
    if (range.size != 2 || range[0] > -100 || range[1] < 0) return null
    val mapped = centres.map { PhoneCurve.interpolate(PhoneCurve.frequencies, gains, it / 1000.0) }
    // A peak outside the driver's bands needs no attenuation. On narrow-range
    // equalizers, subtracting it can pin every supported band to the same floor.
    val headroom = maxOf(mapped.max(), 0.0)
    return mapped.map { level ->
        ((level - headroom) * 100).roundToInt().coerceIn(range[0].toInt(), 0)
    }
}

internal class CompatEffect(sessionId: Int) : SessionEffect {
    private val effect = Equalizer(0, sessionId)
    private var expected = emptyList<Int>()
    override val mappedBands get() = expected.size
    override val uniformMapping get() = expected.isNotEmpty() && expected.all { it == expected.first() }
    override val control get() = effect.hasControl()
    override val enabled get() = effect.enabled
    override fun problem() = if (expected.isEmpty() && enabled) EqCheck.CONTROL else null
    override fun enable(on: Boolean) = effect.setEnabled(on) == AudioEffect.SUCCESS
    override fun close() = effect.release()

    override fun apply(old: EqProgram?, request: EqProgram) {
        val count = effect.numberOfBands.toInt()
        require(count in bandCounts)
        val centres = List(count) { effect.getCenterFreq(it.toShort()) }
        val range = effect.bandLevelRange
        val levels = requireNotNull(compatLevels(request.gains, centres, range))
        // Android's reference equalizer rounds to whole dB. Send representable values
        // and verify the exact settings instead of accepting an arbitrary tolerance.
        val next = levels.map { (it / 100.0).roundToInt().coerceAtLeast(range[0] / 100) * 100 }
        next.forEachIndexed { index, mb ->
            if (expected.getOrNull(index) != mb) effect.setBandLevel(index.toShort(), mb.toShort())
        }
        expected = next
    }

    override fun matches(request: EqProgram) = expected.size in bandCounts &&
        effect.numberOfBands.toInt() == expected.size &&
        expected.indices.all { effect.getBandLevel(it.toShort()).toInt() == expected[it] }
}
