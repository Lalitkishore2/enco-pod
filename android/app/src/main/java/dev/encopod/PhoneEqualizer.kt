package dev.encopod

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlin.math.roundToInt

private const val LIBRARY = "phone.library"
private const val IS_B = "phone.b"
private fun version(b: Boolean) = if (b) "phone.versionB" else "phone.versionA"

private fun SharedPreferences.curve(b: Boolean): PhoneCurve {
    PhoneCurve.decode(getString(version(b), null))?.let { return it }
    if (b) return PhoneCurve.flat
    // Upgrade a v1.1 phone curve into A on first use.
    val old = ListeningPolicy.parseBands(getString("bands", null))
    return PhoneCurve(ListeningPolicy.presets.entries.find { it.value == old }?.key ?: "Custom", old)
}

internal fun Context.routineOptions():List<Pair<String,List<PhoneCurve>>> {
    val phone = listeningPrefs
    val current = phone.curve(phone.getBoolean(IS_B,false))
    val profiles = phone.getStringSet(LIBRARY,null).orEmpty().mapNotNull(PhoneCurve::decode)
        .sortedBy { it.name.lowercase() }
    val copies = CurveCopies.read(prefs.getStringSet(CurveCopies.KEY,null)).mapNotNull {
        PhoneCurve.fromBands(it.name,it.frequencies,it.gains)
    }
    return listOf("Current phone EQ" to listOf(current),"My profiles" to profiles,"My curves" to copies)
        .filter { it.second.isNotEmpty() }
}

private fun Context.selectCurve(curve: PhoneCurve, b: Boolean, keepUndo: Boolean = true) {
    val prefs = listeningPrefs
    val old = prefs.curve(b)
    val oldA = prefs.curve(false)
    prefs.edit {
        if (b && !prefs.contains(version(false))) putString(version(false), oldA.encode())
        if (keepUndo && old != curve) putString(version(b) + ".undo", old.encode())
        putString(version(b), curve.encode())
        putBoolean(IS_B, b)
        putString("bands", curve.gains.joinToString(","))
        putBoolean("eq", true)
    }
    ListeningSession.manualEq(this)
}

