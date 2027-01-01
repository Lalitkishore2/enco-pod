package dev.encopod

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.edit

internal val Context.batteryPrefs get() = getSharedPreferences("battery_care", Context.MODE_PRIVATE)
internal val batteryParts = listOf("Left", "Right", "Case")
private const val CHANNEL = "battery_care"
private const val LOW_ID = 801
private const val SEPARATION_ID = 802

internal fun SharedPreferences.history() =
    getString("samples", null).orEmpty().lineSequence().mapNotNull(BatterySample::parse).toList()

/** Uses reports from the existing link. No extra poll, scan, location fix or background service. */
internal object BatteryCare {
    private fun alarm(context: Context, token: Long): PendingIntent =
        PendingIntent.getBroadcast(context, SEPARATION_ID,
            Intent(context, BatteryReminder::class.java).putExtra("due", token),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun rejoined(context: Context) {
        if (context.batteryPrefs.contains("due")) {
            context.batteryPrefs.edit { remove("due") }
            context.getSystemService(AlarmManager::class.java).cancel(alarm(context, 0L))
        }
        context.getSystemService(NotificationManager::class.java).cancel(SEPARATION_ID)
    }

    fun connected(context: Context) {
        rejoined(context)
        context.batteryPrefs.edit {
            putLong("session", System.currentTimeMillis())
            remove("armed")
            remove("docked")
        }
    }

    fun end(context: Context) {
        rejoined(context)
        context.batteryPrefs.edit { remove("session"); remove("armed"); remove("docked") }
        context.getSystemService(NotificationManager::class.java).cancel(LOW_ID)
    }

    fun forget(context: Context) {
        end(context)
        context.batteryPrefs.edit { remove("samples"); remove("warned") }
    }

    fun lost(context: Context) {
        val prefs = context.batteryPrefs
        if (!prefs.contains("session")) return // Also deduplicates A2DP and ACL broadcasts.
        val docked = prefs.getBoolean("docked", false)
        end(context)
        if (docked || !prefs.getBoolean("separate", false) || context.selected == null) return
        val due = SystemClock.elapsedRealtime() + ALERT_DELAY
        prefs.edit { putLong("due", due) }
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP, due, alarm(context, due))
    }

    private fun Cell?.reading() = when {
        this == null -> 0
        charging -> -level
        else -> level
    }

    fun report(context: Context, buds: BudsState) {
        val prefs = context.batteryPrefs
        val session = prefs.getLong("session", 0L)
        if (session == 0L || (buds.left == null && buds.right == null && buds.case == null)) return
        val now = System.currentTimeMillis()
        val sample = BatterySample(now, session, buds.left.reading(), buds.right.reading(), buds.case.reading())
        val docked = sample.left < 0 && sample.right < 0
        if (docked != prefs.getBoolean("docked", false)) prefs.edit { putBoolean("docked", docked) }
        if (prefs.getBoolean("history", false)) {
            val old = prefs.history()
            val added = BatteryPolicy.append(old, sample)
            if (added !== old) prefs.edit { putString("samples", added.joinToString("\n") { it.encode() }) }
        }
        if (!prefs.getBoolean("low", false)) return
        val previous = prefs.getInt("armed", 0)
        val check = BatteryPolicy.check(previous, sample.levels, prefs.getInt("threshold", 20))
        if (previous != check.armed) prefs.edit { putInt("armed", check.armed) }
        if (check.crossings.isEmpty() || now - prefs.getLong("warned", 0) in 0 until 10 * MINUTE_MS) return
        val message = check.crossings.joinToString(" · ") { "${batteryParts[it]} ${sample.levels[it]}%" }
        if (post(context, LOW_ID, "Low battery · $MODEL", message)) {
            prefs.edit { putLong("warned", now) }
        }
    }

    internal fun post(context: Context, id: Int, title: String, message: String): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled() ||
            (Build.VERSION.SDK_INT >= 33 && !context.granted(Manifest.permission.POST_NOTIFICATIONS))) return false
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Earbud reminders",
            NotificationManager.IMPORTANCE_DEFAULT))
        val home = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_buds).setContentTitle(title).setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(home).setAutoCancel(true).setTimeoutAfter(30 * MINUTE_MS).build()
        return try {
            manager.notify(id, notification)
            true
        } catch (_: SecurityException) { false }
    }
}

class BatteryReminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.batteryPrefs
        val due = intent.getLongExtra("due", 0)
        if (!BatteryPolicy.separationDue(due, prefs.getLong("due", 0), SystemClock.elapsedRealtime())) return
        prefs.edit { remove("due") }
        val address = context.selected ?: return
        if (!prefs.getBoolean("separate", false) || prefs.contains("session") ||
            BudsLink.status.value.audio || !context.hasBluetooth()) return
        try {
            if (context.adapter?.isEnabled != true) return
            val outputs = context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            if (outputs.any { bluetoothMedia(it.type) &&
                    it.address.equals(address, ignoreCase = true) }) return
        } catch (_: SecurityException) { return }
        BatteryCare.post(context, SEPARATION_ID, "Did you leave your earbuds behind?",
            "Your earbuds disconnected. Check your case and nearby belongings.")
    }
}
