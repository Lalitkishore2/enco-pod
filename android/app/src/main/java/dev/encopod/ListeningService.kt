package dev.encopod

import androidx.core.content.edit
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRouting
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.concurrent.thread
import kotlin.math.max

/** No automatic microphone start, no restart after process death, no saved audio. */
class ListeningService : Service() {
    companion object {
        private const val CHANNEL = "listening-mic"
        private const val ID = 47122
        private const val RATE = 16_000
        private const val STREAM = AudioManager.STREAM_MUSIC
        private const val STOP = "dev.encopod.STOP_LISTENING"

        internal fun start(context: Context, mode: MicMode, address: String) {
            val request = Intent(context, ListeningService::class.java)
                .putExtra("mode", mode.name)
                .putExtra("address", address)
            runCatching { context.startForegroundService(request) }.onFailure {
                ListeningSession.micMessage.value = "Open Enco Pod and allow microphone access first."
            }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val adjustment = ConversationVolume()
    private var transparency = false
    private var talking = false
    private var routeId = -1
    private var routeAddress: String? = null
    private var initialNoise: Int? = null
    private var managedNoise: Int? = null
    @Volatile private var running = false
    @Volatile private var playback: AudioTrack? = null
    @Volatile private var recorder: AudioRecord? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        val mode = MicMode.values().firstOrNull { it.name == intent.getStringExtra("mode") }
        val address = intent.getStringExtra("address")
        val target = mediaManager.budsOutput(address)
        if (target == null || address != ListeningSession.address || mode == null) {
            end("Select your earbuds as the phone’s media output.")
            return START_NOT_STICKY
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            end("Allow microphone access in app settings.")
            return START_NOT_STICKY
        }
        if (mediaManager.mode != AudioManager.MODE_NORMAL || mediaManager.isMicrophoneMute) {
            end("The microphone is muted or a call is active.")
            return START_NOT_STICKY
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val serviceType = if (Build.VERSION.SDK_INT >= 30)
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                startForeground(ID, notification(mode), serviceType)
            } else startForeground(ID, notification(mode))
            ListeningSession.stopSpeech?.invoke()
            if (mode == MicMode.ADAPTIVE) {
                initialNoise = BudsLink.status.value.buds.noise ?: error("Noise control unavailable")
                ListeningSession.adaptiveLabel.value = "Learning the room for six seconds…"
                ModeRunner.manual("noise")
                ListeningSession.cancelAdaptive = {
                    initialNoise = null
                    end("Adaptive noise stopped for a manual change.")
                }
            }
            if (mode == MicMode.LISTEN && listeningPrefs.getInt("gain", 50) > 50) {
                // Never carry a boosted microphone level into a new session.
                listeningPrefs.edit { putInt("gain", 50) }
            }
            ListeningSession.micMessage.value = null
            ListeningSession.mic.value = mode
            routeId = target.id
            routeAddress = address
            running = true
            thread(name = "Enco microphone") {
                val failed = runCatching { process(mode, target) }.isFailure
                main.post {
                    if (running) end(if (failed) "Check the phone microphone and Bluetooth media output." else null)
                }
            }
        }.onFailure { end("Android blocked microphone use. Try again with Enco Pod open.") }
        return START_NOT_STICKY
    }

