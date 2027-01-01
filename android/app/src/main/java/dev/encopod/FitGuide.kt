package dev.encopod

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

/** A private fit note. The earbuds do not expose a verified automatic seal test. */
@Composable internal fun FitGuide() {
    val prefs=LocalContext.current.listeningPrefs
    var left by remember { mutableStateOf(prefs.getString("tip.left",null)) }
    var right by remember { mutableStateOf(prefs.getString("tip.right",null)) }
    Section("Ear tip fit")
    Panel {
        Label("Your sizes")
        Note("Compare tips one ear at a time with a familiar track at a comfortable volume. Listen for even bass and a secure fit. Each ear can need a different size.")
        TipRow("Left",left) { left=it;prefs.edit { putString("tip.left",it) } }
        TipRow("Right",right) { right=it;prefs.edit { putString("tip.right",it) } }
        Note("These are your notes on this phone. The buds don’t report a seal measurement.")
        if (left!=null || right!=null) TextButton({
            left=null
            right=null
            prefs.edit { remove("tip.left");remove("tip.right") }
        }) { Text("Clear sizes") }
    }
}

@Composable private fun TipRow(side:String, size:String?, choose:(String)->Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(side,Modifier.weight(1.4f),style=MaterialTheme.typography.titleSmall)
        listOf("S","M","L").forEach { label ->
            val selected=size==label
            Box(Modifier.weight(1f).heightIn(min=48.dp).clip(CircleShape)
                .background(if (selected) Accent else AccentSurface)
                .selectable(selected,role=Role.RadioButton) { choose(label) }
                .semantics { contentDescription="$side ear tip $label" },contentAlignment=Alignment.Center) {
                Text(label,color=if (selected) OnAccent else Ink,style=MaterialTheme.typography.labelLarge)
            }
        }
    }
}
