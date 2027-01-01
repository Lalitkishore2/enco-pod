package dev.encopod

import kotlin.math.abs

internal data class EqProgram(val gains: List<Int>, val trim: Pair<Float,Float>)
internal data class EqReading(val enabled: Boolean, val cutoff: Float, val gain: Float)
internal data class EqChannel(val enabled: Boolean, val bands: List<EqReading>, val input: Float)

internal enum class EqCheck(val message: String) {
    VERIFIED("Android accepted the EQ settings. Some players bypass phone effects."),
    CONTROL("Another app controls the audio effect. Close its equalizer and check again."),
    STEREO("Android didn’t report a stereo effect. Select your earbuds for media and check again."),
    BYPASSED("Android turned off this effect. Disable other sound enhancements and check again."),
    MISMATCH("Android returned different EQ settings. The phone effect was released. Try another player or use earbud EQ."),
    UNAVAILABLE("Android couldn’t open or verify this EQ. Close other equalizers or try the other EQ mode.")
}

internal interface SessionEffect {
    val control: Boolean
    val enabled: Boolean
    val mappedBands: Int? get() = null
    val uniformMapping: Boolean get() = false
    fun problem(): EqCheck? = null
    fun enable(on: Boolean): Boolean
    fun apply(old: EqProgram?, request: EqProgram)
    fun matches(request: EqProgram): Boolean
    fun close()
}

internal interface PhoneEffect : SessionEffect {
    val channels: Int
    override fun problem() = if (channels == 2) null else EqCheck.STEREO
    fun trim(value: Pair<Float,Float>)
    fun band(index: Int, gain: Int)
    fun read(channel: Int): EqChannel

    override fun apply(old: EqProgram?, request: EqProgram) {
        // Cover boosts from either curve without briefly lifting a reduced channel.
        val target = request.trim
        val guard = old?.let {
            minOf(it.trim.first, target.first) to minOf(it.trim.second, target.second)
        } ?: target
        if (old?.trim != guard) trim(guard)
        request.gains.forEachIndexed { i, db ->
            if (old?.gains?.get(i) != db) band(i, db)
        }
        if (guard != target) trim(target)
    }

    override fun matches(request: EqProgram) =
        matches(read(0), request.gains, request.trim.first) &&
        matches(read(1), request.gains, request.trim.second)

    private fun matches(channel: EqChannel, gains: List<Int>, trim: Float): Boolean {
        if (!channel.enabled || channel.bands.size != gains.size ||
            !channel.input.isFinite() || abs(channel.input - trim) > .05f) return false
        return channel.bands.indices.all { i ->
            val band = channel.bands[i]
            band.enabled && abs(band.gain - gains[i]) <= .05f &&
                abs(band.cutoff - ListeningPolicy.edges[i]) <= 1f
        }
    }
}

/** One audio session. Access is serialized by ListeningSession. */
internal class PhoneEqEngine(private val create: () -> SessionEffect) {
    private var effect: SessionEffect? = null
    val mappedBands get() = effect?.mappedBands
    val uniformMapping get() = effect?.uniformMapping == true
    private var applied: EqProgram? = null
    private var failure: EqCheck? = null
    val failed get() = failure != null

    private var lastRead = 0L
    private var configured = false

    fun close() {
        effect?.let {
            runCatching { if (configured && it.control && it.enabled) it.enable(false) }
            runCatching { it.close() }
        }
        effect = null
        configured = false
        applied = null
        failure = null
    }

    private fun stop(reason: EqCheck): EqCheck {
        close()
        failure = reason
        return reason
    }

    fun check(request: EqProgram, now: Long, force: Boolean = false): EqCheck {
        if (!force) failure?.let { return it }
        return try {
            val current = effect ?: create().also { effect = it }
            if (!current.control) return stop(EqCheck.CONTROL)
            current.problem()?.let { return stop(it) }
            val old = applied
            if (old != request) {
                configured = true
                current.apply(old, request)
                if (!current.enabled && !current.enable(true)) return stop(EqCheck.BYPASSED)
            }
            if (!current.enabled) return stop(EqCheck.BYPASSED)
            if (force || old != request || now - lastRead >= 30_000L) {
                if (!current.matches(request)) {
                    // Some output changes reset the bands without disabling the owned effect.
                    // Only recover a previously verified effect, once, then read it back again.
                    if (old == null) return stop(EqCheck.MISMATCH)
                    if (!current.control) return stop(EqCheck.CONTROL)
                    if (!current.enabled) return stop(EqCheck.BYPASSED)
                    current.apply(null, request)
                    if (!current.matches(request)) return stop(EqCheck.MISMATCH)
                }
                if (!current.control) return stop(EqCheck.CONTROL)
                if (!current.enabled) return stop(EqCheck.BYPASSED)
                lastRead = now
            }
            applied = request
            failure = null
            EqCheck.VERIFIED
        } catch (_: Exception) {
            stop(EqCheck.UNAVAILABLE)
        }
    }
}
