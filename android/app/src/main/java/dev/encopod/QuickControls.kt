package dev.encopod

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.compose.runtime.snapshotFlow
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal fun NotificationCompat.Builder.addControls(context: Context, state: Status): NotificationCompat.Builder {
    fun add(key: Shortcut, id: Int, label: (Int) -> String) {
        val target = key.describe(state).target ?: return
        val intent = Intent(context,StatusAction::class.java).setAction(key.name).putExtra("target",target)
        val action = PendingIntent.getBroadcast(context,id+target,intent,PendingIntent.FLAG_IMMUTABLE)
        addAction(0,label(target),action)
    }
    add(Shortcut.NOISE,20) { if (it == 0) "Noise off" else modes[it] }
    add(Shortcut.GAME,30) { if (it == 1) "Game on" else "Game off" }
    return this
}

class StatusAction : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = Shortcut.entries.firstOrNull { it.name == intent.action } ?: return
        val target = key.freshTarget(BudsLink.status.value,intent.getIntExtra("target",-1)) ?: return
        BudsLink.send(if (key == Shortcut.NOISE) "noise" else "game",target)
    }
}

abstract class SwitchTile : TileService() {
    internal abstract val shortcut: Shortcut
    private var watch: Job? = null
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "eq" || key == null) show(reading())
    }
    private fun reading() = shortcut.describe(
        BudsLink.status.value, ModeRunner.progress.value,
        phoneLinked=ListeningSession.address != null,
        eqEnabled=listeningPrefs.getBoolean("eq",false),
        profile=ListeningSession.appProfile.value?.name,
        verified=ListeningSession.verifiedGains.value != null,
        preview=SoundMatchPreview.gains != null
    )
    override fun onStartListening() {
        super.onStartListening()
        watch?.cancel()
        if (shortcut == Shortcut.PHONE_EQ) listeningPrefs.registerOnSharedPreferenceChangeListener(listener)
        watch = CoroutineScope(Dispatchers.Main.immediate).launch {
            combine(BudsLink.status, ModeRunner.progress, ListeningSession.appProfile,
                ListeningSession.verifiedGains, snapshotFlow { SoundMatchPreview.gains }) { _,_,_,_,_ ->
                reading()
            }.distinctUntilChanged().collect(::show)
        }
    }
    private fun stopWatching() {
        watch?.cancel()
        watch=null
        if (shortcut == Shortcut.PHONE_EQ) listeningPrefs.unregisterOnSharedPreferenceChangeListener(listener)
    }
    override fun onStopListening() { stopWatching(); super.onStopListening() }
    override fun onDestroy() { stopWatching(); super.onDestroy() }
    private fun show(value: QuickState) {
        val tile = qsTile ?: return
        tile.state = when {
            !value.available -> Tile.STATE_UNAVAILABLE
            value.active -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = value.subtitle
        tile.contentDescription = "${tile.label}, ${value.subtitle}"
        tile.updateTile()
    }
    override fun onClick() {
        super.onClick()
        val target = reading().target ?: return
        when (shortcut) {
            Shortcut.NOISE -> BudsLink.send("noise",target)
            Shortcut.GAME -> BudsLink.send("game",target)
            Shortcut.CHAT -> if (target == 0) ModeRunner.finish(true) else ModeRunner.conversation()
            Shortcut.PHONE_EQ -> {
                listeningPrefs.edit { putBoolean("eq",target == 1) }
                ListeningSession.manualEq(this)
            }
        }
        show(reading())
    }
}
class NoiseTile : SwitchTile() { internal override val shortcut = Shortcut.NOISE }
class GameTile : SwitchTile() { internal override val shortcut = Shortcut.GAME }
class ChatTile : SwitchTile() { internal override val shortcut = Shortcut.CHAT }
class PhoneEqTile : SwitchTile() { internal override val shortcut = Shortcut.PHONE_EQ }
