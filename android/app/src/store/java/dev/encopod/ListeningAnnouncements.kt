package dev.encopod

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.media.AudioManager
import android.media.AudioRouting
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

/**
 * Store edition only. No reads of message extras, contacts or senders. A local voice synthesizes
 * one selected app label. Playback begins muted until Android confirms routing.
 */
class ListeningAnnouncements : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private var generation = 0
    private var engine: TextToSpeech? = null
    private var player: MediaPlayer? = null
    private var wave: File? = null
    private var lastAt = -20_000L
    private val timeout = Runnable { finish("Speech timed out. Check your offline voice.") }
    private val cancel: () -> Unit = { finish() }

    override fun onListenerConnected() {
        ListeningSession.access.value = true
        ListeningSession.stopSpeech = cancel
    }

    override fun onListenerDisconnected() {
        release()
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun release() {
        if (ListeningSession.stopSpeech === cancel) {
            ListeningSession.access.value = false
            ListeningSession.stopSpeech = null
        }
        finish()
    }

    private fun permitted(pkg: String): Boolean {
        val prefs = listeningPrefs
        if (!prefs.getBoolean("say", false)) return false
        val chosen = prefs.getStringSet("apps", null)?.contains(pkg) == true
        if (!chosen) return false
        val audio = mediaManager
        val lock = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        return ListeningPolicy.canAnnounce(
            enabled = true,
            chosen = chosen,
            regular = audio.mode == AudioManager.MODE_NORMAL,
            userPresent = !lock.isKeyguardLocked && !lock.isDeviceLocked,
            quiet = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
                manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL,
            singleOutput = audio.budsOutput(ListeningSession.address) != null,
            micOn = ListeningSession.mic.value != null
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        val now = SystemClock.elapsedRealtime()
        if (sbn.user != Process.myUserHandle() || pkg == packageName ||
            sbn.isOngoing || now - lastAt < 12_000 || engine != null ||
            sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        runCatching {
            if (!permitted(pkg)) return
            val ranking = Ranking()
            if (!currentRanking.getRanking(sbn.key, ranking) || !ranking.matchesInterruptionFilter() ||
                ranking.importance < NotificationManager.IMPORTANCE_DEFAULT) return
            val app = packageManager.getApplicationInfo(pkg, 0)
            val label = packageManager.getApplicationLabel(app).toString()
                .filter { !it.isISOControl() }.trim().take(50)
            if (label.isBlank()) return
            lastAt = now
            begin(pkg, label)
        }.onFailure { finish("Couldn’t prepare an offline announcement.") }
    }

    private fun begin(pkg: String, label: String) {
        val id = ++generation
        main.postDelayed(timeout, 12_000L)
        engine = TextToSpeech(applicationContext) { status ->
            main.post {
                if (id != generation) return@post
                runCatching {
                    val tts = checkNotNull(engine)
                    check(status == TextToSpeech.SUCCESS)
                    val available = tts.voices.orEmpty().filter {
                        !it.isNetworkConnectionRequired &&
                            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
                    }
                    val locale = Locale.getDefault()
                    val voice = available.firstOrNull { it.locale == locale }
                        ?: available.firstOrNull { it.locale.language == locale.language }
                        ?: available.firstOrNull { it.locale.language == "en" }
                        ?: error("No local voice")
                    check(tts.setVoice(voice) == TextToSpeech.SUCCESS)
                    check(tts.voice?.isNetworkConnectionRequired == false)
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String) = Unit
                        override fun onDone(utteranceId: String) {
                            main.post { if (id == generation) play(pkg, id) }
                        }
                        @Deprecated("Platform callback")
                        override fun onError(utteranceId: String) {
                            main.post { if (id == generation) finish("Offline speech failed.") }
                        }
                    })
                    // synthesizeToFile keeps TTS engines away from the default speaker.
                    val file = File.createTempFile("app-name-", ".wav", cacheDir)
                    wave = file
                    check(tts.synthesizeToFile(label, Bundle(), file, id.toString()) == TextToSpeech.SUCCESS)
                }.onFailure { finish("Install an offline speech voice in Android settings.") }
            }
        }
    }

    private fun play(pkg: String, id: Int) {
        runCatching {
            if (!permitted(pkg)) return finish()
            val target = mediaManager.budsOutput(ListeningSession.address) ?: return finish()
            val audio = MediaPlayer()
            player = audio
            audio.setAudioAttributes(mediaSpeech)
            audio.setDataSource(checkNotNull(wave).absolutePath)
            wave?.delete()
            check(audio.setPreferredDevice(target))
            audio.setVolume(0f, 0f)
            audio.addOnRoutingChangedListener(AudioRouting.OnRoutingChangedListener { route ->
                if (generation == id && route.routedDevice?.id != target.id) finish()
            }, main)
            audio.setOnErrorListener { _, _, _ ->
                if (generation == id) finish("The offline voice could not play.")
                true
            }
            audio.setOnCompletionListener { if (generation == id) finish() }
            audio.setOnPreparedListener {
                if (generation == id) runCatching {
                    if (!permitted(pkg)) return@setOnPreparedListener finish()
                    audio.start()
                    verifyPlayback(audio, pkg, id, target.id, 0)
                }.onFailure { finish() }
            }
            audio.prepareAsync()
        }.onFailure { finish("Playback unavailable on the selected buds.") }
    }

    private fun verifyPlayback(audio: MediaPlayer, pkg: String, id: Int, routeId: Int, attempt: Int) {
        if (generation != id) return
        runCatching {
            val route = audio.routedDevice
            if (route == null && attempt < 5) {
                main.postDelayed({ verifyPlayback(audio, pkg, id, routeId, attempt + 1) }, 12L)
            } else if (route?.id == routeId && permitted(pkg)) {
                audio.setVolume(0.65f, 0.65f)
                ListeningSession.ttsMessage.value = null
                main.postDelayed({ verifyPlayback(audio, pkg, id, routeId, 5) }, 150L)
            } else finish()
        }.onFailure { finish() }
    }

    private fun finish(message: String? = null) {
        generation++
        main.removeCallbacks(timeout)
        if (message != null) ListeningSession.ttsMessage.value = message
        runCatching { player?.setVolume(0f, 0f) }
        runCatching { player?.release() }
        player = null
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        engine = null
        wave?.delete()
        wave = null
    }
}
