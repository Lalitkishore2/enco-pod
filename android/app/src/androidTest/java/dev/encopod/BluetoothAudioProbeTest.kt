package dev.encopod

import android.Manifest
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in on the silent emulator. Decode the receiver's SBC stream to measure actual output. */
class BluetoothAudioProbeTest {
    @Test @SdkSuppress(minSdkVersion=33)
    fun renderOppositeCurvesToVirtualHeadset() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("audioProbe") == "true")
        check(Build.HARDWARE in listOf("ranchu","goldfish"))
        val test = InstrumentationRegistry.getInstrumentation()
        val app = test.targetContext
        test.uiAutomation.grantRuntimePermission(app.packageName,Manifest.permission.BLUETOOTH_CONNECT)
        kotlinx.coroutines.runBlocking { app.refreshGrantedRoute() }
        val pair = app.bondedAudioCandidates().single { it.name == "Sesh ANC" }
        val target = checkNotNull(app.mediaManager.selectedMediaOutput(pair.address))
        val pcm = ShortArray(2*48000) { i ->
            val t = (i/2)*2*PI/48000
            if (i<9600 || i>=86400) 0 else ((sin(125*t)+sin(1000*t)+sin(4000*t))*1450).toInt().toShort()
        }
        val track = AudioTrack.Builder().setAudioAttributes(mediaMusic)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(48000)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(16384).build()
        val oldPair = app.selected
        val old = app.listeningPrefs.all
        check(ListeningSession.address==null)
        try {
            check(track.setPreferredDevice(target))
            track.play()
            check(track.write(ShortArray(48000),0,48000)==48000)
            app.prefs.edit().putString("pair",pair.address).apply()
            app.listeningPrefs.edit().putBoolean("eq",false).putInt("balance",0).apply()
            val output=pair.pairedOutput(listOf(target))
            test.runOnMainSync { ListeningSession.connected(app,output) }
            // Exercise the same six-band conversion, preferences and playback loop as Use on phone.
            val hz = Protocol.newEq.frequencies
            val up = listOf(6,6,0,-6,-6,-6)
            for (direct in listOf(false,true)) for (compat in listOf(false,true)) {
                test.runOnMainSync {
                    app.listeningPrefs.edit().putBoolean("compatEq",compat).putBoolean("playerEq",direct).apply()
                    if (direct) check(ListeningSession.registerPlayer(app.packageName,track.audioSessionId))
                }
                for (gains in listOf(List(6){0},up,up.map { -it })) {
                    check(track.routedDevice?.id==target.id)
                    val expected=PhoneCurve.fromBands("Probe",hz,gains)!!.gains
                    test.runOnMainSync {
                        check(app.applyPhoneCurve("Probe",hz,gains))
                        if (gains.first()==0) ListeningSession.reapply(app)
                    }
                    val route=if(direct) "Player EQ" else "Shared EQ"
                    val result=runBlocking {
                        withTimeout(6000) { ListeningSession.eqMessage.first { it?.startsWith(route)==true } }
                    }
                    assertEquals(expected,ListeningSession.verifiedGains.value)
                    Log.i("EncoProbe","direct=$direct compat=$compat bass=${gains[0]} $result")
                    SystemClock.sleep(80)
                    check(track.write(pcm,0,pcm.size)==pcm.size)
                }
            }
            check(track.write(ShortArray(48000),0,48000)==48000)
        } finally {
            test.runOnMainSync { ListeningSession.disconnected(app) }
            track.release()
            app.prefs.edit().putString("pair",oldPair).apply()
            val reset=app.listeningPrefs.edit()
            for (key in app.listeningPrefs.all.keys+old.keys) {
                if (!old.containsKey(key)) reset.remove(key)
                else when (val value=old[key]) {
                    is Boolean -> reset.putBoolean(key,value)
                    is Int -> reset.putInt(key,value)
                    is String -> reset.putString(key,value)
                }
            }
            reset.apply()
        }
    }
}
