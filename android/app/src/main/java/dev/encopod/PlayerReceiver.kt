package dev.encopod

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.os.Build
import androidx.core.content.ContextCompat

// Android can resolve the player broadcast to one manifest receiver before dispatch.
// A component override outlives the process, so reset it on a cold start as well.
class PlayerSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ListeningSession.playerEvent(context, intent, if (Build.VERSION.SDK_INT >= 34) sentFromUid else -1)
    }

    companion object {
        private var active: Boolean? = null
        internal fun listen(app: Context, on: Boolean) {
            if (active == on) return
            runCatching {
                val component = ComponentName(app, PlayerSessionReceiver::class.java)
                val target = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                val manager = app.packageManager
                if (manager.getComponentEnabledSetting(component) != target)
                    manager.setComponentEnabledSetting(component, target, PackageManager.DONT_KILL_APP)
                active = on
            }
        }
    }
}

/** Listen while connected, even when EQ is off. Some players announce only once at launch. */
internal class PlayerReceiver(private val changed: () -> Unit) : BroadcastReceiver() {
    private val sessions = PlayerSessions()
    val ids get() = sessions.ids
    fun register(owner: String, id: Int) = sessions.register(owner,id)

    fun start(app: Context) {
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        // Retain runtime delivery on phones that broadcast directly to listening apps.
        ContextCompat.registerReceiver(app, this, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onReceive(context: Context, intent: Intent) {
        handle(context, intent, if (Build.VERSION.SDK_INT >= 34) sentFromUid else -1)
    }

    fun handle(context: Context, intent: Intent, sender: Int) {
        val open = when (intent.action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> true
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> false
            else -> return
        }
        val accepted = runCatching {
            if (open && intent.getIntExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                !in setOf(AudioEffect.CONTENT_TYPE_MUSIC, AudioEffect.CONTENT_TYPE_GAME, AudioEffect.CONTENT_TYPE_MOVIE)) return
            val id = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
            val owner = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: return
            if (id <= 0 || owner.isBlank() || owner.length > 255) return
            val uid = context.packageManager.getPackageUid(owner, 0)
            // Identity sharing is optional. Never trust a conflicting identity when available.
            if (sender >= 0 && sender != uid && sender != android.os.Process.SYSTEM_UID) return
            sessions.change(owner, id, open)
        }.getOrDefault(false)
        if (accepted) changed()
    }
}
