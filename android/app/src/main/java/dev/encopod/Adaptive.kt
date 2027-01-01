package dev.encopod

import kotlin.math.sqrt

/** Uses relative microphone amplitude only. Android mic gain is not calibrated SPL. */
internal class AmbientGate {
    private val calibration = mutableListOf<Int>()
    private var level = 0.0
    private var count = 0
    private var high = 0
    private var low = 0
    var loud = false
        private set
    var baseline = 0
        private set

    fun feed(samples: ShortArray): Boolean? {
        if (samples.isEmpty()) return null
        val rms = sqrt(samples.sumOf { it.toDouble() * it } / samples.size)
        level += rms
        count++
        if (count < 50) return null
        val mean = (level/count).toInt()
        count=0
        level=0.0
        if (baseline == 0) {
            calibration += mean
            if (calibration.size == 6) {
                baseline = calibration.sorted()[2].coerceAtLeast(80)
                return false
            }
            return null
        }
        high = if (mean > baseline * 2.2) high + 1 else 0
        low = if (mean < baseline * 1.45) low + 1 else 0
        if (high >= 4 && !loud) {
            loud=true
            return true
        }
        if (low >= 12 && loud) {
            loud=false
            return false
        }
        return null
    }
}
