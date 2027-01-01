package dev.encopod

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackgroundSounds(address: String?, connected: Boolean) {
    val context = LocalContext.current
    val headphones = selectedOutput(if (connected) address else null, privateAudio = true) != null
    val state by BackgroundSoundService.state.collectAsState()
    var settings by remember { mutableStateOf(BackgroundSoundService.settings(context)) }
    fun update(next: SoundOptions, save: Boolean = true) {
        settings = next
        BackgroundSoundService.update(context, next, save)
    }
    Section("Background sounds")
    Panel {
        Label(if (state.active) "Playing  ·  ${settings.scene.label}" else settings.scene.label)
        NoisePreview(settings.scene, state.active)
        FlowRow(Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SoundScene.values().forEach { scene ->
                FilterChip(selected = settings.scene == scene, shape = CircleShape,
                    onClick = { update(settings.copy(scene = scene)) }, label = { Text(scene.label) })
            }
        }
        Label("Sound level  ·  ${settings.level}%")
        ToneSlider(value = settings.level.toFloat(), valueRange = 0f..100f,
            onValueChange = { update(settings.copy(level = it.roundToInt()), save = false) },
            onValueChangeFinished = { update(settings) },
            modifier = Modifier.semantics { contentDescription = "Background sound level" })
        Toggle("Quieter during media", settings.duck) { update(settings.copy(duck = it)) }
        Label("Sleep timer")
        FlowRow(Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SoundOptions.timers.forEach { minutes ->
                FilterChip(selected = settings.minutes == minutes, shape = CircleShape,
                    onClick = { update(settings.copy(minutes = minutes)) },
                    label = { Text(if (minutes == 0) "Off" else "$minutes min") })
            }
        }
        if (state.active && state.deadline != Long.MAX_VALUE) {
            val seconds by produceState(0L, state.deadline) {
                while (true) {
                    value = ((state.deadline - SystemClock.elapsedRealtime() + 999L) / 1000L).coerceAtLeast(0)
                    if (value == 0L) break
                    delay(1000)
                }
            }
            Note("Stops in ${seconds / 60}m ${seconds % 60}s · Fades over the last 15 seconds.")
        } else if (!state.active) {
            Note(if (headphones) "Generated on this phone. Mixes with music without changing your media volume."
                else "Select Bluetooth headphones for media. Background sounds require a verified headphone output.")
        }
        state.message?.let { Note(it) }
        Button(
            onClick = {
                if (state.active) BackgroundSoundService.fadeOut()
                else if (connected && address != null) BackgroundSoundService.play(context, address)
            },
            enabled = state.active || headphones,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) { Text(if (state.active) "Stop sounds" else "Play ${settings.scene.label.lowercase()}") }
    }
}

@Composable
private fun NoisePreview(scene: SoundScene, active: Boolean) {
    // Display an actual sample of this noise profile, independent of the microphone.
    val peaks = remember(scene) {
        val frame = ShortArray(960)
        val noise = BackgroundNoise(6131)
        repeat(5) { noise.render(frame, scene, .95f) }
        List(60) { index ->
            (0..7).sumOf { n -> abs(frame[index * 16 + 2 * n].toInt()) } / 8f
        }
    }
    val accent = Accent
    Canvas(
        Modifier.fillMaxWidth().height(66.dp)
            .background(Accent.copy(alpha = .10f), RoundedCornerShape(21.dp))
            .padding(4.dp).background(Ice, RoundedCornerShape(17.dp)).padding(12.dp)
    ) {
        val stride = size.width / peaks.size
        val cy = size.height / 2
        for ((i, peak) in peaks.withIndex()) {
            val x = (i + .5f) * stride
            val half = cy * (peak / 1380f).coerceIn(.09f, 1f)
            drawLine(accent.copy(alpha = if (active) 1f else .63f), Offset(x, cy - half), Offset(x, cy + half),
                strokeWidth = stride * .55f, cap = StrokeCap.Round)
        }
    }
}
