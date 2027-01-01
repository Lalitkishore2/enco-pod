package dev.encopod

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

internal val Context.listeningPrefs get() = getSharedPreferences("enco_listen", Context.MODE_PRIVATE)
internal val Context.mediaManager get() = getSystemService(Context.AUDIO_SERVICE) as AudioManager
internal fun privateMedia(contentType: Int): AudioAttributes =
    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(contentType)
        .apply {
            // Third-party playback capture and its opt-out both arrived in Android 10.
            if (Build.VERSION.SDK_INT >= 29) setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
        }.build()

internal val mediaSpeech by lazy { privateMedia(AudioAttributes.CONTENT_TYPE_SPEECH) }
internal val mediaMusic by lazy { privateMedia(AudioAttributes.CONTENT_TYPE_MUSIC) }

// Numeric comparisons only. Older releases do not report LE Audio sinks.
@Suppress("InlinedApi")
internal fun bluetoothMedia(type: Int) = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
    type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER

// API 33+ predicts the actual set of media routes, including mirrored outputs.
// Older Android only lists attached hardware. A2DP being connected is not proof
// of playback when a second external media sink is also available.
@Suppress("InlinedApi")
internal inline fun <T : Any> mediaRoute(
    selected: String?, outputs: List<T>, legacy: Boolean, type: (T) -> Int, address: (T) -> String
): T? {
    if (!usablePairAddress(selected)) return null
    val sink = if (!legacy) outputs.singleOrNull() else outputs.singleOrNull {
        when (type(it)) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_TELEPHONY -> false
            else -> true
        }
    }
    sink ?: return null
    if (legacy && type(sink) != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) return null
    return sink.takeIf { bluetoothMedia(type(it)) && address(it).equals(selected, ignoreCase = true) }
}

internal fun AudioManager.selectedMediaOutput(address: String?, speech: Boolean = false): AudioDeviceInfo? {
    if (address.isNullOrBlank()) return null
    return runCatching {
        val outputs = if (Build.VERSION.SDK_INT >= 33) {
            getAudioDevicesForAttributes(if (speech) mediaSpeech else mediaMusic)
        } else {
            @Suppress("DEPRECATION")
            if (!isBluetoothA2dpOn) return null
            getDevices(AudioManager.GET_DEVICES_OUTPUTS).asList()
        }
        mediaRoute(address, outputs, Build.VERSION.SDK_INT < 33, { it.type }, { it.address })
    }.getOrNull()
}

// Private audio producers must keep using this stricter route, including their periodic rechecks.
internal fun AudioManager.budsOutput(address: String?): AudioDeviceInfo? {
    if (address == null) return null
    val pair = ListeningSession.pair?.takeIf { it.address == address } ?: return null
    return selectedMediaOutput(address, speech = true)?.takeIf {
        pair.privateAudio(it.type, BudsLink.status.value.buds.product)
    }
}

internal fun Context.volumeLimit(): Int {
    val max = mediaManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    return if (!listeningPrefs.getBoolean("limit", false)) max else
        ListeningPolicy.ceiling(max, listeningPrefs.getInt("percent", 70))
}

internal enum class MicMode { LISTEN, CONVERSATION, ADAPTIVE }

/** Held only for a matching selected Bluetooth media connection, independent of tab lifetime. */
object ListeningSession {
    private val main = Handler(Looper.getMainLooper())
    private var tick: Runnable? = null
    internal val mic = MutableStateFlow<MicMode?>(null)
    internal val adaptiveLabel = MutableStateFlow("")
    internal var cancelAdaptive: (() -> Unit)? = null
    internal val micMessage = MutableStateFlow<String?>(null)
    internal val eqMessage = MutableStateFlow<String?>(null)
    internal val limitMessage = MutableStateFlow<String?>(null)
    internal val ttsMessage = MutableStateFlow<String?>(null)
    internal val access = MutableStateFlow(false)
    internal var stopSpeech: (() -> Unit)? = null
    @Volatile internal var pair: PairedOutput? = null
        private set
    internal val address get() = pair?.address
    internal val appProfile = MutableStateFlow<PhoneCurve?>(null)

    internal fun applyRoutine(context: Context, profile:String?) = onMain {
        val next=profile?.takeIf { address!=null }?.let(::routineCurve)
        if (appProfile.value!=next) {
            appProfile.value=next
            refresh(context)
        }
    }

    internal fun manualEq(context: Context) = onMain {
        BudsLink.service?.overrideRoutine()
        appProfile.value=null
        refresh(context)
    }

    internal val verifiedGains = MutableStateFlow<List<Int>?>(null)
    internal fun registerPlayer(owner: String, id: Int) =
        address != null && playerReceiver?.register(owner,id) == true

    internal fun playerEvent(context: Context, intent: Intent, sender: Int) {
        playerReceiver?.handle(context,intent,sender)
    }

    internal fun reapply(context: Context) = onMain {
        clearMix()
        refresh(context)
    }

