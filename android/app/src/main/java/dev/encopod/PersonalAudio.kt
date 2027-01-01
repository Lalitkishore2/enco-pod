package dev.encopod

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlinx.coroutines.*
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
internal fun SoundTabs(tab: Int, select: (Int) -> Unit) {
    val labels = listOf("Tuning","Assist","Ambience","Timers")
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth.value < 302f * fontScale) 2 else 4
        Column(Modifier.fillMaxWidth().glass(if (columns == 4) 32 else 24).padding(4.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            labels.indices.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                    group.forEach { i ->
                        Text(labels[i],Modifier.weight(if (i == 2 && columns == 4) 1.38f else 1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (i == tab) Accent else androidx.compose.ui.graphics.Color.Transparent)
                            .selectable(i==tab,role=Role.Tab) { select(i) }.heightIn(min=48.dp)
                            .padding(horizontal=3.dp,vertical=14.dp),color=if(i==tab) OnAccent else Muted,
                            textAlign=TextAlign.Center,style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SoundTools(address: String?, state: Status, openEditor: ((CustomEq?) -> Unit)? = null,
    section: Int? = null, openEq: (() -> Unit)? = null) {
    var localTab by rememberSaveable { mutableIntStateOf(0) }
    if (section == null) SoundTabs(localTab) { localTab=it }
    when (section ?: localTab) {
        0 -> {
            if (openEq != null && state.audio && state.buds.eq != null) {
                Section("Earbud sound")
                Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp))) {
                    EarbudEqRow(state.buds,openEq)
                    if (openEditor != null) {
                        HorizontalDivider(Modifier.padding(horizontal=16.dp),color=Muted.copy(alpha=.15f))
                        Box(Modifier.padding(horizontal=16.dp,vertical=6.dp)) { StudioShortcut { openEditor(null) } }
                    }
                }
            } else DeviceEq(state.buds,openEditor=openEditor)
            ListeningControls()
            PersonalLevel()
            SpatialStatus(state.audio,address)
        }
        1 -> AssistControls(address,state.audio)
        2 -> BackgroundSounds(address,state.audio)
        3 -> PlaybackTools()
    }
}

@Composable private fun SpatialStatus(connected: Boolean,address: String?) {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    Panel {
        Label("Android spatial audio")
        var result by remember { mutableStateOf("Choose this media output in Android to check spatial audio.") }
        LaunchedEffect(connected,address) {
            while (isActive && connected) {
                result = runCatching {
                    if (context.mediaManager.selectedMediaOutput(address) == null) "Select this device as the media output."
                    else {
                        val engine = context.mediaManager.spatializer
                        when {
                            !engine.isAvailable -> "Android reports no spatializer for this route."
                            !engine.isEnabled -> "Available on this route. Check your phone’s sound settings to enable it."
                            else -> "Android spatial audio is enabled for this route. Playback also depends on the app and content."
                        }
                    }
                }.getOrDefault("Android couldn’t check spatial audio.")
                delay(4000)
            }
        }
        Note(if (connected) result else "Connect a Bluetooth audio device to check spatial audio support.")
        Action("Open sound settings") { context.settings(Settings.ACTION_SOUND_SETTINGS) }
    }
}

internal object PersonalPolicy {
    fun period(hour: Int) = when(hour) {
        in 6..11 -> "Morning"
        in 12..17 -> "Afternoon"
        in 18..21 -> "Evening"
        else -> "Night"
    }
    fun parse(history: String?) = history.orEmpty().split(",").mapNotNull { it.toIntOrNull()?.takeIf { v -> v in 1..100 } }.takeLast(9)
    fun target(history: List<Int>, current: Int, max: Int): Int? {
        if (history.size < 3 || max <= 0 || current !in 1..max) return null
        val median = history.sorted()[(history.size - 1) / 2]
        return ((max * median + 50) / 100).coerceIn(1,max).takeIf { it < current }
    }
    fun trim(balance: Int, boost: Int): Pair<Float,Float> {
        val base = -boost.coerceIn(0,6).toFloat()
        val b = balance.coerceIn(-12,12).toFloat()
        return (base - maxOf(0f,b)) to (base + minOf(0f,b))
    }
}

private fun currentPeriod() = PersonalPolicy.period(LocalTime.now().hour)

internal fun CoroutineScope.learnVolume(context: Context, address: String) = launch {
    val prefs = context.listeningPrefs
    val manager = context.mediaManager
    val stream = AudioManager.STREAM_MUSIC
    var mayAdjust = prefs.getBoolean("personal",false)
    var last = -1
    var stable = 0
    var recorded = false
    while (isActive) {
        delay(5000)
        if (!prefs.getBoolean("personal",false)) {
            mayAdjust=false
            stable=0
            continue
        }
        if (manager.selectedMediaOutput(address) == null || manager.mode != AudioManager.MODE_NORMAL ||
            manager.isVolumeFixed || ListeningSession.mic.value != null) {
            stable=0
            continue
        }
        val period = currentPeriod()
        val history = PersonalPolicy.parse(prefs.getString(period,null))
        val max = manager.getStreamMaxVolume(stream)
        val now = manager.getStreamVolume(stream)
        if (mayAdjust) {
            mayAdjust = false
            val desired = PersonalPolicy.target(history,now,max)
            if (desired != null) {
                runCatching { manager.setStreamVolume(stream, minOf(desired,context.volumeLimit()),0) }
                continue
            }
        }
        if (recorded || !manager.isMusicActive || now < 1 || max < 1) {
            stable=0
            continue
        }
        stable = if (last == now) stable + 1 else 1
        last = now
        // One stable level per session avoids weighting a single long album
        // more heavily than a week of commutes.
        if (stable >= 12) {
            val sample = (now*100f/max).roundToInt().coerceIn(1,100)
            prefs.edit { putString(period,(history+sample).takeLast(9).joinToString(",")) }
            recorded = true
        }
    }
}

@Composable private fun PersonalLevel() {
    val prefs = LocalContext.current.listeningPrefs
    var enabled by remember { mutableStateOf(prefs.getBoolean("personal",false)) }
    var revision by remember { mutableIntStateOf(0) }
    Panel {
        Toggle("Personalized volume",enabled) {
            enabled = it
            prefs.edit { putBoolean("personal",it) }
        }
        Note("Learns a steady media level after one minute of playback. After three sessions in the same part of the day, it can lower the volume on reconnect. It never turns it up.")
        if (enabled) {
            LaunchedEffect(Unit) { while (isActive) { delay(10000); revision++ } }
            listOf("Morning","Afternoon","Evening","Night").forEach { period ->
                val samples = remember(revision) { PersonalPolicy.parse(prefs.getString(period,null)) }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Note(period)
                    Note(if (samples.size < 3) samples.size.toString()+" of 3 sessions"
                        else samples.sorted()[(samples.size-1)/2].toString()+"% typical")
                }
            }
        }
        TextButton(onClick={
            prefs.edit { remove("Morning"); remove("Afternoon"); remove("Evening"); remove("Night") }
            revision++
        }) { Text("Reset learned levels") }
    }
}

@Composable internal fun Balance() {
    val context = LocalContext.current
    val prefs = context.listeningPrefs
    var balance by remember { mutableIntStateOf(prefs.getInt("balance",0)) }
    fun set() {
        prefs.edit { putInt("balance",balance) }
        ListeningSession.refresh(context)
    }
    HorizontalDivider(color=Ice)
    Label("Left / right balance")
    Note(when {
        balance == 0 -> "Centered"
        balance > 0 -> "Left channel reduced by $balance dB"
        else -> "Right channel reduced by " + (-balance) + " dB"
    })
    ToneSlider(balance.toFloat(),{balance = it.roundToInt()},onValueChangeFinished={set()},valueRange=-12f..12f,
        steps=23,modifier=Modifier.semantics { contentDescription="Left and right audio balance" })
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        Note("Left")
        TextButton({balance=0;set()}) { Text("Center") }
        Note("Right")
    }
}
