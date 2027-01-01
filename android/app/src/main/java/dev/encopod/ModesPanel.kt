package dev.encopod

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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun ListeningModes(state: Status) {
    val buds = state.buds
    if (buds.noise == null && buds.game == null && buds.eq == null) return
    val prefs = LocalContext.current.prefs
    val progress by ModeRunner.progress.collectAsStateWithLifecycle()
    val scenes = remember {
        mutableStateListOf<ListeningMode>().apply {
            ListeningMode.defaults.forEachIndexed { index, fallback ->
                add(ListeningMode.decode(prefs.getString("scene.$index", null), fallback))
            }
        }
    }
    var editMenu by remember { mutableStateOf(false) }
    var editing by remember { mutableIntStateOf(-1) }
    val ready = !state.awaiting && !progress.running && !state.ringing && state.audio && !state.connecting
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Listening modes", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Box {
                TextButton(onClick = { editMenu = true }) { Text("Edit") }
                DropdownMenu(expanded = editMenu, onDismissRequest = { editMenu = false }) {
                    scenes.forEachIndexed { index, mode ->
                        DropdownMenuItem(text = { Text(mode.name) }, onClick = {
                            editing = index
                            editMenu = false
                        })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            scenes.forEach { mode ->
                val enabled = ready && mode.supported(buds)
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (enabled) AccentSurface else Ice)
                        .clickable(enabled = enabled, role = Role.Button) { ModeRunner.start(mode) }
                        .heightIn(min = 50.dp).padding(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(mode.name, style = MaterialTheme.typography.labelMedium, color = if (enabled) Accent else Muted,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (mode.minutes > 0) Text("${mode.minutes} min", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (progress.label.isNotEmpty()) Note(progress.label)
        if (progress.timed) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button({ ModeRunner.finish(true) }, Modifier.weight(1f)) { Text("Return now") }
                TextButton({ ModeRunner.finish(false) }, Modifier.weight(1f)) { Text("Keep settings") }
            }
        } else if (buds.noise != null && buds.noise != 2 && !progress.running) {
            OutlinedButton(
                onClick = { ModeRunner.conversation() },
                enabled = ready, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text("Transparency for 1 minute") }
        }
    }
    if (editing in scenes.indices) {
        val index = editing
        ModeEditor(scenes[index], buds, onDismiss = { editing = -1 }) { mode ->
            scenes[index] = mode
            prefs.edit { putString("scene.$index", mode.encode()) }
            editing = -1
        }
    }
}

@Composable
private fun ModeEditor(
    original: ListeningMode, buds: BudsState, onDismiss: () -> Unit, save: (ListeningMode) -> Unit
) {
    var draft by remember(original) { mutableStateOf(original) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit listening mode") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = draft.name, singleLine = true,
                    onValueChange = { if (it.length <= 20) draft = draft.copy(name = it) },
                    label = { Text("Name") }
                )
                if (buds.noise != null) ModeOption("Noise", modes.withIndex().associate { it.index to it.value },
                    draft.noise) { draft = draft.copy(noise = it) }
                if (ListeningMode.reading(buds, "eq") != null) ModeOption("Enco EQ", Protocol.eqNames, draft.eq) {
                    draft = draft.copy(eq = it)
                }
                if (buds.game != null) ModeOption("Game mode", mapOf(0 to "Off", 1 to "On"), draft.game) {
                    draft = draft.copy(game = it)
                }
                ModeOption("Return", ListeningMode.durations.drop(1).associateWith { "After $it min" },
                    draft.minutes.takeIf { it != 0 }, none = "Manually") { draft = draft.copy(minutes = it ?: 0) }
                Note("Saved on this phone. Modes skip unavailable settings and keep custom EQ. Timers end if the buds disconnect. Changes you make take priority.")
            }
        },
        confirmButton = {
            Button(onClick = { save(draft.copy(name = draft.name.trim())) },
                enabled = draft.name.isNotBlank() && draft.supported(buds)) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ModeOption(
    title: String, choices: Map<Int, String>, selected: Int?, none: String = "Unchanged", pick: (Int?) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text((selected?.let { choices[it] } ?: none) + "  ›", Modifier.weight(1.25f), color = Accent,
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(none) }, onClick = { open = false; pick(null) })
            choices.forEach { (id, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; pick(id) })
            }
        }
    }
}
