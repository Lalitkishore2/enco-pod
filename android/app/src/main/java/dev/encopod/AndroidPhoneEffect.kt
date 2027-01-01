package dev.encopod

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing

/** A player session or shared session zero. Driver readback cannot prove audible coverage. */
internal class AndroidPhoneEffect(sessionId: Int = 0) : PhoneEffect {
    private val effect = DynamicsProcessing(
        0, sessionId, DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2, true, ListeningPolicy.edges.size, false, 0, false, 0, false
        ).build()
    )

    override val control get() = effect.hasControl()
    override val channels get() = effect.channelCount
    override val enabled get() = effect.enabled
    override fun enable(on: Boolean) = effect.setEnabled(on) == AudioEffect.SUCCESS

    override fun trim(value: Pair<Float,Float>) {
        effect.setInputGainbyChannel(0, value.first)
        effect.setInputGainbyChannel(1, value.second)
    }

    override fun band(index: Int, gain: Int) {
        effect.setPreEqBandAllChannelsTo(index, DynamicsProcessing.EqBand(
            true, ListeningPolicy.edges[index].toFloat(), gain.toFloat()))
    }

    override fun read(channel: Int): EqChannel {
        val stage = effect.getPreEqByChannelIndex(channel)
        val bands = List(stage.bandCount) { index ->
            val band = stage.getBand(index)
            EqReading(band.isEnabled, band.cutoffFrequency, band.gain)
        }
        return EqChannel(stage.isInUse && stage.isEnabled, bands, effect.getInputGainByChannelIndex(channel))
    }

    override fun close() = effect.release()
}
