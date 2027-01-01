package dev.encopod

import android.content.Intent
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.AudioEffect
import android.util.Log
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** The private session never receives audio or starts playback. It cannot test shared-session policy. */
class PhoneEffectDeviceTest {
    private fun silentTrack(sampleRate: Int = 48_000) = AudioTrack.Builder()
        .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(32768).build()

    @Test fun standardEqualizerReadsBackMappedBandsOnPrivateTrack() {
        assumeTrue(AudioEffect.queryEffects()?.any { it.type == AudioEffect.EFFECT_TYPE_EQUALIZER } == true)
        for (rate in listOf(44_100, 48_000)) {
            val track = silentTrack(rate)
            val engine = PhoneEqEngine { CompatEffect(track.audioSessionId) }
            try {
                assertEquals(rate, track.sampleRate)
                assertTrue(track.audioSessionId > 0)
                for ((index, preset) in ListeningPolicy.presets.entries.withIndex()) {
                    val (name, gains) = preset
                    val result = engine.check(EqProgram(gains, PersonalPolicy.trim(0, gains.max())), index * 1000L)
                    Log.i("EncoEqCheck", "Standard EQ ${engine.mappedBands} bands, $rate Hz, $name = $result")
                    assertEquals("$name at $rate Hz", EqCheck.VERIFIED, result)
                    assertTrue(requireNotNull(engine.mappedBands) in 2..32)
                    if (name == "Flat") assertTrue(engine.uniformMapping)
                    assertEquals(AudioTrack.PLAYSTATE_STOPPED, track.playState)
                }
            } finally {
                engine.close()
                track.release()
            }
        }
    }

    @Test fun announcedSessionAcceptsTheCurveAndClosesWithoutSharedEq() {
        assumeTrue(AudioEffect.queryEffects()?.any { it.type == AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING } == true)
        val app = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val changes = LinkedBlockingQueue<Set<Int>>()
        lateinit var receiver: PlayerReceiver
        receiver = PlayerReceiver { changes.offer(receiver.ids) }
        val track = silentTrack()
        val id = track.audioSessionId
        val eq = PlayerEq { session ->
            assertEquals("Only the announced track may receive the effect", id, session)
            AndroidPhoneEffect(session)
        }
        fun announce(action: String) {
            app.sendBroadcast(Intent(action).setPackage(app.packageName)
                .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, id)
                .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, app.packageName))
        }
        try {
            assertTrue(id > 0)
            receiver.start(app)
            announce(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            val sessions = requireNotNull(changes.poll(5, TimeUnit.SECONDS))
            assertEquals(setOf(id), sessions)
            val db = ListeningPolicy.presets.getValue("Dialogue")
            val result = eq.check(EqProgram(db, PersonalPolicy.trim(0, db.max())), 0, true, sessions)
            Log.i("EncoEqCheck", "Silent announced player readback = ${result.check}")
            assertEquals(EqCheck.VERIFIED, result.check)
            assertEquals(1, result.players)
            announce(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            assertEquals(emptySet<Int>(), changes.poll(5, TimeUnit.SECONDS))
            assertEquals(AudioTrack.PLAYSTATE_STOPPED, track.playState)
        } finally {
            runCatching { app.unregisterReceiver(receiver) }
            eq.close()
            track.release()
        }
    }

    @Test fun idleEmulatorCanReadBackSharedPhoneEffectAndReleaseIt() {
        val emulator=android.os.Build.HARDWARE in setOf("ranchu","goldfish")
        assumeTrue("This check only runs on a silent test emulator.",emulator)
        val context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(!context.mediaManager.isMusicActive)
        val engine=PhoneEqEngine { AndroidPhoneEffect() }
        try {
            for ((index,profile) in listOf("Cinema","Dialogue","Flat","Cinema").withIndex()) {
                val db=ListeningPolicy.presets.getValue(profile)
                val result=engine.check(EqProgram(db,PersonalPolicy.trim(0,db.max())),index*1000L,force=true)
                Log.i("EncoEqCheck","Shared emulator readback $profile = $result")
                assertEquals("Shared effect on the Android 15 emulator",EqCheck.VERIFIED,result)
            }
        } finally {
            engine.close()
        }
    }

    @Test fun silentStereoSessionReadsBackImportedCurveAndBalance() {
        val supported = AudioEffect.queryEffects()?.any {
            it.type == AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING
        } == true
        val reason = "This Android image does not advertise DynamicsProcessing."
        if (!supported) Log.i("EncoEqCheck", "Skipped. $reason")
        assumeTrue(reason, supported)

        val track = silentTrack()
        val engine = PhoneEqEngine { AndroidPhoneEffect(track.audioSessionId) }
        try {
            assertEquals(AudioTrack.STATE_INITIALIZED, track.state)
            assertTrue("Requires a private session", track.audioSessionId > 0)
            val cinema = EqShape.start(Protocol.newEq, "Cinema")
            val mapped = requireNotNull(PhoneCurve.fromBands("Cinema", cinema.frequencies, cinema.gains))
            val imported = EqProgram(mapped.gains, PersonalPolicy.trim(5, mapped.gains.max()))
            val alternative = EqProgram(List(10) { 0 }, PersonalPolicy.trim(-3, 0))
            for ((index, program) in listOf(imported, alternative, imported).withIndex()) {
                val result = engine.check(program, index * 1000L, force = true)
                Log.i("EncoEqCheck", "Silent private stereo readback ${index + 1} = $result")
                assertEquals("Readback ${index + 1}", EqCheck.VERIFIED, result)
                assertEquals(AudioTrack.PLAYSTATE_STOPPED, track.playState)
            }
        } finally {
            engine.close()
            track.release()
        }
    }
}
