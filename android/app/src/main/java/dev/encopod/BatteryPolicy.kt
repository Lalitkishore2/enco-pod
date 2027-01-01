package dev.encopod

internal const val MINUTE_MS = 60_000L
internal const val ALERT_DELAY = MINUTE_MS

/** Positive readings are in use, negative readings are charging and zero means absent. */
internal data class BatterySample(
    val time: Long,
    val session: Long,
    val left: Int,
    val right: Int,
    val case: Int
) {
    val levels get() = listOf(left, right, case)
    fun encode() = "$time,$session,$left,$right,$case"

    companion object {
        fun parse(line: String): BatterySample? {
            val fields = line.split(',')
            if (fields.size != 5) return null
            val parts = fields.map { it.toLongOrNull() ?: return null }
            if (parts[0] <= 0 || parts[1] <= 0 || parts.drop(2).any { it !in -100L..100L }) return null
            return BatterySample(parts[0], parts[1], parts[2].toInt(), parts[3].toInt(), parts[4].toInt())
        }
    }
}

internal object BatteryPolicy {
    const val LIMIT = 144
    fun append(history: List<BatterySample>, next: BatterySample): List<BatterySample> {
        if (next.levels.all { it == 0 }) return history
        val previous = history.lastOrNull()
        if (previous != null && next.session == previous.session &&
            next.time - previous.time in 0 until 5 * MINUTE_MS && previous.levels == next.levels) return history
        return (history + next).takeLast(LIMIT)
    }

    // A short sample or a single jump in coarse, ten-point telemetry isn't a discharge curve.
    fun estimateMinutes(history: List<BatterySample>, side: Int, now: Long): Int? {
        if (side !in 0..1) return null
        val latest = history.lastOrNull() ?: return null
        val remaining = latest.levels[side]
        if (remaining <= 0 || now - latest.time !in 0..10 * MINUTE_MS) return null
        var first = latest
        var drops = 0
        for (i in history.lastIndex - 1 downTo 0) {
            val point = history[i]
            if (point.session != first.session || first.time - point.time !in 0..15 * MINUTE_MS ||
                point.levels[side] < first.levels[side] || latest.time - point.time > 120 * MINUTE_MS) break
            if (point.levels[side] > first.levels[side]) drops++
            first = point
        }
        val duration = (latest.time - first.time) / MINUTE_MS
        val change = first.levels[side] - remaining
        if (duration < 30 || change < 10 || drops < 2) return null
        val minutes = duration * remaining / change
        if (minutes !in 5..720) return null
        return (minutes / 5 * 5).toInt()
    }

    data class Alert(val armed: Int, val crossings: List<Int>)

    /** Each component must first report above the threshold. Re-arm only after a recovery. */
    fun check(armed: Int, levels: List<Int>, threshold: Int): Alert {
        var mask = armed
        val crossing = mutableListOf<Int>()
        for ((index, level) in levels.withIndex()) {
            val bit = 1 shl index
            when {
                level < 0 -> mask = mask and bit.inv()
                level >= threshold + 5 -> mask = mask or bit
                level in 1..threshold && mask and bit != 0 -> {
                    mask = mask and bit.inv()
                    crossing.add(index)
                }
            }
        }
        return Alert(mask, crossing)
    }

    fun separationDue(scheduled: Long, pending: Long, now: Long): Boolean =
        scheduled > 0 && scheduled == pending && now - scheduled in 0..30 * MINUTE_MS
}