    private val engine = PlayerEq(::AndroidPhoneEffect)
    private var playerReceiver: PlayerReceiver? = null
    // A single lane orders effect I/O, including cancellation, release and rapid A/B switches.
    private val eqWorker = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var eqJob: Job? = null

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    internal fun connected(context: Context, device: PairedOutput) = onMain {
        if (address != device.address) {
            if (address != null) disconnected(context)
            pair = device
            val app = context.applicationContext
            playerReceiver = runCatching {
                PlayerReceiver {
                    if (eqJob != null && app.listeningPrefs.getBoolean("playerEq", true)) refresh(app)
                }.also { it.start(app) }
            }.getOrNull()
            refresh(context)
        }
    }

    fun disconnected(context: Context) = onMain {
        pair = null
        PlayerSessionReceiver.listen(context,false)
        playerReceiver?.let { runCatching { context.applicationContext.unregisterReceiver(it) } }
        playerReceiver = null
        appProfile.value=null
        tick?.let { main.removeCallbacks(it) }
        tick = null
        Intent(context, ListeningService::class.java).let { context.stopService(it) }
        stopSpeech?.invoke()
        SoundMatchPreview.clear()
        clearMix()
        limitMessage.value = null
    }

    internal fun refresh(context: Context) = onMain {
        val app = context.applicationContext
        val prefs = app.listeningPrefs
        tick?.let { main.removeCallbacks(it) }
        tick = null
        if (!prefs.getBoolean("say", false)) stopSpeech?.invoke()
        limitMessage.value = null
        val target = address?.takeIf { it == app.selected }
        val preview = SoundMatchPreview.gains
        val routine = appProfile.value?.gains
        val enabled = preview != null || routine != null || prefs.getBoolean("eq",false)
        PlayerSessionReceiver.listen(app,target!=null && enabled && prefs.getBoolean("playerEq",true))
        if (target == null || !enabled) {
            if (target == null) SoundMatchPreview.clear()
            clearMix()
        } else {
            val bands = preview ?: routine ?: ListeningPolicy.parseBands(prefs.getString("bands", null))
            val trim = PersonalPolicy.trim(prefs.getInt("balance", 0), bands.maxOrNull() ?: 0)
            checkMix(app, target, EqProgram(bands, trim), preview != null)
        }
        if (!prefs.getBoolean("limit", false) || target == null) return@onMain
        val audio = app.mediaManager
        tick = object : Runnable {
            override fun run() {
                if (this !== tick || address != target || app.selected != target) return
                val available = audio.musicReady(target)
                limitMessage.value = if (available) enforceLimit(app) else null
                main.postDelayed(this, if (available) 450L else 1500L)
            }
        }.also { main.post(it) }
    }

    private fun enforceLimit(app: Context): String = runCatching {
        val audio = app.mediaManager
        val max = app.volumeLimit()
        val stream = AudioManager.STREAM_MUSIC
        if (audio.isVolumeFixed) error("Fixed volume")
        if (audio.getStreamVolume(stream) > max) {
            audio.setStreamVolume(stream, max, 0)
            check(audio.getStreamVolume(stream) <= max)
        }
        "Watching media volume"
    }.getOrDefault("Android blocked volume changes.")

    private fun clearMix() {
        verifiedGains.value = null
        eqMessage.value = null
        eqJob?.cancel() ?: return
        eqJob = null
        eqWorker.launch { engine.close() }
    }

    private fun checkMix(app: Context, target: String, requested: EqProgram, preview: Boolean) {
        eqJob?.cancel()
        val sessions = if (app.listeningPrefs.getBoolean("playerEq", true)) playerReceiver?.ids.orEmpty()
            else emptySet()
        val compat = app.listeningPrefs.getBoolean("compatEq", false)
        verifiedGains.value = null
        eqMessage.value = "Checking Android’s audio effect…"
        eqJob = eqWorker.launch {
            val audio = app.mediaManager
            var force = true
            var wasPlaying = runCatching { audio.isMusicActive }.getOrDefault(false)
            fun routed() = address == target && app.selected == target && audio.musicReady(target)

            while (isActive) {
                val result = if (routed()) {
                    val playing = runCatching { audio.isMusicActive }.getOrDefault(false)
                    // Recheck ownership and all bands when playback starts on this output.
                    if (playing && !wasPlaying) force = true
                    wasPlaying = playing
                    engine.check(requested, SystemClock.elapsedRealtime(), force, sessions, compat).takeIf {
                        it.check != EqCheck.VERIFIED || !force || routed()
                    }
                } else null
                if (result == null) {
                    engine.close()
                    if (preview) {
                        withContext(Dispatchers.Main.immediate) {
                            SoundMatchPreview.clear()
                            refresh(app)
                        }
                        return@launch
                    }
                }
                force = result == null
                // A canceled comparison must never mark the next curve as verified.
                withContext(Dispatchers.Main.immediate) {
                    // Mapped standard bands cannot confirm a ten-band Sound Match sample.
                    verifiedGains.value = requested.gains.takeIf {
                        result?.check == EqCheck.VERIFIED && !(preview && compat)
                    }
                    eqMessage.value = result?.message
                        ?: "Phone EQ paused until music can play on this device."
                }
                delay(1500L)
            }
        }
    }
}

internal fun AudioManager.musicReady(address: String?): Boolean = runCatching {
    mode == AudioManager.MODE_NORMAL && selectedMediaOutput(address) != null
}.getOrDefault(false)