internal fun Context.applyPhoneCurve(name: String, frequencies: List<Int>, gains: List<Int>): Boolean {
    val curve = PhoneCurve.fromBands(name, frequencies, gains) ?: return false
    selectCurve(curve, listeningPrefs.getBoolean(IS_B, false))
    return true
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhoneEqualizer(quick: Boolean = false) {
    val context = LocalContext.current
    val prefs = context.listeningPrefs
    val status by ListeningSession.eqMessage.collectAsState()
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key.startsWith("phone.") || key == "eq" || key == "bands" || key == "playerEq" || key == "compatEq") revision++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val enabled = remember(revision) { prefs.getBoolean("eq", false) }
    val b = remember(revision) { prefs.getBoolean(IS_B, false) }
    val curve = remember(revision) { prefs.curve(b) }
    val undo = remember(revision) { PhoneCurve.decode(prefs.getString(version(b) + ".undo", null)) }
    var fine by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(5) }
    var library by rememberSaveable { mutableStateOf(false) }
    val compatibility = remember(revision) { prefs.getBoolean("compatEq",false) }
    var options by rememberSaveable { mutableStateOf(false) }
    var preview by remember(curve, b, enabled, fine, selected) { mutableStateOf(curve.gains) }
    fun applyEdit() {
        if (preview != curve.gains) context.selectCurve(PhoneCurve("Custom", preview), b)
    }
    Toggle(if (quick) "Phone EQ" else "10-band equalizer", enabled) {
        prefs.edit { putBoolean("eq", it) }
        ListeningSession.manualEq(context)
    }
    if (!quick) EqSharing(curve, b) { context.selectCurve(it, b) }
    val routine by ListeningSession.appProfile.collectAsState()
    routine?.let { mix ->
        Note("App routine · ${mix.name}. Your regular EQ returns when the app closes.")
        if (status!=null && !enabled) Note(status!!)
        TextButton({ ListeningSession.manualEq(context) }) { Text("Use my regular EQ") }
    }
    if (quick) {
        if (routine == null) Note(if (enabled) curve.name + " · " + (status ?: "Saved for media playback")
            else curve.name + " saved · Choose a preset to turn EQ on")
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), maxItemsInEachRow = 2,
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (name in listOf("Flat","Voices","Deep bass","Cinema")) {
                val gains = ListeningPolicy.presets.getValue(name)
                PresetChip(name, enabled && routine == null && curve.gains == gains, Modifier.weight(1f)) {
                    context.selectCurve(PhoneCurve(name, gains), b)
                }
            }
        }
        if (enabled && !compatibility) {
            var balance by remember { mutableStateOf(false) }
            TextButton({ balance = !balance }) { Text(if (balance) "Hide balance" else "Adjust balance") }
            if (balance) Balance()
        }
        return
    }
    if (!enabled) {
        if (routine == null) Note("Off · " + curve.name + " is saved. Turning this on affects phone playback only.")
        return
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text((if (b) "B · " else "A · ") + curve.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Box(Modifier.width(114.dp)) {
            PhoneTabs(listOf("A", "B"), if (b) 1 else 0) { index ->
                val next = index == 1
                if (next != b) context.selectCurve(prefs.curve(next), next, keepUndo = false)
            }
        }
    }
    EqualizerCurve(preview, selected.takeIf { fine })
    Text(status ?: "Saved for the next Bluetooth media connection.",
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = Muted, style = MaterialTheme.typography.bodyMedium)
    if (status != null) {
        OutlinedButton(onClick = { ListeningSession.reapply(context) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Reapply EQ")
        }
        Note("Start a track, then reapply if you switched players. Still sounds flat? Try Compatibility EQ in Playback options.")
    }
    TextButton(onClick={options=!options},modifier=Modifier.fillMaxWidth()) {
        Text(if (options) "Hide playback options" else "Playback options")
    }
    if (options) {
        Toggle("Compatibility EQ",compatibility) { use ->
            prefs.edit { putBoolean("compatEq",use) }
            ListeningSession.refresh(context)
        }
        Note(if (compatibility) "Using Android’s standard equalizer. Band count depends on the phone. Balance and Sound Match are paused."
            else "Try this if the music sounds unchanged. It uses the phone’s standard equalizer.")
        val player = remember(revision) { prefs.getBoolean("playerEq",true) }
        Toggle("Prefer player sessions",player) { use ->
            prefs.edit { putBoolean("playerEq",use) }
            ListeningSession.refresh(context)
        }
        Note(if (player) "Reopen the player after connecting. If it offers an equalizer app chooser, select Enco Pod. Otherwise try switching this off."
            else "Using Android’s shared effect. If the player bypasses it, turn on player sessions and reopen the player.")
    }
    if (status!=null) EqAudition(PhoneCurve.frequencies,preview)
    else if (!options) Note("Switch A and B to compare. Turn off the EQ to hear the original phone audio.")
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ListeningPolicy.presets.forEach { (name, profile) ->
            PresetChip(name, curve.gains == profile) { context.selectCurve(PhoneCurve(name, profile), b) }
        }
    }
    PhoneTabs(listOf("Easy", "Fine tune"), if (fine) 1 else 0) { fine = it == 1 }
    if (fine) {
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            val bandWidth = maxOf(48f, 42f * LocalDensity.current.fontScale)
            val columns = if (maxWidth.value >= bandWidth * 5 + 16f) 5 else 2
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ListeningPolicy.bands.indices.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (index in row) {
                            val chosen = selected == index
                            val name = ListeningPolicy.bands[index]
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(if (chosen) Accent else Ice)
                                    .selectable(chosen, role = Role.RadioButton) { selected = index }
                                    .semantics {
                                        contentDescription = "$name Hz"
                                        stateDescription = db(preview[index])
                                    }.heightIn(min = 52.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(name, style = MaterialTheme.typography.labelLarge, color = if (chosen) OnAccent else Ink)
                                Text(db(preview[index]), style = MaterialTheme.typography.bodySmall, color = if (chosen) OnAccent else Muted)
                            }
                        }
                    }
                }
            }
        }
        GainControl(ListeningPolicy.bands[selected] + " Hz", preview[selected], { gain ->
            preview = curve.gains.toMutableList().also { it[selected] = gain }
        }, ::applyEdit)
        Note("Choose a frequency to adjust it. Boosts trim the input to leave headroom.")
    } else {
        PhoneCurve.ranges.forEach { (label, range) ->
            GainControl(label, PhoneCurve.level(preview, range), { gain ->
                preview = PhoneCurve.adjust(curve.gains, range, gain)
            }, ::applyEdit)
        }
    }

    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(enabled = undo != null && undo != curve, onClick = {
            if (undo != null) context.selectCurve(undo, b)
        }) { Text("Undo") }
        TextButton(enabled = curve.gains != PhoneCurve.flat.gains, onClick = {
            context.selectCurve(PhoneCurve.flat, b)
        }) { Text("Reset") }
        FilledTonalButton(onClick = { library = true }) { Text("My profiles") }
    }
    if (library) ProfileLibrary(curve, b, revision) { library = false }
    if (!compatibility) Balance()
}

