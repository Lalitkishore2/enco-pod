package dev.encopod

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// Devices can contain several factory-named "My EQ" presets. The curve label
// describes the reported gains, while the name and slot still come from firmware.
internal fun CustomEq.curveLabel(): String? {
    val fixed = gains.distinct().singleOrNull()
    if (fixed != null && fixed != 0) return "Flat ${EqShape.db(fixed)}"
    if (frequencies != Protocol.newEq.frequencies) return null
    return EqShape.ideas.entries.firstOrNull { it.value == gains }?.key
}

internal fun CustomEq.shortTitle() = (if (name == "My EQ") curveLabel() ?: name else name) + " · #$id"

@Composable internal fun SlotLabel(preset: CustomEq, modifier: Modifier) {
    val description = remember(preset) {
        val label = preset.curveLabel()
        if (label != null && label != preset.name) "Slot #${preset.id} · $label" else "Slot #${preset.id}"
    }
    Column(modifier) {
        Text(preset.name,style=MaterialTheme.typography.titleSmall)
        Text(description,color=Muted,style=MaterialTheme.typography.bodySmall)
    }
}

@Composable internal fun EarbudPresets(presets: List<CustomEq>, activeId: Int?, openEditor: (CustomEq) -> Unit) {
    val state by controlStatus()
    val scope = rememberCoroutineScope()
    var applying by remember { mutableStateOf<Int?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    Section("Saved on your earbuds")
    Panel {
        presets.forEachIndexed { index, preset ->
            if (index != 0) HorizontalDivider(color=RuleColor)
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(role=Role.Button, onClickLabel="Edit preset", enabled=applying==null) { openEditor(preset) }
                    .heightIn(min=54.dp), verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    EqLine(preset,Modifier.size(42.dp,30.dp))
                    SlotLabel(preset,Modifier.weight(1f))
                    Glyph(8,Muted,14)
                }
                if (preset.selected && preset.id==activeId) {
                    Text("Active",Modifier.padding(horizontal=10.dp),color=Accent,style=MaterialTheme.typography.labelMedium)
                } else {
                    FilledTonalButton(onClick={
                        if (applying!=null) return@FilledTonalButton
                        applying=preset.id
                        notice=null
                        scope.launch {
                            try {
                                val ok=BudsLink.savePreset(preset,preset)
                                notice=if(ok) null else "Selection unconfirmed. Refresh the earbud list before trying again."
                            } finally { applying=null }
                        }
                    }, enabled=state.audio && !state.connecting && !state.ringing && !state.awaiting && applying==null,
                        contentPadding=PaddingValues(horizontal=14.dp),
                        modifier=Modifier.heightIn(min=48.dp).semantics { contentDescription="Use slot #${preset.id}" }) {
                        Text(if (applying==preset.id) "Checking…" else "Use")
                    }
                }
            }
        }
        notice?.let { Text(it,color=Muted,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite }) }
        Note("Tap a name to edit. Use asks the earbuds to select it. Active requires both device readings to agree.")
    }
}
