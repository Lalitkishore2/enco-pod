package dev.encopod

import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlin.math.roundToInt

private const val CHANNEL = "pair"
private fun Context.home(): PendingIntent = PendingIntent.getActivity(this, 8, Intent(this, MainActivity::class.java),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

internal fun Context.createChannel() {
    getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL, "Earbud status", NotificationManager.IMPORTANCE_LOW))
}
internal fun Context.notification(state: Status): Notification {
    val stop = PendingIntent.getService(this, 9, Intent(this, BudsService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
    val title = state.buds.noise?.let { "$MODEL   ·   " + modes[it] } ?: state.title
    return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_buds)
        .setContentTitle(title).setContentText(state.summary).setOnlyAlertOnce(true)
        .setContentIntent(home()).setOngoing(true).setShowWhen(false)
        .addControls(this,state).addAction(0, "End session", stop).build()
}

class BudsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) = update(context)
    companion object {
        fun update(context: Context) {
            // Some Android builds have no widget host or restart it independently.
            try { render(context) } catch (_: RuntimeException) { /* retry on the next reading */ }
        }
        private fun render(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val name = ComponentName(context, BudsWidget::class.java)
            val state = BudsLink.status.value
            if (manager.getAppWidgetIds(name).isEmpty()) return
            val view = RemoteViews(context.packageName, R.layout.widget)
            view.setTextViewText(R.id.widget_title, state.buds.noise?.let { "Enco Pod   ·   " + modes[it] } ?: state.deviceName ?: "Enco Pod")
            view.setTextViewText(R.id.widget_text, state.summary)
            view.setOnClickPendingIntent(R.id.widget_root, context.home())
            manager.updateAppWidget(name, view)
        }
    }
}

internal class ConnectCard(private val context: Context, private val art:DeviceArt, private val title:String) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val Int.dp get() = (this * context.resources.displayMetrics.density).roundToInt()
    private var view: View? = null
    private var meters: TextView? = null
    private var levels: LinearLayout? = null
    private var displayed: List<Pair<String,Cell?>> = emptyList()
    private var mode: Button? = null
    private val dark get() = when(context.prefs.getInt("appearance",2)) {
        0 -> context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        1 -> false
        else -> true
    }
    private val ink get() = if (dark) Color.WHITE else Color.rgb(20,20,22)
    private val muted get() = if (dark) Color.rgb(197,197,202) else Color.rgb(81,81,85)
    private val face by lazy { context.resources.getFont(R.font.manrope) }
    private fun rounded(color: Int) = GradientDrawable().apply { cornerRadius = 30.dp.toFloat(); setColor(color) }
    private fun label(size: Float, tint: Int) = TextView(context).apply {
        textSize = size; setTextColor(tint); gravity = Gravity.CENTER; typeface=face
    }
    // Setup uses the same layout inside an ordinary dialog. Previewing the
    // card never starts an overlay and never changes an earbud setting.
    private fun content(state: Status, preview: Boolean, close: () -> Unit): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(18.dp, 16.dp, 18.dp, 16.dp)
            background = rounded(if(dark) Color.argb(244,35,35,37) else Color.argb(247,245,245,246)).apply {
                setStroke(1.dp,if(dark) 0x44ffffff else 0x1a000000)
            }
            elevation = 10.dp.toFloat()
        }
        root.addView(label(19f, ink).apply { text = title; paint.isFakeBoldText = true })
        if (art.image!=0) root.addView(ImageView(context).apply {
            setImageResource(art.image)
            if (art==DeviceArt.ENCO) colorFilter=android.graphics.ColorMatrixColorFilter(
                android.graphics.ColorMatrix().apply { setSaturation(0f) })
        }, 190.dp, 96.dp)
        levels=LinearLayout(context).also {
            it.gravity=Gravity.CENTER
            root.addView(it,ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        meters = label(15f, muted).also { root.addView(it) }
        mode = Button(context).apply {
            isAllCaps = false; setTextColor(if (dark) Color.BLACK else Color.WHITE); background = rounded(ink)
            if (preview) isEnabled = false
            else setOnClickListener { BudsLink.status.value.buds.noise?.let { BudsLink.send("noise", (it + 1) % 3) } }
        }
        val actions = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            setPadding(0, 12.dp, 0, 0)
            addView(mode, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Button(context).apply {
                isAllCaps = false; setText(android.R.string.ok); setTextColor(ink); setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { close() }
            })
        }
        root.addView(actions)
        update(state)
        return ScrollView(context).apply { addView(root) }
    }

    fun preview(state: Status, close: () -> Unit): View = content(state, true, close)

    fun show(scope: CoroutineScope, state: Status) {
        if (!Settings.canDrawOverlays(context) || context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        dismiss()
        val root = content(state, false, ::dismiss)
        val params = WindowManager.LayoutParams(
            minOf(368.dp, context.resources.displayMetrics.widthPixels - 32.dp),
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = 32.dp }
        runCatching { wm.addView(root, params) }.onSuccess {
            view = root
            root.translationY = 48.dp.toFloat()
            root.animate().translationY(0f).setDuration(380).setInterpolator(android.view.animation.PathInterpolator(.2f,.8f,.2f,1f)).start()
            scope.launch { delay(7500); if (view === root) dismiss() }
        }
    }
    fun update(state: Status) {
        val row=levels ?: return
        val parts=state.batteryParts().takeIf { cells -> cells.any { it.second!=null } }.orEmpty()
        if (displayed!=parts) {
            displayed=parts
            row.removeAllViews()
            for ((name,cell) in parts) {
                val column=LinearLayout(context).apply {
                    orientation=LinearLayout.VERTICAL
                    gravity=Gravity.CENTER
                    addView(label(12f,muted).apply { text=name })
                    addView(label(16f,ink).apply {
                        text=cell?.let { "${it.level}%" + if (it.charging) " ↑" else "" } ?: "—"
                        if (cell?.charging==true) contentDescription="${cell.level}%, charging"
                        if (cell==null) contentDescription="Not reported"
                        paint.isFakeBoldText=true
                    })
                }
                row.addView(column, LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
            }
        }
        meters?.visibility = if (parts.isEmpty() || state.batteryStale) View.VISIBLE else View.GONE
        meters?.text = if (state.batteryStale) "Last reported" else state.stage
        mode?.visibility = if (state.buds.noise == null) View.GONE else View.VISIBLE
        mode?.text = state.buds.noise?.let { modes[it] + if (mode?.isEnabled == true) "  ›" else "" }
    }
    fun dismiss() {
        view?.let { runCatching { wm.removeViewImmediate(it) } }
        view = null; meters = null; mode = null; levels=null; displayed=emptyList()
    }
}

internal fun Context.usageGranted(): Boolean {
    val ops = getSystemService(AppOpsManager::class.java)
    val uid = android.os.Process.myUid()
    val mode = if (Build.VERSION.SDK_INT >= 29) {
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, uid, packageName)
    } else {
        @Suppress("DEPRECATION")
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, uid, packageName)
    }
    return mode == AppOpsManager.MODE_ALLOWED
}