@Composable
internal fun PhoneTabs(names: List<String>, index: Int, pick: (Int) -> Unit) {
    ChoiceBar(names, index, pick = pick)
}

@Composable
private fun PresetChip(name: String, active: Boolean, modifier: Modifier = Modifier, pick: () -> Unit) {
    FilterChip(selected = active, onClick = pick, modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp), border = null,
        colors = FilterChipDefaults.filterChipColors(containerColor = Ice, labelColor = Muted,
            selectedContainerColor = Accent, selectedLabelColor = OnAccent),
        label = { Text(name, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium) })
}

private fun db(value: Int) = (if (value > 0) "+" else "") + value + " dB"

@Composable
private fun GainControl(label: String, value: Int, change: (Int) -> Unit, finish: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(db(value), style = MaterialTheme.typography.labelLarge, color = Accent)
        }
        ToneSlider(value.toFloat(), { change(it.roundToInt()) },
            onValueChangeFinished = finish, valueRange = -6f..6f, steps = 11,
            modifier = Modifier.semantics {
                contentDescription = "$label gain in decibels"
                stateDescription = db(value)
            })
    }
}

@Composable
private fun ProfileLibrary(curve: PhoneCurve, b: Boolean, revision: Int, close: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.listeningPrefs
    val saved = remember(revision) {
        prefs.getStringSet(LIBRARY, emptySet()).orEmpty().mapNotNull { PhoneCurve.decode(it) }
            .sortedBy { it.name.lowercase() }
    }
    var name by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<PhoneCurve?>(null) }
    val existing = saved.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    val valid = PhoneCurve.validName(name)
    val full = saved.size >= 30 && existing == null
    fun store(profiles: List<PhoneCurve>) {
        prefs.edit { putStringSet(LIBRARY, profiles.map { it.encode() }.toSet()) }
    }

    AlertDialog(onDismissRequest = close, title = { Text("My profiles") }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Note("Save this EQ on your phone or load a saved profile into " + (if (b) "B." else "A."))
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text("Profile name") }, modifier = Modifier.fillMaxWidth(),
                    isError = name.isNotEmpty() && !valid,
                    supportingText = {
                        when {
                            full -> Text("30 profiles saved. Replace or remove one to make room.")
                            name.isNotEmpty() && !valid -> Text("Use 1 to 32 characters.")
                            existing != null -> Text("This will replace the saved profile.")
                            else -> Unit
                        }
                    }
                )
            }
            if (saved.isEmpty()) item { Note("Give your first profile a name to save it.") }
            items(saved, key = { it.name }) { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { context.selectCurve(item, b); close() },
                        modifier = Modifier.weight(1f)) {
                        Text(item.name, Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                    }
                    TextButton(onClick = { confirm = item }, modifier = Modifier.semantics {
                        contentDescription = "Remove " + item.name
                    }) { Text("Remove") }
                }
            }
        }
    }, confirmButton = {
        Button(enabled = valid && !full, onClick = {
            val profile = curve.copy(name = name.trim())
            store(saved.filterNot { it == existing } + profile)
            context.selectCurve(profile, b, keepUndo = false)
            close()
        }) { Text(if (existing == null) "Save profile" else "Replace") }
    }, dismissButton = { TextButton(onClick = close) { Text("Close") } })
    confirm?.let { item ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("Remove " + item.name + "?") },
            text = { Note("This removes the saved copy. Your A and B settings stay the same.") },
            confirmButton = { TextButton(onClick = { store(saved - item); confirm = null }) { Text("Remove profile") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } })
    }
}
