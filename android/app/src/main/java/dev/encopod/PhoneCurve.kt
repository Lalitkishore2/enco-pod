package dev.encopod

import kotlin.math.ln
import kotlin.math.roundToInt

/** The two editable versions and named profiles are local to Android. */
internal data class PhoneCurve(val name: String, val gains: List<Int>) {
    fun encode() = name + "\t" + gains.joinToString(",")

    companion object {
        val flat = PhoneCurve("Flat", ListeningPolicy.presets.getValue("Flat"))
        val frequencies = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        val ranges = listOf("Bass" to 0..3, "Voice range" to 4..6, "Treble" to 7..9)

        fun validName(text: String) = text.trim().length in 1..32 && text.none(Char::isISOControl)

        fun decode(text: String?): PhoneCurve? {
            val parts = text?.split('\t') ?: return null
            if (parts.size != 2 || !validName(parts[0])) return null
            val values = parts[1].split(',').map { it.toIntOrNull()?.takeIf { db -> db in -6..6 } ?: return null }
            if (values.size != frequencies.size) return null
            return PhoneCurve(parts[0].trim(), values)
        }

        // Hardware and Android use different band centres. Interpolate in octaves,
        // holding the first and last values beyond the outermost supplied points.
        fun fromBands(name: String, hz: List<Int>, db: List<Int>): PhoneCurve? {
            if (hz.size !in 1..10 || hz.size != db.size || !validName(name)) return null
            if (hz.any { it !in 1..24000 } || db.any { it !in -6..6 }) return null
            if (hz.zipWithNext().any { (lo,hi) -> lo >= hi }) return null
            val result = frequencies.map { interpolate(hz, db, it.toDouble()).roundToInt().coerceIn(-6, 6) }
            return PhoneCurve(name.trim(), result)
        }

        fun interpolate(hz: List<Int>, db: List<Int>, centre: Double): Double {
            val high = hz.indexOfFirst { it >= centre }
            if (high == -1) return db.last().toDouble()
            if (high == 0) return db.first().toDouble()
            val low = hz[high - 1].toDouble()
            val ratio = ln(centre / low) / ln(hz[high] / low)
            return db[high - 1] + ratio * (db[high] - db[high - 1])
        }

        fun level(gains: List<Int>, range: IntRange) = range.map(gains::get).average().roundToInt()

        // Keep the fine adjustment pattern where possible. Spread any clipped
        // remainder over bands which still have room so the displayed level is exact.
        fun adjust(gains: List<Int>, range: IntRange, requested: Int): List<Int> {
            val target = requested.coerceIn(-6,6)
            val delta = target - level(gains, range)
            if (delta == 0) return gains
            val result = gains.toMutableList()
            range.forEach { result[it] = (gains[it] + delta).coerceIn(-6,6) }
            var left = target * range.count() - range.sumOf { result[it] }
            val step = if (left < 0) -1 else 1
            while (left != 0) {
                for (index in range) {
                    if (left == 0) break
                    if (result[index] + step in -6..6) {
                        result[index] += step
                        left -= step
                    }
                }
            }
            return result
        }
    }
}
