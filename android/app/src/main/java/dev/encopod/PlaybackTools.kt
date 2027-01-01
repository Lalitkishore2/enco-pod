package dev.encopod

import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal const val DURATION = "sleepDuration"

@Composable
internal fun PauseOnDisconnect() {
    val prefs = LocalContext.current.listeningPrefs
    var pause by remember { mutableStateOf(prefs.getBoolean(PAUSE_ON_DROP, false)) }
    Toggle("Pause on disconnect", pause) {
        pause = it
        prefs.edit { putBoolean(PAUSE_ON_DROP, it) }
        PlaybackSession.current?.updateOptions()
    }
}

@Composable
internal fun PlaybackTools() {
    val context = LocalContext.current
    val prefs = context.listeningPrefs
    val playback by PlaybackSession.state.collectAsStateWithLifecycle()
    var duration by remember { mutableIntStateOf(prefs.getInt(DURATION, 30).coerceIn(5, 180)) }
    var dock by remember { mutableStateOf(prefs.getBoolean(PAUSE_ON_DOCK, false)) }
    var interval by remember { mutableIntStateOf(prefs.getInt(BREAK_MINUTES, 0).takeIf { it in breakChoices } ?: 0) }
    var alerts by remember { mutableStateOf(context.breakAlertsEnabled()) }
    LifecycleResumeEffect(Unit) {
        alerts = context.breakAlertsEnabled()
        onPauseOrDispose {}
    }

    fun chooseBreak(minutes: Int) {
        interval = minutes
        prefs.edit { putInt(BREAK_MINUTES, minutes) }
        PlaybackSession.current?.updateOptions()
    }

    Panel {
        Label("Media sleep timer")
        if (playback.deadline != 0L) {
            Countdown(playback)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ PlaybackSession.current?.extend() },
                    enabled = playback.deadline - playback.started <= 170 * MINUTE_MS,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("+10 min") }
                Button({ PlaybackSession.current?.cancel() }, Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ClockFace(duration / 180f)
                Column {
                    Text("$duration min", style = MaterialTheme.typography.headlineLarge)
                    Text("Until pause", style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
            ToneSlider(value = duration.toFloat(), valueRange = 5f..180f, steps = 34,
                onValueChange = { duration = (it / 5).roundToInt() * 5 },
                onValueChangeFinished = { prefs.edit { putInt(DURATION, duration) } },
                modifier = Modifier.semantics {
                    contentDescription = "Sleep timer duration"
                    stateDescription = "$duration minutes"
                })
            Minutes(listOf(15, 30, 45, 60), duration) {
                duration = it
                prefs.edit { putInt(DURATION, it) }
            }
            Button({ PlaybackSession.current?.start(duration) },
                enabled = playback.connected, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                Text("Start sleep timer")
            }
        }
        playback.message?.let {
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = Accent, style = MaterialTheme.typography.bodyMedium)
        }
        Note(when {
            !playback.connected -> "Connect your earbuds for media to start. Your duration is saved on this phone."
            else -> "Requests a pause from your player while media plays on these buds. Disconnecting cancels the timer. Background sounds have a separate timer."
        })
    }

    Section("Automatic pause")
    Panel {
        val linked by controlStatus()
        if (!linked.generic) {
        Toggle("Pause when one bud charges", dock) {
            dock=it
            prefs.edit { putBoolean(PAUSE_ON_DOCK,it) }
            PlaybackSession.current?.updateOptions()
        }
        Note("Uses the case charging signal while media plays. If the case has no charge or the buds send no update, playback continues.")
        HorizontalDivider(color=RuleColor)
        }

        PauseOnDisconnect()
        Note("If audio keeps playing after your buds disconnect, ask Android to pause it. Some players ignore pause requests.")
    }
    Section("Listening time")
    Panel {
        Toggle("Listening breaks", interval != 0) { chooseBreak(if (it) 60 else 0) }
        if (interval != 0) {
            Minutes(breakChoices, interval, ::chooseBreak)
            if (!alerts) {
                Note("Allow notifications and turn on Earbud reminders to receive break alerts.")
                Action("Notification settings") {
                    if (!context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))) {
                        context.settings(Settings.ACTION_SETTINGS)
                    }
                }
            } else if (playback.connected) {
                Note("About ${playback.listening / MINUTE_MS} of $interval minutes played in this session.")
                LinearProgressIndicator(progress = { (playback.listening / (interval * MINUTE_MS).toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth())
            } else Note("The count starts when music plays on your earbuds.")
        } else Note("Get a reminder after a set amount of playback on this phone. The count restarts on disconnect.")
    }
    WeekSummary()
}

@Composable
private fun Countdown(state: PlaybackState) {
    val remaining by produceState((state.deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0), state.deadline) {
        while (true) {
            value = (state.deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            if (value == 0L) break
            delay(1_000)
        }
    }
    val seconds = (remaining + 999) / 1_000
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ClockFace(remaining / (state.deadline - state.started).coerceAtLeast(1L).toFloat())
        Column {
            Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
                Modifier.clearAndSetSemantics { contentDescription = "${seconds / 60} minutes and ${seconds % 60} seconds remaining" },
                style = MaterialTheme.typography.headlineLarge)
            Text("Remaining", style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
}

@Composable
private fun ClockFace(fraction: Float) {
    val ink = Muted
    val accent = Accent
    val track = AccentSurface
    Canvas(Modifier.size(62.dp)) {
        val pad = 3.dp.toPx()
        val width = size.minDimension - 2 * pad
        val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(track, width / 2, style = stroke)
        drawArc(accent, -90f, 360 * fraction.coerceIn(0f, 1f), false,
            Offset(pad, pad), Size(width, width), style = stroke)
        repeat(12) { mark ->
            rotate(mark * 30f) {
                drawLine(ink, Offset(center.x, 10.dp.toPx()), Offset(center.x, 12.dp.toPx()),
                    1.5.dp.toPx(), StrokeCap.Round)
            }
        }
        drawLine(ink, center, Offset(center.x, 18.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        drawLine(ink, center, center + Offset(9.dp.toPx(), 4.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Minutes(options: List<Int>, selected: Int, choose: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { minutes ->
            FilterChip(selected == minutes, { choose(minutes) },
                label = { Text("$minutes min", style = MaterialTheme.typography.labelMedium) }, shape = CircleShape)
        }
    }
}