internal class GameAutomation(private val service: BudsService) {
    private val profiles=AppProfileGate()
    fun overrideRoutine()=profiles.override()
    private var manual = false
    private var active = false
    private var restore = false
    private var top: String? = null
    private var last = 0L
    fun override() { manual = true; restore = false }

    private fun foreground(): String? {
        val now = System.currentTimeMillis()
        val begin = if (last == 0L) now - 120000 else minOf(last, now)
        last = now
        val events = service.getSystemService(UsageStatsManager::class.java).queryEvents(begin, now) ?: return null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) top = event.packageName
            if (event.eventType == UsageEvents.Event.ACTIVITY_PAUSED && event.packageName == top) top = null
        }
        return top
    }
    private fun adjustGame(playing: Boolean) {
        val enabled = BudsLink.status.value.buds.game ?: return
        if (playing == active) return
        active = playing
        if (playing) {
            manual = false
            restore = !enabled
            if (restore) service.command(Command("game", 1, automatic = true))
        } else if (restore && !manual) {
            service.command(Command("game", 0, automatic = true))
            restore = false
        }
    }

    fun start(scope: CoroutineScope) = scope.launch {
        val prefs = service.prefs
        val updates = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == "games" || key == APP_RULES) updates.trySend(Unit)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        try {
            while (isActive) {
                val games = prefs.getStringSet("games", null).orEmpty()
                val rules = soundRules(prefs.getStringSet(APP_RULES,null))
                val watching = games.isNotEmpty() || rules.isNotEmpty()
                do {
                    val pkg = if (watching && service.usageGranted()) {
                        withContext(Dispatchers.IO) { runCatching { foreground() }.getOrNull() }
                    } else {
                        last=0L
                        top=null
                        null
                    }
                    ListeningSession.applyRoutine(service,profiles.choose(pkg,rules))
                    adjustGame(pkg != null && pkg in games)
                    // Sleep indefinitely when disabled. Rebuild assignments only after an edit.
                    val changed=if (watching) withTimeoutOrNull(3000) { updates.receive() } else updates.receive()
                } while (isActive && changed==null)
            }
        } finally {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            updates.close()
        }
    }
}