    private fun notification(mode: MicMode): Notification {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "Listening tools", NotificationManager.IMPORTANCE_LOW
        ))
        val stop = PendingIntent.getService(
            this, ID, Intent(this, ListeningService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_buds)
            .setContentTitle(when(mode) {
                MicMode.LISTEN -> "Live Listen"
                MicMode.CONVERSATION -> "Conversation dip"
                MicMode.ADAPTIVE -> "Adaptive noise control"
            })
            .setContentText("Phone microphone in use")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            builder.setContentIntent(PendingIntent.getActivity(this, ID, it, PendingIntent.FLAG_IMMUTABLE))
        }
        return builder.build()
    }

    private fun createTrack(target: AudioDeviceInfo): AudioTrack {
        val size = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(size > 0)
        val out = AudioTrack.Builder().setAudioAttributes(mediaSpeech)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(max(size, 1280))
            .build()
        playback = out
        check(out.setPreferredDevice(target))
        out.addOnRoutingChangedListener(AudioRouting.OnRoutingChangedListener {
            if (running && it.routedDevice?.id != target.id) end("Audio output changed.")
        }, main)
        out.setVolume(0f)
        out.play()
        val silence = ShortArray(out.bufferSizeInFrames)
        check(out.write(silence, 0, silence.size) == silence.size)
        return out
    }

    private fun process(mode: MicMode, target: AudioDeviceInfo) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val audio = mediaManager
        val source = audio.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC } ?: error("No built-in mic")
        val size = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(size > 0)
        val input = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, max(2560, size)
        )
        recorder = input
        try {
            check(input.state == AudioRecord.STATE_INITIALIZED && input.setPreferredDevice(source))
            val out = if (mode == MicMode.LISTEN) createTrack(target) else null
            val gate = VoiceGate()
            val ambient = AmbientGate()
            val frame = ShortArray(RATE / 50)
            var state = false
            var count = 0
            var unmuted = false
            var volume = 0f
            var desired = 0f
            if (!running) return
            input.startRecording()
            while (running) {
                val length = input.read(frame, 0, frame.size, AudioRecord.READ_BLOCKING)
                if (!running) break
                check(length == frame.size)
                val now = SystemClock.elapsedRealtime()
                if (count++ % 10 == 0) {
                    check(audio.budsOutput(ListeningSession.address)?.id == target.id)
                    check(audio.mode == AudioManager.MODE_NORMAL && !audio.isMicrophoneMute)
                    check(input.routedDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_MIC)
                    if (Build.VERSION.SDK_INT >= 29) check(input.activeRecordingConfiguration?.isClientSilenced != true)
                    desired = listeningPrefs.getInt("gain", 50).coerceIn(10, 150) / 100f
                    if (state) main.post {
                        if (running && talking) adjustment.observe(mediaManager.getStreamVolume(STREAM))
                    }
                }
                if (out != null) {
                    val route = out.routedDevice
                    if (!unmuted && route == null && count < 25) {
                        frame.fill(0)
                        check(out.write(frame, 0, length) == length)
                        continue
                    }
                    check(route?.id == target.id)
                    volume += (desired - volume).coerceIn(-0.08f, 0.025f)
                    for (i in frame.indices) {
                        frame[i] = (frame[i] * volume).toInt().coerceIn(-24000, 24000).toShort()
                    }
                    if (!running) break
                    if (!unmuted) {
                        out.setVolume(1f)
                        unmuted = true
                    }
                    check(out.write(frame, 0, length) == length)
                } else if (mode == MicMode.ADAPTIVE) {
                    ambient.feed(frame)?.let { loud -> main.post { if (running) adapt(loud) } }
                } else {
                    val next = gate.update(frame, now)
                    if (next != state) {
                        state = next
                        main.post { if (running) conversation(next) }
                    }
                }
            }
        } finally {
            recorder = null
            runCatching { input.stop() }
            input.release()
            playback?.let {
                runCatching { it.pause() }
                runCatching { it.flush() }
                it.release()
            }
            playback = null
        }
    }

    private fun adapt(loud: Boolean) {
        val original = initialNoise ?: return
        val status = BudsLink.status.value
        val current = status.buds.noise
        if (current == null || current != (managedNoise ?: original)) {
            initialNoise = null
            end("Noise mode changed elsewhere. Adaptive noise stopped.")
            return
        }
        val target = if (loud) 1 else original
        if (current != target) {
            BudsLink.service?.command(Command("noise",target,automatic=true))
            managedNoise = target
        }
        ListeningSession.adaptiveLabel.value = (if (loud) "Louder surroundings" else "Usual surroundings") +
            " · Target " + modes[target]
    }

    private fun conversation(voice: Boolean) {
        if (talking == voice) return
        talking = voice
        val audio = mediaManager
        // The main Bluetooth service may already have torn down its own state.
        val sameRoute = audio.budsOutput(routeAddress)?.id == routeId
        if (voice && !sameRoute) return
        runCatching {
            val current = audio.getStreamVolume(STREAM)
            val target = if (voice) {
                if (audio.isMusicActive) adjustment.start(current) else null
            } else adjustment.finish(current, volumeLimit(), sameRoute)
            if (target != null) audio.setStreamVolume(STREAM, target, 0)
        }.onFailure { ListeningSession.micMessage.value = "Android blocked the volume adjustment." }
        if (voice) transparency = listeningPrefs.getBoolean("transparent", false)
        if (transparency) {
            BudsLink.conversation(this, voice)
            if (!voice) transparency = false
        }
    }

    private fun end(reason: String?) {
        running = false
        runCatching { playback?.setVolume(0f) }
        ListeningSession.micMessage.value = reason
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        ListeningSession.cancelAdaptive = null
        initialNoise?.let { original ->
            val current = BudsLink.status.value
            if (managedNoise != null && managedNoise != original &&
                (current.buds.noise == managedNoise || current.awaiting)) {
                BudsLink.service?.command(Command("noise",original,automatic=true))
            }
        }
        runCatching { playback?.setVolume(0f) }
        runCatching { playback?.pause() }
        runCatching { playback?.flush() }
        runCatching { recorder?.stop() }
        conversation(false)
        ListeningSession.mic.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
