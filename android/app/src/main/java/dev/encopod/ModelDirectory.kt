package dev.encopod

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The UI and the connection service need the same read-only directory. Never
// open the asset on the main thread, even on a background reconnect.
private object Directory {
    @Volatile var models:ModelCatalog?=null
}

internal suspend fun Context.deviceCatalog():ModelCatalog = Directory.models ?: withContext(Dispatchers.IO) {
    synchronized(Directory) {
        Directory.models ?: assets.open("models.tsv").bufferedReader().use(::readCatalog).also { Directory.models=it }
    }
}

@Composable
internal fun rememberCatalog():ModelCatalog? {
    val app=LocalContext.current.applicationContext
    return produceState(Directory.models,app) { value=app.deviceCatalog() }.value
}

@Composable
private fun FilterMenu(label:String, options:List<String>, value:String, pick:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({open=true},Modifier.fillMaxWidth().heightIn(min=48.dp),contentPadding=PaddingValues(8.dp)) {
            Text(value.ifEmpty { label },Modifier.weight(1f))
            Text("⌄")
        }
        DropdownMenu(open,{open=false}) {
            for (option in listOf("")+options) DropdownMenuItem(
                text={ Text(option.ifEmpty { label }) },onClick={open=false;pick(option)})
        }
    }
}

@Composable
internal fun ModelDirectory(catalog:ModelCatalog,pairs:List<PairedOutput>,initial:String,
                            close:()->Unit,select:(String)->Unit) {
    val context=LocalContext.current
    var query by rememberSaveable { mutableStateOf(initial) }
    var kind by rememberSaveable { mutableStateOf("") }
    var support by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(initial) }
    val bonded=remember(pairs,catalog) {
        pairs.filter { it.audio }.groupBy { pair ->
            catalog.match(pair.title)?.takeIf { !pair.speaker || it.kind=="Speakers" }
        }
    }
    val results=remember(catalog,bonded,query,kind,support) {
        catalog.search(query,kind,support).sortedByDescending { it in bonded }
    }
    val brands=remember(results) { results.map { it.brand }.distinct().size }
    val focus=LocalFocusManager.current
    @Composable fun Filters() {
        Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                FilterMenu("All types",listOf("Earbuds","Headphones","Neckbands","Speakers"),kind) {
                    kind=it;expanded=""
                }
            }
            Box(Modifier.weight(1f)) {
                FilterMenu("All features",listOf("Device settings","Battery only","Phone controls"),support) {
                    support=it;expanded=""
                }
            }
        }
    }
    Surface(color=Ice) {
        Box(Modifier.fillMaxSize().backdrop().safeDrawingPadding().imePadding(),contentAlignment=Alignment.TopCenter) {
            Column(Modifier.widthIn(max=640.dp).fillMaxSize().padding(horizontal=16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    IconButton(close,Modifier.semantics { contentDescription="Back" }) { Glyph(12,Ink) }
                    Text("Browse models",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    if (query.isNotEmpty() || kind.isNotEmpty() || support.isNotEmpty())
                        TextButton({query="";kind="";support="";expanded=""}) { Text("Clear") }
                }
                OutlinedTextField(query,{query=it.take(80);expanded=""},Modifier.fillMaxWidth(),
                    label={Text("Brand or model")},placeholder={Text("AirPods Max, Rockerz 518…")},
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                    keyboardActions=KeyboardActions(onSearch={focus.clearFocus()}),
                    singleLine=true,shape=RoundedCornerShape(18.dp))
                BoxWithConstraints(Modifier.weight(1f)) {
                    // When the keyboard leaves little space, scroll filters with the results.
                    val compact=maxHeight<200.dp
                    Column(Modifier.fillMaxSize()) {
                        if (!compact) Filters()
                        key(query,kind,support) {
                            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp),
                                contentPadding=PaddingValues(vertical=12.dp)) {
                                if (compact) item { Filters() }
                                if (results.isEmpty()) item {
                                    Note("No matches. Try a shorter name or clear the filters. You can still choose an unlisted audio device on the Buds tab.")
                                } else item {
                                    Note("${results.size} ${if (results.size==1) "name" else "names"} · $brands ${if (brands==1) "brand" else "brands"} · Includes aliases")
                                }
                                items(results,key={it.name}) { model ->
                                    val matched=bonded[model].orEmpty()
                                    val show=expanded==model.name || results.size==1
                                    Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp))) {
                                        Row(Modifier.fillMaxWidth().clickable(enabled=results.size>1,role=Role.Button) {
                                            expanded=if (show) "" else model.name
                                        }.padding(16.dp),verticalAlignment=Alignment.CenterVertically,
                                            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                            Glyph(model.art.icon,Accent,22)
                                            Column(Modifier.weight(1f)) {
                                                Label(model.name)
                                                Text(listOfNotNull(model.kind,model.support,"Paired".takeIf { matched.isNotEmpty() }).joinToString(" · "),
                                                    color=Muted,style=MaterialTheme.typography.bodySmall)
                                            }
                                            if (results.size>1) Text(if (show) "−" else "+",style=MaterialTheme.typography.titleLarge)
                                        }
                                        if (show) Column(Modifier.padding(start=16.dp,end=16.dp,bottom=14.dp),
                                            verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                            HorizontalDivider(color=RuleColor)
                                            Portrait(if (isModel(model.name)) DeviceArt.ENCO else model.art)
                                            if (model.support=="Device settings") {
                                                Label("Checks on the device")
                                                Note(model.detail)
                                                Note("Only controls confirmed by the connected device appear on the Buds tab.")
                                            } else if (model.detail.isNotEmpty()) Note(model.detail)
                                            Label("On this phone")
                                            Note("Save EQ, balance, a volume ceiling and pause on disconnect for each pair. EQ needs a compatible player. Find by sound uses the active output.")
                                            // The same model can be paired both with and without its brand prefix.
                                            val showNames=matched.distinctBy { it.title.lowercase() }.size>1
                                            for (pair in matched) {
                                                if (pair.controlLevel()!=model.support) Note("Android reports a different Bluetooth name. Available controls may vary.")
                                                val action=if (showNames) "Open ${pair.title}" else "Open controls"
                                                Action("$action · ${pair.suffix(matched)}",true) { select(pair.address) }
                                            }
                                            if (matched.isEmpty()) {
                                                Note("Pair in Android, then choose the device on the Buds tab.")
                                                Action("Bluetooth settings") { context.settings(Settings.ACTION_BLUETOOTH_SETTINGS) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
