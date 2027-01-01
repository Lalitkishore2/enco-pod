package dev.encopod

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.concurrent.thread

internal data class SoundState(
    val active: Boolean = false,
    val deadline: Long = Long.MAX_VALUE,
    val message: String? = null
)

class BackgroundSoundService : Service() {
    companion object {
        private const val CHANNEL = "background-sounds"
        private const val ID = 47123
        private const val END = "dev.encopod.STOP_BACKGROUND"
        internal val state = MutableStateFlow(SoundState())
        private var instance: BackgroundSoundService? = null

        internal fun settings(context: Context): SoundOptions {
            val prefs = context.listeningPrefs
            return SoundOptions(
                scene = SoundScene.values().firstOrNull { it.name == prefs.getString("scene", null) }
                    ?: SoundScene.BALANCED,
                level = prefs.getInt("backgroundLevel", 30).coerceIn(0, 100),
                duck = prefs.getBoolean("backgroundDuck", true),
                minutes = prefs.getInt("backgroundMinutes", 30).takeIf { it in SoundOptions.timers } ?: 30
            )
        }

        internal fun update(context: Context, next: SoundOptions, save: Boolean) {
            if (save) context.listeningPrefs.edit {
                putString("scene", next.scene.name)
                putInt("backgroundLevel", next.level)
                putBoolean("backgroundDuck", next.duck)
                putInt("backgroundMinutes", next.minutes)
            }
            instance?.let { service ->
                if (service.options.minutes != next.minutes) {
                    state.value = state.value.copy(deadline = next.deadline(SystemClock.elapsedRealtime()))
                }
                service.options = next
            }
        }

        internal fun play(context: Context, address: String) {
            if (instance != null || state.value.active) return
            runCatching {
                context.startForegroundService(
                    Intent(context, BackgroundSoundService::class.java).putExtra("address", address)
                )
            }.onFailure { state.value = SoundState(message = "Open Enco Pod to start background sounds.") }
        }

        internal fun fadeOut() { instance?.fadeAt = SystemClock.elapsedRealtime() }

        fun stop(context: Context) {
            instance?.silence()
            val intent = Intent(context, BackgroundSoundService::class.java)
            context.stopService(intent)
        }
    }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var options = SoundOptions()
    @Volatile private var running = false
    @Volatile private var output: AudioTrack? = null
    @Volatile private var fadeAt: Long? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == END) {
            if (running) fadeOut() else stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        val address = intent?.getStringExtra("address")
        val target = mediaManager.budsOutput(address)
        if (address == null || target == null || address != ListeningSession.address ||
            mediaManager.mode != AudioManager.MODE_NORMAL) {
            state.value = SoundState(message = "Select your earbuds for media and finish any calls first.")
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else startForeground(ID, notification())
            instance = this
            running = true
            options = settings(this)
            state.value = SoundState(true, options.deadline(SystemClock.elapsedRealtime()))
            thread(name = "Enco background audio") {
                val failure = runCatching { stream(address, target) }.isFailure
                main.post {
                    if (instance === this && running) {
                        if (failure) state.value = SoundState(message = "Check the Bluetooth media output and try again.")
                        stopSelf()
                    }
                }
            }
        }.onFailure {
            state.value = SoundState(message = "Android couldn’t start background playback.")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "Background sounds", NotificationManager.IMPORTANCE_LOW
        ))
        val stop = PendingIntent.getService(
            this, ID, Intent(this, BackgroundSoundService::class.java).setAction(END),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_buds)
            .setContentTitle("Enco background sounds").setContentText("Playing on your earbuds")
            .setOngoing(true).setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            builder.setContentIntent(PendingIntent.getActivity(this, ID, it, PendingIntent.FLAG_IMMUTABLE))
        }
        return builder.build()
    }

    private fun stream(address: String, target: AudioDeviceInfo) {
        val audio = mediaManager
        val rate = BackgroundNoise.RATE
        val format = AudioFormat.ENCODING_PCM_16BIT
        val channels = AudioFormat.CHANNEL_OUT_STEREO
        val minSize = AudioTrack.getMinBufferSize(rate, channels, format)
        check(minSize > 0)
        val noise = BackgroundNoise(System.nanoTime().toInt())
        val frame = ShortArray(rate / 50 * 2)
        // Mix quietly alongside an existing player without taking its focus or changing media volume.
        val track = AudioTrack.Builder().setAudioAttributes(
            privateMedia(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        ).setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(channels)
            .setEncoding(format).build()).setBufferSizeInBytes(maxOf(minSize, frame.size * 4)).build()
        output = track
        try {
            if (!running) return
            check(track.setPreferredDevice(target))
            track.addOnRoutingChangedListener(AudioRouting.OnRoutingChangedListener {
                if (running && runCatching { it.routedDevice?.id }.getOrNull() != target.id) {
                    silence()
                    stopSelf()
                }
            }, main)
            track.setVolume(0f)
            track.play()
            val silence = ShortArray(track.bufferSizeInFrames * 2)
            check(track.write(silence, 0, silence.size) == silence.size)
            val start = SystemClock.elapsedRealtime()
            var nextCheck = 0L
            var otherMedia = false
            var audible = false
            var level = 0f
            while (running && ListeningSession.address == address) {
                val now = SystemClock.elapsedRealtime()
                val remaining = state.value.deadline - now
                val fade = fadeAt?.let { (1f - (now - it) / 450f).coerceIn(0f, 1f) } ?: 1f
                if (remaining <= 0 || fade == 0f) break
                val route = track.routedDevice
                if (!audible && route == null && now - start < 600) {
                    check(track.write(frame, 0, frame.size) == frame.size)
                    continue
                }
                check(route?.id == target.id)
                if (now >= nextCheck) {
                    check(audio.budsOutput(address)?.id == target.id && audio.mode == AudioManager.MODE_NORMAL)
                    // One active media configuration is ours. isMusicActive alone always sees it.
                    otherMedia = runCatching {
                        audio.activePlaybackConfigurations.count {
                            it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA ||
                                it.audioAttributes.usage == AudioAttributes.USAGE_GAME
                        } > 1
                    }.getOrDefault(false)
                    nextCheck = now + 300
                }
                val config = options
                val wanted = config.gain(now - start, remaining, otherMedia)
                level += (wanted - level).coerceIn(-.065f, .025f)
                noise.render(frame, config.scene, level * fade)
                if (!running || ListeningSession.address != address) break
                if (!audible) {
                    track.setVolume(1f)
                    audible = true
                }
                check(track.write(frame, 0, frame.size) == frame.size)
            }
        } finally {
            output = null
            runCatching { track.pause() }
            runCatching { track.flush() }
            track.release()
        }
    }

    private fun silence() {
        running = false
        runCatching { output?.setVolume(0f) }
        runCatching { output?.pause() }
        runCatching { output?.flush() }
    }

    override fun onDestroy() {
        silence()
        if (instance === this) {
            instance = null
            state.value = SoundState(message = state.value.message)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
