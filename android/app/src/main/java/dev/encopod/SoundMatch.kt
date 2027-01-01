package dev.encopod

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun SoundMatchPanel() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val prefs=context.listeningPrefs
    var compatibility by remember { mutableStateOf(prefs.getBoolean("compatEq",false)) }
    DisposableEffect(prefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key==null || key=="compatEq") compatibility=prefs.getBoolean("compatEq",false)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    Panel {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(enabled=!compatibility,role = Role.Button) { open = true }
            .heightIn(min = 56.dp).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.background(AccentSurface, RoundedCornerShape(14.dp)).padding(10.dp)) {
                Glyph(1, Accent)
            }
            Column(Modifier.weight(1f)) {
                Label("Sound Match")
                Text(if (compatibility) "Turn off Compatibility EQ for Sound Match" else "Find your mix in three comparisons", color = Muted,
                    style = MaterialTheme.typography.bodySmall)
            }
            Glyph(8, Muted, 18)
        }
        HorizontalDivider(color = RuleColor)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) { context.settings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mono audio & balance", style = MaterialTheme.typography.titleSmall)
                Text("Open Android accessibility settings", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            Glyph(8, Muted, 18)
        }
    }
    if (open && !compatibility) SoundMatchDialog(
        canCompare = { context.canCompare() },
        syncPreview = { ListeningSession.refresh(context) },
        useMix = { context.applyPhoneCurve("My sound", PhoneCurve.frequencies, it) },
        close = { open = false }
    )
}

private fun Context.canCompare(): Boolean = runCatching {
    val address = ListeningSession.address
    address != null && selected == address && BudsLink.status.value.audio &&
        mediaManager.mode == AudioManager.MODE_NORMAL && mediaManager.isMusicActive &&
        mediaManager.selectedMediaOutput(address) != null
}.getOrDefault(false)

@Composable
internal fun SoundMatchDialog(
    canCompare: () -> Boolean,
    syncPreview: () -> Unit,
    useMix: (List<Int>) -> Boolean,
    close: () -> Unit
) {
    val token = remember { Any() }
    val state by controlStatus()
    val verified by ListeningSession.verifiedGains.collectAsStateWithLifecycle()
    val status by ListeningSession.eqMessage.collectAsStateWithLifecycle()
    var round by remember { mutableStateOf(SoundMatchRound()) }
    var side by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val sample = side?.let { if (round.complete) round.result else round.sample(it) }
    val previewing = sample != null && SoundMatchPreview.gains == sample && SoundMatchPreview.owns(token)
    val active = previewing && sample == verified && state.audio
    val name = if (side == 0) "A" else "B"
    val title = if (round.complete) "Your match" else "Mix ${round.index + 1} of 3"

    fun restore() {
        if (SoundMatchPreview.release(token)) syncPreview()
        side = null
        error = null
    }
    fun cancel() {
        restore()
        close()
    }
    LifecycleResumeEffect(token) {
        onPauseOrDispose { cancel() }
    }
    LaunchedEffect(state.audio) {
        if (!state.audio) {
            restore()
            round = SoundMatchRound()
        }
    }
    LaunchedEffect(active, side) {
        val current = side
        if (active && current != null && !round.complete) round = round.confirm(current, verified)
    }
    fun preview(which: Int) {
        if (!canCompare()) {
            restore()
            error = "Play music through this device, then try again."
            return
        }
        val bands = if (round.complete) round.result else round.sample(which)
        if (SoundMatchPreview.start(token, bands)) {
            side = which
            error = null
            syncPreview()
        } else error = "Finish the other preview first."
    }
    fun stillPlaying(): Boolean {
        if (active && canCompare() && ListeningSession.verifiedGains.value == sample &&
            SoundMatchPreview.gains == sample && SoundMatchPreview.owns(token)) return true
        restore()
        error = "Playback changed. Preview again to continue."
        return false
    }
    fun pick(choice: Int?) {
        if (!round.ready || !stillPlaying()) return
        restore()
        round = round.choose(choice)
    }
    fun keep() {
        if (!round.complete || !stillPlaying()) return
        // Applying a profile already refreshes the engine. Avoid briefly re-enabling
        // the old curve, or closing and re-opening the audio effect between them.
        SoundMatchPreview.release(token)
        side = null
        if (useMix(round.result)) {
            close()
        } else {
            syncPreview()
            error = "Couldn’t apply this mix. Preview it and try again."
        }
    }

    AlertDialog(onDismissRequest = ::cancel, title = { Text("Sound Match") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                })
                if (round.complete) {
                    EqualizerCurve(round.result, null)
                    Note(if (round.result.all { it == 0 }) "Your choices add up to a flat curve."
                        else "Your three choices make this ten-band curve.")
                    Note("Keeping this turns on phone EQ and updates your current profile. Use Undo in the equalizer to restore the previous curve.")
                    FilledTonalButton({ preview(0) }, enabled = state.audio,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Preview my mix")
                    }
                } else {
                    Note("Play familiar music at a comfortable volume. Preview both mixes and keep the one you prefer.")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("A", "B").forEachIndexed { i, label ->
                            val playing = side == i && active
                            Button({ preview(i) }, enabled = state.audio,
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                                    .semantics { selected = playing },
                                contentPadding = PaddingValues(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (playing) Accent else AccentSurface,
                                    contentColor = if (playing) OnAccent else Ink)) {
                                Text("Preview $label", textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                Text(when {
                    !state.audio -> "Connect a Bluetooth audio device for media to start."
                    error != null -> error.orEmpty()
                    active -> if (round.complete) "Previewing your mix on this phone." else
                        "Previewing $name. " + if (round.ready) "Pick this one or switch back." else "Try the other mix."
                    side != null && !previewing -> "Preview stopped. Check the media output and try again."
                    previewing -> status ?: "Checking phone EQ…"
                    else -> "Cancel restores your phone EQ. Some players bypass Android effects."
                }, color = Muted, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (!round.complete && round.ready) {
                    TextButton({ pick(null) }, enabled = active, modifier = Modifier.fillMaxWidth()) {
                        Text("No preference")
                    }
                }
                if (previewing) {
                    TextButton(::restore, Modifier.fillMaxWidth()) { Text("Stop preview") }
                }
            }
        }, confirmButton = {
            if (round.complete) {
                Button(::keep, enabled = active) { Text("Use my mix") }
            } else {
                Button({ pick(side) }, enabled = round.ready && active) {
                    Text(if (round.ready && active) "Choose $name" else "Choose mix")
                }
            }
        }, dismissButton = { TextButton(::cancel) { Text("Cancel") } })
}
