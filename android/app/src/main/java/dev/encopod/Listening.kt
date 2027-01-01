package dev.encopod

import androidx.core.content.edit
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ListeningControls() {
    val context = LocalContext.current
    val prefs = context.listeningPrefs
    fun save(key: String, value: Boolean) {
        prefs.edit { putBoolean(key, value) }
        ListeningSession.refresh(context)
    }
    Section("Phone audio")
    Panel { PhoneEqualizer() }
    SoundMatchPanel()
    Section("Playback")
    Panel {
        var limit by remember { mutableStateOf(prefs.getBoolean("limit", false)) }
        var percent by remember { mutableIntStateOf(prefs.getInt("percent", 70)) }
        val status by ListeningSession.limitMessage.collectAsState()
        ListeningSwitch("Media volume ceiling", limit) { limit = it; save("limit", it) }
        ListeningText("Checks Android’s media level on the selected Bluetooth device. Brief peaks are possible. This does not measure sound pressure.")
        if (limit) {
            Text("Maximum  $percent%", style = MaterialTheme.typography.titleMedium)
            ToneSlider(
                value = percent.toFloat(), onValueChange = { percent = it.roundToInt() },
                onValueChangeFinished = {
                    prefs.edit { putInt("percent", percent) }
                    ListeningSession.refresh(context)
                },
                valueRange = 10f..100f, steps = 17,
                modifier = Modifier.semantics { contentDescription = "Maximum media volume" }
            )
            ListeningText(status ?: "Saved for the next Bluetooth media connection.")
        }
    }
}

@Composable internal fun AssistControls(address: String?, connected: Boolean) {
    val privateOutput = selectedOutput(if (connected) address else null, privateAudio = true)
    Section("Phone microphone")
    Panel { MicrophoneTools(address?.takeIf { privateOutput != null }) }
    if (BuildConfig.BUILD_TYPE == "store") {
        Section("Notifications")
        Panel { AnnouncementsPanel() }
    }
    FitGuide()
}

@Composable
private fun ListeningSwitch(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    change: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun ListeningText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun EqualizerCurve(values: List<Int>, selected: Int?) {
    val colors = MaterialTheme.colorScheme
    val line = colors.primary
    Canvas(
        Modifier.fillMaxWidth().height(98.dp).background(line.copy(alpha = 0.085f), RoundedCornerShape(21.dp))
            .padding(4.dp).background(colors.surface, RoundedCornerShape(17.dp)).padding(12.dp)
    ) {
        val dx = size.width / (values.size - 1)
        val cy = size.height / 2f
        val points = values.mapIndexed { i, v -> Offset(i * dx, cy - v * size.height / 14f) }
        drawLine(line.copy(alpha = .2f), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1.dp.toPx())
        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.zipWithNext().forEach { (a, b) ->
                cubicTo(a.x + dx * .45f, a.y, b.x - dx * .45f, b.y, b.x, b.y)
            }
        }
        drawPath(path, line, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
        points.forEachIndexed { i, p ->
            if (i == selected) drawCircle(line.copy(alpha = .18f), 10.dp.toPx(), p)
            drawCircle(line, if (i == selected) 5.dp.toPx() else 3.dp.toPx(), p)
        }
    }
}

@Composable
private fun MicrophoneTools(address: String?) {
    val context = LocalContext.current
    val prefs = context.listeningPrefs
    val current by ListeningSession.mic.collectAsState()
    val message by ListeningSession.micMessage.collectAsState()
    val link by controlStatus()
    var pending by rememberSaveable { mutableStateOf<MicMode?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        val mode = pending
        pending = null
        if (allowed && mode != null && address != null) ListeningService.start(context, mode, address)
        else ListeningSession.micMessage.value = "Connect the buds and allow the phone microphone to start."
    }
    fun start(mode: MicMode) {
        if (address == null) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            ListeningService.start(context, mode, address)
        } else {
            pending = mode
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    fun stop() { Intent(context, ListeningService::class.java).let { context.stopService(it) } }
    val muted = current == null && address == null
    if (muted) ListeningText("Select Bluetooth headphones for media. Microphone tools stay off on speakers and when Android can’t confirm a headphone output.")
    ListeningText("When you start a mode, the phone microphone stays active in the background and while locked. Audio is processed locally. No recordings are saved. Switch the mode off here or tap Stop in its notification.")
    message?.let {
        ListeningText(it)
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null))) }
                    .onFailure { Toast.makeText(context, "Open Enco Pod app permissions.", Toast.LENGTH_SHORT).show() }
            }) { Text("Open app permissions") }
        }
    }
    ListeningSwitch("Live Listen", current == MicMode.LISTEN,
        enabled = !muted && (current == null || current == MicMode.LISTEN)
    ) { if (it) start(MicMode.LISTEN) else stop() }
    ListeningText("Hear the phone microphone through the buds. Start with low volume. Bluetooth adds a delay.")
    if (current == MicMode.LISTEN) {
        var gain by remember { mutableIntStateOf(prefs.getInt("gain", 50)) }
        Text("Mic level   $gain%", style = MaterialTheme.typography.titleMedium)
        ToneSlider(value = gain.toFloat(), onValueChange = {
            gain = it.roundToInt()
            prefs.edit { putInt("gain", gain) }
        }, valueRange = 10f..150f, steps = 27,
            modifier = Modifier.semantics { contentDescription = "Live Listen microphone level" })
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    ListeningSwitch("Conversation dip", current == MicMode.CONVERSATION,
        enabled = !muted && (current == null || current == MicMode.CONVERSATION)
    ) { if (it) start(MicMode.CONVERSATION) else stop() }
    ListeningText("Lowers music when the phone hears speech, then restores it after a pause. Nearby voices and music can trigger it.")
    if (link.generic) return
    var transparency by remember { mutableStateOf(prefs.getBoolean("transparent", false)) }
    ListeningSwitch("Also use transparency", transparency,
        enabled = current != MicMode.CONVERSATION && link.buds.noise != null) {
        transparency = it
        prefs.edit { putBoolean("transparent", it) }
    }
    ListeningText("Only when the buds report a supported noise mode.")
    HorizontalDivider(color = Ice)
    ListeningSwitch("Adaptive noise control",current == MicMode.ADAPTIVE,
        enabled = current == MicMode.ADAPTIVE || (!muted && current == null && link.buds.noise in listOf(0,2))) {
        if (it) start(MicMode.ADAPTIVE) else stop()
    }
    ListeningText("Start in Off or Transparency in a quiet place. The phone mic learns a baseline, requests ANC after four louder seconds, then returns after twelve quieter seconds. A pocket or wind can affect it.")
    if (current == MicMode.ADAPTIVE) {
        val label by ListeningSession.adaptiveLabel.collectAsState()
        ListeningText(label)
    }
}

