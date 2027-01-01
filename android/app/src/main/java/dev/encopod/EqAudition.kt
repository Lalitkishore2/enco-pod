package dev.encopod

import android.media.AudioFormat
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Handler
import android.os.Build
import android.os.Looper
import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*

/** Render the difference locally. OS and earbud effects remain common to both samples. */
@Composable internal fun EqAudition(frequencies: List<Int>, gains: List<Int>) {
    val audio = LocalContext.current.mediaManager
    val headphones = selectedOutput(ListeningSession.address, privateAudio = true) != null
    var curved by remember(frequencies, gains) { mutableStateOf<Boolean?>(null) }
    var error by remember { mutableStateOf(false) }
    var playback by remember { mutableStateOf<Job?>(null) }
    fun stop() {
        playback?.cancel()
        curved = null
    }
    LifecycleResumeEffect(frequencies, gains) {
        onPauseOrDispose { stop() }
    }
    LaunchedEffect(curved, frequencies, gains) {
        val applyCurve = curved ?: return@LaunchedEffect
        playback = coroutineContext.job
        error = false
        try {
            val address = checkNotNull(ListeningSession.address)
            withContext(Dispatchers.IO) {
                val samples = AuditionNoise.render(frequencies, if (applyCurve) gains else List(gains.size) { 0 })
                ensureActive()
                withTimeout(3000) { playSample(audio, address, samples) }
            }
        } catch (_: Exception) {
            ensureActive()
            error = true
        } finally {
            if (playback === coroutineContext.job) {
                playback = null
                curved = null
            }
        }
    }
    Note(if (!headphones) "Test sounds require Bluetooth headphones. To hear phone EQ on a speaker, play music in a compatible app."
        else if (error) "Select these earbuds for media and finish any calls before testing."
        else "Compare one second of soft noise at low volume. This tests the sample only. Other effects still apply.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (eq in listOf(false, true)) {
            val active = curved == eq
            OutlinedButton(
                onClick = { if (active) stop() else curved = eq },
                enabled = active || (headphones && curved == null),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingValues(8.dp)
            ) { Text(if (active) "Stop sample" else if (eq) "Play curve" else "Play flat") }
        }
    }
}

// EQ previews stay private. Only the explicit Find action can target a Bluetooth speaker.
internal suspend fun playSample(audio: AudioManager, address: String, pcm: ShortArray, locator: Boolean = false) {
    fun output() = if (locator) audio.selectedMediaOutput(address) else audio.budsOutput(address)
    val target = checkNotNull(output())
    check(audio.mode == AudioManager.MODE_NORMAL && address == ListeningSession.address)
    if (locator) check(audio.getStreamVolume(AudioManager.STREAM_MUSIC) > 0)
    val format = AudioFormat.Builder().setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(AuditionNoise.RATE).build()
    val track = AudioTrack.Builder().setAudioAttributes(if (locator) mediaMusic else mediaSpeech)
        .setAudioFormat(format).build()
    fun routed() = if (Build.VERSION.SDK_INT >= 36) track.routedDevices.singleOrNull()?.id else track.routedDevice?.id
    val lost = AtomicBoolean(false)
    fun mute() {
        lost.set(true)
        runCatching { track.setVolume(0f) }
    }
    val watcher = AudioRouting.OnRoutingChangedListener {
        if (runCatching { routed() }.getOrNull() != target.id) mute()
    }
    val focus = if (locator) AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(mediaMusic)
        .setOnAudioFocusChangeListener { if (it < 0) mute() }
        .build() else null
    try {
        if (focus != null) check(audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        check(track.setPreferredDevice(target))
        check(track.setVolume(0f) == AudioTrack.SUCCESS)
        track.play()
        // An output preference alone cannot establish the actual route. Start with silence.
        val silence = ShortArray(track.bufferSizeInFrames)
        check(track.write(silence, 0, silence.size) == silence.size)
        while (routed() == null && !lost.get()) delay(10)
        track.addOnRoutingChangedListener(watcher, Handler(Looper.getMainLooper()))
        var sent = 0
        while (track.playbackHeadPosition < silence.size + pcm.size) {
            currentCoroutineContext().ensureActive()
            check(!lost.get() && AuditionNoise.onRoute(
                address, ListeningSession.address, target.id, output()?.id,
                routed(), audio.mode != AudioManager.MODE_NORMAL
            ))
            if (sent < pcm.size) {
                if (sent == 0) check(track.setVolume(1f) == AudioTrack.SUCCESS)
                check(!lost.get())
                val count = track.write(pcm, sent, minOf(960, pcm.size - sent), AudioTrack.WRITE_NON_BLOCKING)
                check(count >= 0)
                sent += count
            }
            delay(10)
        }
    } finally {
        runCatching { track.setVolume(0f) }
        runCatching { track.removeOnRoutingChangedListener(watcher) }
        runCatching { track.pause() }
        runCatching { track.flush() }
        if (focus != null) runCatching { audio.abandonAudioFocusRequest(focus) }
        track.release()
    }
}
