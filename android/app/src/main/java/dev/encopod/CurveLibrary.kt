package dev.encopod

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
internal fun CurveLibrary(
    draft: CustomEq, suggested: String, saved: List<CustomEq>,
    store: (List<CustomEq>) -> Unit, load: (CustomEq) -> Unit,
    savedCopy: (String) -> Unit, close: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(suggested) }
    var remove by remember { mutableStateOf<CustomEq?>(null) }
    val existing = saved.firstOrNull { it.name.equals(name.trim(),true) }
    val error = EqShape.invalidName(name,emptyList(),0)
    val full = existing == null && saved.size >= CurveCopies.LIMIT
    val unchanged = existing != null && CurveCopies.sameSound(existing,draft)
    AlertDialog(onDismissRequest=close, title={Text("My curves")},text={
        LazyColumn(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            item {
                Note("Save the exact bands on this phone. Loading a copy only edits your draft.")
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    EqLine(draft, Modifier.size(56.dp,38.dp))
                    OutlinedTextField(value=name,onValueChange={ name=it.take(80) },
                        modifier=Modifier.weight(1f),label={Text("Curve name")},singleLine=true,
                        isError=name.isNotEmpty() && error!=null)
                }
                Spacer(Modifier.height(6.dp))
                Note(when {
                    full -> "30 copies saved. Remove one or update an existing copy."
                    error!=null -> error
                    unchanged -> "Already saved on this phone."
                    existing!=null -> "This will replace the local copy of “${existing.name}”."
                    else -> "${saved.size} of ${CurveCopies.LIMIT} saved"
                })
            }
            items(saved,key={ it.name }) { record ->
                val fits=CurveCopies.compatible(draft,record)
                HorizontalDivider(color=RuleColor)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable(
                        enabled=fits,role=Role.Button,onClickLabel="Load curve") { load(record) }
                        .heightIn(min=60.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        EqLine(record,Modifier.size(42.dp,28.dp))
                        Column(Modifier.weight(1f)) {
                            Text(record.name,style=MaterialTheme.typography.titleSmall)
                            Text(if (fits) "${record.gains.size} bands" else "Different bands",
                                style=MaterialTheme.typography.bodySmall,color=Muted)
                        }
                    }
                    TextButton({remove=record},Modifier.semantics { contentDescription="Remove ${record.name}" }) {
                        Text("Remove")
                    }
                }
            }
        }
    },confirmButton={
        Button({
            CurveCopies.store(saved,draft,name)?.let {
                store(it)
                savedCopy(name.trim())
            }
        },enabled=error==null && !full && !unchanged) { Text(if(existing==null) "Save a copy" else "Replace copy") }
    },dismissButton={TextButton(close) { Text("Close") }})
    remove?.let { item ->
        AlertDialog(onDismissRequest={remove=null},title={Text("Remove “${item.name}”?")},
            text={Note("Only the copy on this phone will be removed. Your draft and earbud slots stay as they are.")},
            confirmButton={ TextButton({ store(saved-item);remove=null }) { Text("Remove copy") } },
            dismissButton={ TextButton({remove=null}) { Text("Cancel") } })
    }
}