@Composable
internal fun AnnouncementsPanel() {
    val context = LocalContext.current
    val prefs = context.listeningPrefs
    var enabled by remember { mutableStateOf(prefs.getBoolean("say", false)) }
    val access by ListeningSession.access.collectAsState()
    val message by ListeningSession.ttsMessage.collectAsState()
    var picker by rememberSaveable { mutableStateOf(false) }
    var apps by remember { mutableStateOf(prefs.getStringSet("apps", null).orEmpty().toSet()) }
    ListeningSwitch("Announce app names", enabled) {
        enabled = it
        prefs.edit { putBoolean("say", it) }
        ListeningSession.refresh(context)
    }
    ListeningText("Speaks only the app name on a verified headphone output using an offline voice. Skips the lock screen, quiet modes, calls and mic sessions.")
    if (!enabled) return
    if (!access) {
        ListeningText("Android grants notification access across apps. Enco Pod ignores message text and filters by your choices.")
        Button(onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                .onFailure {
                    Toast.makeText(context, "Open notification access in Android settings.", Toast.LENGTH_LONG).show()
                }
        }) { Text("Open notification access") }
    }
    OutlinedButton(onClick = { picker = true }) {
        Text(if (apps.isEmpty()) "Choose apps" else "Selected apps  ·  ${apps.size}")
    }
    if (picker) AppPicker(context, apps, onClose = { picker = false }) {
        apps = it
        prefs.edit { putStringSet("apps", it) }
        ListeningSession.stopSpeech?.invoke()
        picker = false
    }
    message?.let { ListeningText(it) }
}

@Composable
private fun AppPicker(context: Context, initial: Set<String>, onClose: () -> Unit, save: (Set<String>) -> Unit) {
    var picked by remember { mutableStateOf(initial) }
    var query by rememberSaveable { mutableStateOf("") }
    val choices by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            runCatching {
                pm.queryIntentActivities(intent, 0)
                    .filter { it.activityInfo.packageName != context.packageName }
                    .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                    .distinctBy { it.first }.sortedBy { it.second.lowercase() }
            }.getOrDefault(emptyList())
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Choose apps") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Search apps") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                val filtered = choices?.filter { it.second.contains(query, ignoreCase = true) }
                when {
                    filtered == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    filtered.isEmpty() -> ListeningText("No matching apps")
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 310.dp)) {
                        items(filtered, key = { it.first }) { (pkg, label) ->
                            val checked = pkg in picked
                            Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) {
                                picked = if (it) picked + pkg else picked - pkg
                            }.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked, onCheckedChange = null)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(label)
                                    Text(pkg, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { save(picked) }) { Text("Save  ·  ${picked.size}") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}
