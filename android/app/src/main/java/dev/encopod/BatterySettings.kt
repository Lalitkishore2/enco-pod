package dev.encopod

import android.app.NotificationManager
import android.content.SharedPreferences
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun BatterySettings(connected: Boolean, generic: Boolean=false) {
    val context = LocalContext.current
    val prefs = context.batteryPrefs
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val values = remember(revision) { prefs.all }
    val low = values["low"] == true
    val separate = values["separate"] == true
    val save = values["history"] == true
    Section("Alerts")
    Panel {
        if (!generic) {
        Toggle("Low battery alert", low) { enabled ->
            prefs.edit { putBoolean("low", enabled); remove("armed") }
            BatteryCare.report(context, BudsLink.status.value.buds)
        }
        if (low) {
            val saved = values["threshold"] as? Int ?: 20
            var threshold by remember(saved) { mutableIntStateOf(saved) }
            Label("Alert at $threshold%")
            ToneSlider(threshold.toFloat(), { threshold = (it / 5).roundToInt() * 5 },
                Modifier.fillMaxWidth().semantics { contentDescription = "Low battery threshold, $threshold percent" },
                valueRange = 10f..40f, steps = 5, onValueChangeFinished = {
                    prefs.edit { putInt("threshold", threshold); remove("armed") }
                    BatteryCare.report(context, BudsLink.status.value.buds)
                })
            Note("Warn when a bud or the case drops to this level. Alerts need a higher reading first and are spaced at least 10 minutes apart.")
        }
        }

        Toggle("Left-behind reminder", separate) { enabled ->
            prefs.edit { putBoolean("separate", enabled) }
            if (!enabled) BatteryCare.rejoined(context)
        }
        Note("After a disconnect, wait at least a minute for the buds to reconnect. Battery restrictions can delay the alert. Closing the case or switching devices can trigger it too. No location needed.")
        if (separate) Note("Use End session before putting the buds away to skip the reminder.")
        if ((low || separate) && !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
            Note("Allow notifications in Setup to receive reminders.")
        }
    }
    if (generic) {
        Note("Buds checks the battery while open. Android can also report changes. History and low battery alerts need a supported earbud profile.")
        return
    }
    Panel {
        Toggle("Keep battery history", save) { enabled ->
            prefs.edit {
                putBoolean("history", enabled)
                if (!enabled) remove("samples")
            }
            if (enabled) BatteryCare.report(context, BudsLink.status.value.buds)
        }
        Note("The last ${BatteryPolicy.LIMIT} readings stay on this phone. Switching history off erases them.")
        if (save) {
            val points = remember(revision) { prefs.history() }
            val now = System.currentTimeMillis()
            if (points.isEmpty()) Note("Waiting for a battery reading.")
            else {
                val latest = points.last()
                val time = DateUtils.formatDateTime(context, latest.time, DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE)
                Note("Last reading · $time")
                var hasEstimate = false
                for (side in 0..2) {
                    if (points.none { it.levels[side] != 0 }) continue
                    val value = latest.levels[side]
                    val level = when {
                        value < 0 -> "${-value}% · charging"
                        value > 0 -> "$value%"
                        else -> "Unavailable"
                    }
                    Label("${batteryParts[side]}  ·  $level")
                    if (points.size > 1) BatteryChart(points, side)
                    if (latest.session == values["session"] && connected) {
                        BatteryPolicy.estimateMinutes(points, side, now)?.let { minutes ->
                            hasEstimate = true
                            val left = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
                            Note("About $left left at this rate")
                        }
                    }
                }
                Note("Oldest to newest readings. Gaps mark missing readings or a new session.")
                Note(if (hasEstimate) "Estimates change with volume, noise control and use."
                    else "Time estimates need at least 30 minutes of use and two drops totalling 10 percentage points.")
                Action("Clear history") { prefs.edit { remove("samples") } }
            }
        }
    }
}

@Composable
private fun BatteryChart(points: List<BatterySample>, side: Int) {
    val levels = points.map { abs(it.levels[side]) }
    val known = levels.filter { it > 0 }
    val summary = "${batteryParts[side]} reported ${known.first()}% at the start and ${known.last()}% at the end."
    val accent = Accent
    val grid = AccentSurface
    Canvas(Modifier.fillMaxWidth().height(50.dp).semantics { contentDescription = summary }) {
        val pad = 3.dp.toPx()
        val width = size.width - 2 * pad
        val height = size.height - 2 * pad
        for (fraction in listOf(0f, .5f, 1f)) {
            val y = pad + height * fraction
            drawLine(grid, Offset(pad, y), Offset(pad + width, y), 1.dp.toPx())
        }
        var prior: Offset? = null
        for ((index, level) in levels.withIndex()) {
            if (level == 0) { prior = null; continue }
            val current = Offset(pad + width * index / points.lastIndex, pad + height * (100 - level) / 100)
            prior?.let {
                if (points[index - 1].session == points[index].session)
                    drawLine(accent, it, current, 2.dp.toPx(), StrokeCap.Round)
            }
            drawCircle(accent, if (index == levels.lastIndex) pad else 1.5.dp.toPx(), current)
            prior = current
        }
    }
}
