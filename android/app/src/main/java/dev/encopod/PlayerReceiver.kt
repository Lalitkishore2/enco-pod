package dev.encopod

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.os.Build
import androidx.core.content.ContextCompat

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
        // Listening at runtime avoids competing with Android's default MusicFX receiver.
        ContextCompat.registerReceiver(app, this, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onReceive(context: Context, intent: Intent) {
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
            if (Build.VERSION.SDK_INT >= 34 && sentFromUid >= 0 && sentFromUid != uid) return
            sessions.change(owner, id, open)
        }.getOrDefault(false)
        if (accepted) changed()
    }
}
