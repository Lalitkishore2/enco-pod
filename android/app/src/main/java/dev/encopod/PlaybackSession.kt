package dev.encopod

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.edit
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

internal const val PAUSE_ON_DROP = "pauseOnDrop"
internal const val BREAK_MINUTES = "breakMinutes"
internal val breakChoices = listOf(30, 45, 60, 90)
private const val BREAK_ID = 803

internal fun Context.breakAlertsEnabled(): Boolean {
    val notifications = getSystemService(NotificationManager::class.java)
    return notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel("battery_care")?.importance != NotificationManager.IMPORTANCE_NONE
}

internal data class PlaybackState(
    val connected: Boolean = false,
    val started: Long = 0,
    val deadline: Long = 0,
    val listening: Long = 0,
    val message: String? = null
)

/** Everything here runs on the connected service's main thread. The timer never wakes the phone. */
internal class PlaybackSession private constructor(
    private val owner: BudsService,
    private val address: String,
    private val streaming: () -> Boolean
) {
    companion object {
        val state = MutableStateFlow(PlaybackState())
        var current: PlaybackSession? = null
            private set

        fun attach(owner: BudsService, address: String, streaming: () -> Boolean) {
            current?.finish(false)
            val session = PlaybackSession(owner, address, streaming)
            current = session
            session.updateOptions()
        }

        fun detached(owner: BudsService) {
            current?.takeIf { it.owner === owner }?.finish(false)
        }

        fun disconnected(address: String) {
            current?.takeIf { it.address == address }?.finish(true)
        }
    }

    private val clock = PlaybackClock()
    private val manager = owner.mediaManager
    private var worker: Job? = null
    private var pauseOnDrop = false
    private val dock=DockTransition()
    private var pauseOnDock=false
    private var week: PlaybackWeek? = null
    private var lastSave=0L

    fun report(buds:BudsState) {
        val placed=dock.changed(buds.left?.charging,buds.right?.charging)
        if (pauseOnDock && placed && playingOnBuds()) {
            message=if (pause()) "Earbud charging. Pause requested." else "Android blocked the pause request."
            publish()
        }
    }

    private fun flushWeek() {
        val currentWeek=week ?: return
        owner.listeningPrefs.edit { putString(WEEK_DATA,currentWeek.encode()) }
    }

    fun clearWeek() {
        week?.clear()
        lastSave=0L
        owner.listeningPrefs.edit { remove(WEEK_DATA) }
    }
    private var interval = 0
    private var message: String? = null

    private fun publish() {
        state.value = PlaybackState(true, clock.started, clock.deadline, clock.listening, message)
    }

    private fun selected() = owner.selected == address && ListeningSession.address == address &&
        BudsLink.status.value.audio && owner.hasBluetooth()

    private fun onBuds() = selected() && manager.selectedMediaOutput(address) != null

    // Avoid pausing another player because Enco Pod itself is producing audio.
    private fun mediaPlaying() = manager.mode == AudioManager.MODE_NORMAL &&
        ListeningSession.mic.value != MicMode.LISTEN && !BackgroundSoundService.state.value.active &&
        manager.isMusicActive && manager.activePlaybackConfigurations.any {
            it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
        }

    private fun playingOnBuds() = runCatching {
        onBuds() && mediaPlaying() && streaming()
    }.getOrDefault(false)

    private fun pause(): Boolean = runCatching {
        val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE)
        manager.dispatchMediaKeyEvent(down)
        manager.dispatchMediaKeyEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP))
    }.isSuccess

    fun updateOptions() {
        val prefs = owner.listeningPrefs
        pauseOnDrop = prefs.getBoolean(PAUSE_ON_DROP, false)
        pauseOnDock = prefs.getBoolean(PAUSE_ON_DOCK, false)
        if (prefs.getBoolean(WEEK_ENABLED,false)) {
            if (week==null) week=PlaybackWeek(prefs.getString(WEEK_DATA,null),LocalDate.now().toEpochDay())
        } else if (week!=null) {
            clearWeek()
            week=null
        }
        val minutes = prefs.getInt(BREAK_MINUTES, 0).takeIf { it in breakChoices } ?: 0
        if (minutes != interval) {
            interval = minutes
            clock.resetListening()
            owner.getSystemService(NotificationManager::class.java).cancel(BREAK_ID)
        }
        schedule()
    }

    fun start(minutes: Int) {
        if (clock.deadline != 0L) return
        message = when {
            !onBuds() -> "Select this device as the media output, then try again."
            !clock.start(SystemClock.elapsedRealtime(), minutes) -> "Choose a duration from 5 to 180 minutes."
            else -> null
        }
        schedule()
    }

    fun extend() {
        if (clock.extend(SystemClock.elapsedRealtime())) schedule()
    }

    fun cancel() {
        clock.cancel()
        message = "Sleep timer canceled."
        schedule()
    }

    private fun schedule() {
        worker?.cancel()
        publish()
        // With all features off there is no idle polling.
        if (!pauseOnDrop && interval == 0 && clock.deadline == 0L && week==null) return
        worker = owner.runMode {
            while (current === this@PlaybackSession) {
                val now = SystemClock.elapsedRealtime()
                val due = clock.deadline
                if (clock.expire(now)) {
                    message = when {
                        now - due > 30_000L -> "The timer ran late. Playback was left alone."
                        !playingOnBuds() -> "Timer ended. No active media on this device."
                        pause() -> "Timer ended. Pause requested."
                        else -> "Timer ended. Android blocked the pause request."
                    }
                }
                val cadence = when {
                    pauseOnDrop -> 2_000L
                    interval > 0 || week!=null -> 5_000L
                    else -> Long.MAX_VALUE
                }
                val playing=cadence!=Long.MAX_VALUE && playingOnBuds()
                week?.let {
                    it.sample(now, LocalDate.now().toEpochDay(), playing)
                    if (now-lastSave>=30_000L) {
                        lastSave=now
                        flushWeek()
                    }
                }
                if (cadence != Long.MAX_VALUE && clock.sample(now, playing, interval)) {
                    if (owner.breakAlertsEnabled()) {
                        BatteryCare.post(owner, BREAK_ID, "Time for a break?",
                            "You’ve listened for about $interval minutes.")
                    }
                }
                publish()
                if (clock.deadline == 0L && cadence == Long.MAX_VALUE) break
                val wait = if (clock.deadline == 0L) cadence else minOf(cadence, clock.deadline - now)
                // Android's coroutine delay uses uptime. Recheck elapsed time after suspend.
                delay(wait.coerceIn(1L, 15_000L))
            }
        }
    }

    // After a genuine disconnect Android may already have moved music to the phone speaker.
    // Decline the action if another headset, cast device or ambiguous route is selected.
    private fun eligibleAfterDrop(): Boolean = runCatching {
        if (!selected() || !mediaPlaying() || !clock.recentlyPlaying(SystemClock.elapsedRealtime())) return false
        if (Build.VERSION.SDK_INT < 33) return onBuds()
        val route = manager.getAudioDevicesForAttributes(mediaMusic).singleOrNull() ?: return false
        route.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || manager.selectedMediaOutput(address)?.id == route.id
    }.getOrDefault(false)

    private fun finish(dropped: Boolean) {
        worker?.cancel()
        flushWeek()
        val requested = dropped && pauseOnDrop && eligibleAfterDrop() && pause()
        current = null
        state.value = PlaybackState(message = when {
            requested -> "Audio device disconnected. Pause requested."
            clock.deadline != 0L -> "Sleep timer canceled when the session ended."
            else -> null
        })
    }
}
