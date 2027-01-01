package dev.encopod

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** A reversible audition on Android. No hardware write and no saved curve until the user taps Apply. */
@Composable internal fun CurveMonitor(
    eq: CustomEq, dragging: Boolean, token: Any, connected: Boolean, applied: Boolean, onStop: () -> Unit
) {
    val context = LocalContext.current
    val status by ListeningSession.eqMessage.collectAsStateWithLifecycle()
    val bands = remember(eq) { PhoneCurve.fromBands("Preview",eq.frequencies,eq.gains)?.gains }
    var listening by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun stop() {
        if (SoundMatchPreview.release(token)) ListeningSession.refresh(context)
        listening=false
        problem=null
    }
    LifecycleResumeEffect(token) {
        onPauseOrDispose { stop() }
    }
    // Changing the curve never writes it while a slider is moving.
    LaunchedEffect(listening, dragging, bands, connected, SoundMatchPreview.gains) {
        if (listening && (!connected || SoundMatchPreview.gains==null)) {
            stop()
        } else if (listening && !dragging && bands!=null && SoundMatchPreview.gains!=bands) {
            if (SoundMatchPreview.start(token,bands)) ListeningSession.refresh(context)
        }
    }
    if (connected || applied || listening) {
        Panel {
            if (connected) {
                Toggle("Preview on phone",listening) { on ->
                    if (!on) stop()
                    else if (bands!=null && SoundMatchPreview.start(token,bands)) {
                        onStop()
                        listening=true
                        problem=null
                        ListeningSession.refresh(context)
                    } else problem="Finish the other preview first."
                }
            }
            val label = when {
                problem != null -> problem!!
                listening && dragging -> "Release to hear the adjustment."
                applied && !connected -> "Saved for your next Bluetooth media connection."
                listening || applied -> (status ?: "Waiting for your media output.") +
                    if (listening) " Closing the editor ends the preview." else ""
                else -> "Turn this on to hear edits in compatible players. Otherwise edits stay in your draft."
            }
            Text(label,Modifier.semantics { liveRegion=LiveRegionMode.Polite },
                style=MaterialTheme.typography.bodyMedium,color=Muted)
            if (connected && (listening || applied)) {
                if (eq.gains.distinct().size==1) Note("All bands are equal. Raise bass and lower treble to hear a difference.")
                TextButton(onClick={ ListeningSession.reapply(context) }) { Text("Reapply EQ") }
            }
        }
    }
}
