package dev.encopod

/** One physical audio session. Times are elapsed realtime, in milliseconds. */
internal class PlaybackClock {
    var started = 0L
        private set
    var deadline = 0L
        private set
    var listening = 0L
        private set
    private var lastPlaying: Long? = null

    fun start(now: Long, minutes: Int): Boolean {
        if (deadline != 0L || minutes !in 5..180) return false
        started = now
        deadline = now + minutes * MINUTE_MS
        return true
    }

    fun extend(now: Long): Boolean {
        if (deadline <= now || deadline - started > 170 * MINUTE_MS) return false
        deadline += 10 * MINUTE_MS
        return true
    }

    fun cancel() {
        started = 0
        deadline = 0
    }

    fun expire(now: Long): Boolean {
        if (deadline == 0L || now < deadline) return false
        cancel()
        return true
    }

    fun resetListening() {
        listening = 0
        lastPlaying = null
    }

    // Count only consecutive samples. A suspended phone cannot establish listening time.
    fun sample(now: Long, playing: Boolean, intervalMinutes: Int): Boolean {
        val previous = lastPlaying
        lastPlaying = now.takeIf { playing }
        if (intervalMinutes <= 0) {
            listening = 0
            return false
        }
        if (playing && previous != null && now - previous in 1L..12_000L) listening += now - previous
        if (listening < intervalMinutes * MINUTE_MS) return false
        listening = 0
        return true
    }

    fun recentlyPlaying(now: Long): Boolean =
        lastPlaying?.let { now - it in 0L..3_500L } ?: false
}
