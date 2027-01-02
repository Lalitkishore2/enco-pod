package dev.encopod

import androidx.core.content.edit
import android.Manifest
import android.content.*
import androidx.core.net.toUri
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.*
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setEncoContent { Dashboard() }
    }
}

internal fun ComponentActivity.setEncoContent(content: @Composable () -> Unit) {
    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    setContent {
        val appearance = remember { mutableIntStateOf(prefs.getInt("appearance",2)) }
        val dark = when (appearance.intValue) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
        SideEffect {
            val bars = androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
            bars.isAppearanceLightStatusBars = !dark
            bars.isAppearanceLightNavigationBars = !dark
        }
        CompositionLocalProvider(LocalAppearance provides appearance) {
            EncoTheme(dark) { content() }
        }
    }
}

internal fun Context.open(intent: Intent): Boolean = runCatching { startActivity(intent) }.isSuccess
internal fun Context.settings(action: String, data: Uri? = null) {
    if (!open(Intent(action, data)) && !open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:$packageName").toUri()))) {
        Toast.makeText(this,"Open Settings and search for Enco Pod.",Toast.LENGTH_LONG).show()
    }
}
internal fun Context.external(pkg: String) {
    val app = packageManager.getLaunchIntentForPackage(pkg)
    if (app == null || !open(app)) Toast.makeText(this,"Install this app first from Google Play.",Toast.LENGTH_SHORT).show()
}
internal fun date(time: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(Date(time))

@Composable
internal fun controlStatus(diagnostics: Boolean = false, soundSettings:Boolean=false): State<Status> {
    val source = BudsLink.status.collectAsStateWithLifecycle()
    return if (diagnostics) source else remember(source,soundSettings) {
        derivedStateOf(structuralEqualityPolicy()) {
            val state=source.value
            if (soundSettings && state.generic) state else state.displayKey()
        }
    }
}

@Composable
internal fun Dashboard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updates = remember { if (BuildConfig.BUILD_TYPE=="release") AppUpdates(context.applicationContext,scope) else null }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var address by remember { mutableStateOf(context.selected) }
    var allowed by remember { mutableStateOf(context.hasBluetooth()) }
    val bluetoothHardware = remember(context) {
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH) ||
            context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH_LE) ||
            runCatching { context.adapter != null }.getOrDefault(false)
    }
    var denied by rememberSaveable { mutableStateOf(false) }
    var pairs by remember { mutableStateOf(emptyList<PairedOutput>()) }
    var choosing by remember { mutableStateOf(false) }
    val catalog=rememberCatalog()
    var browse by rememberSaveable { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var enabled by remember { mutableStateOf(false) }
    var setup by rememberSaveable { mutableStateOf<SetupGroup?>(null) }
    val state by controlStatus(setup == SetupGroup.DETAILS,soundSettings=tab==1)
    val prefs = context.prefs
    var discovery by remember { mutableIntStateOf(0) }
    var recovery by remember { mutableStateOf(prefs.getBoolean(PAUSE_RECONNECT, false)) }
    fun resumeConnections() {
        recovery = false
        prefs.edit { remove(PAUSE_RECONNECT) }
    }
    fun select(value: String?) {
        if (recovery) resumeConnections()
        discovery++
        if (value==address) {
            if (value!=null && !state.audio) BudsLink.connect(context)
            return
        }
        BatteryCare.end(context)
        BudsLink.stop()
        context.switchHistory(address,value)
        prefs.edit {
            putBoolean("manualPair",value == null)
            putString("pair",value)
        }
        address = value
        if (value != null) BudsLink.connect(context)
    }
    fun check(reconnect: Boolean = true) {
        revision++
        val request = ++discovery
        val previouslyAllowed = allowed
        allowed = context.hasBluetooth()
        enabled = allowed && runCatching { context.adapter?.isEnabled == true }.getOrDefault(false)
        if (!enabled) { pairs = emptyList(); return }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                if (!previouslyAllowed) context.refreshGrantedRoute()
                context.pairedOutputs()
            }
            if (request != discovery) return@launch
            allowed = context.hasBluetooth()
            pairs = if (allowed) result else emptyList()
            if (!reconnect || choosing || recovery || !BudsLink.dashboardVisible.value) return@launch
            val known = pairs.singleOrNull { it.enco }
            if (address == null && known != null && !prefs.getBoolean("manualPair",false)) select(known.address)
            else if (pairs.any { it.address==address } && !state.audio && !state.connecting) BudsLink.connect(context)
        }
    }
    LifecycleResumeEffect(Unit) {
        updates?.checkNow()
        BudsLink.dashboardVisible.value = true
        check()
        onPauseOrDispose { BudsLink.dashboardVisible.value = false }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        check()
        denied = !allowed
    }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable { mutableStateOf<DevicePage?>(null) }
    var editorParent by rememberSaveable { mutableStateOf<DevicePage?>(null) }
    fun leaveDetails() {
        if (setup!=null) setup=null
        else if (page==DevicePage.STUDIO && state.audio) page=editorParent
        else page=null
    }
    fun openEditor(source: CustomEq?) {
        editorParent=page
        editor = source?.let(EqShape::encode)
        page = DevicePage.STUDIO
    }
    var soundTab by rememberSaveable { mutableIntStateOf(0) }
    val scroll = List(4) { rememberScrollState() }
    val soundScroll = List(4) { rememberScrollState() }
    fun navigate(index: Int) {
        if (tab == index && page == null && setup == null) {
            val ownScroll = if (index == 1) soundScroll[soundTab] else scroll[index]
            scope.launch { ownScroll.animateScrollTo(0) }
        }
        page = null
        setup = null
        tab = index
    }
    BackHandler(tab != 0 || page != null || setup != null) {
        if (page != null || setup != null) leaveDetails() else tab = 0
    }
    LaunchedEffect(state.audio) { if (!state.audio && page != DevicePage.STUDIO) page = null }
    RememberPlace(address, state.audio, revision)
    val pair = pairs.firstOrNull { it.address==address }
    val listed=remember(catalog,pair) {
        pair?.takeIf { it.audio }?.let { device ->
            catalog?.match(device.title)?.takeIf { !device.speaker || it.kind=="Speakers" }
        }
    }
    val art=when {
        state.audio && !state.generic -> DeviceArt.ENCO
        state.generic && pair==null -> DeviceArt.OTHER
        else -> deviceArt(pair,listed)
    }
    val title=state.displayName(pair)
    fun openPair(target:String) {
        choosing=false
        browse=null
        if (!context.hasBluetooth() || pairs.none { it.address==target }) {
            check(reconnect=false)
            return
        }
        select(target)
        scope.launch { scroll[0].scrollTo(0) }
        navigate(0)
    }
    if (browse!=null && catalog!=null) {
        BackHandler { browse=null }
        ModelDirectory(catalog,pairs,browse.orEmpty(),{browse=null},::openPair)
        return
    }
    if (choosing && allowed) OutputPicker(pairs,address,{choosing=false},::openPair)
    Surface(color=Ice) {
        // Read the title, back affordance and scroll owner from the same navigation snapshot.
        val detailTitle = page?.title ?: setup?.title
        val details = detailTitle != null
        val detailScroll = key(page,setup) { rememberScrollState() }
        val activeScroll = when {
            details -> detailScroll
            tab == 1 -> soundScroll[soundTab]
            else -> scroll[tab]
        }
        Box(Modifier.fillMaxSize().backdrop().safeDrawingPadding()) {
            NavigationFrame(tab,::navigate) {
                Row(Modifier.fillMaxWidth().padding(start=if (details) 4.dp else 21.dp,end=10.dp,top=6.dp,bottom=4.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    if (details) IconButton(onClick={ leaveDetails() },modifier=Modifier.semantics { contentDescription="Back" }) {
                        Glyph(12,Ink)
                    }
                    Column(Modifier.weight(1f)) {
                        val findTitle=if (pair?.speaker==true || listed?.separateBuds==false) "Find my device" else "Find my buds"
                        Text(detailTitle ?: listOf(title,"Sound",findTitle,"Setup")[tab],
                            maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier=Modifier.semantics { heading() },style=MaterialTheme.typography.headlineLarge)
                        if (tab == 0 && page == null) {
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                Spacer(Modifier.size(7.dp).background(if(state.audio) Accent else Muted,CircleShape))
                                Text(if(address == null && !state.audio) "Not connected" else state.stage,
                                    style=MaterialTheme.typography.bodySmall,color=if (state.audio) Accent else Muted)
                            }
                        }
                    }
                    if ((tab == 0 || page != null) && state.audio && state.frames > 0) {
                        IconButton(onClick={ BudsLink.send("refresh") },enabled=!state.awaiting,
                            modifier=Modifier.semantics { contentDescription="Refresh readings" }) { Glyph(7,Accent,22) }
                    }
                    if (tab == 0 && page == null) IconButton(onClick={ navigate(3) },
                        modifier=Modifier.semantics { contentDescription="Device settings" }) { Glyph(13,Accent,22) }
                }
                Box(Modifier.fillMaxWidth().height(3.dp)) {
                    if (state.awaiting || state.connecting) LinearProgressIndicator(Modifier.fillMaxSize()
                        .semantics { contentDescription="Checking earbuds" })
                }
                if (!details && tab == 1) Box(Modifier.padding(horizontal=16.dp,vertical=5.dp)) {
                    SoundTabs(soundTab) { index ->
                        if (soundTab == index) scope.launch { activeScroll.animateScrollTo(0) }
                        soundTab = index
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(activeScroll).padding(horizontal=16.dp)
                    .padding(top=8.dp,bottom=18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    if (tab==0 && page==null) updates?.available?.let { release ->
                        Action("Enco Pod build ${release.build} available · See updates") { navigate(3) }
                    }
                    if (tab == 1 || page != null) state.issue?.let { Note(it) }
                    when (page) {
                        DevicePage.TOUCH -> TouchPage(state.buds.touches)
                        DevicePage.DUAL -> DualPage(state.buds)
                        DevicePage.EQ -> DeviceEq(state.buds,heading=false, openEditor=::openEditor)
                        DevicePage.BUILT_IN -> {
                            if (state.audio && state.generic && pair!=null && pair.address==state.batteryAddress &&
                                pair.title==state.deviceName) {
                                PanelHeading(art.icon,pair.title)
                                deviceConnection(state,address,pair,listed)
                            } else Note("Reconnect this device for music to read its settings.")
                        }
                        DevicePage.STUDIO -> CurveEditor(state, editor?.let(EqShape::decode)) { leaveDetails() }
                        null -> when (tab) {
                        0 -> {
                            val hasProfile = address != null && (pair != null || state.audio)
                            Hero(state,art)
                            if (allowed && enabled && pairs.isNotEmpty() && (pair==null || pairs.size>1)) {
                                Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp))) {
                                    DeviceRow(if (pair==null) 10 else art.icon,
                                        if (pair==null) "Choose audio device" else "Switch audio device") {
                                        choosing=true
                                        check(reconnect=false)
                                    }
                                }
                            }
                            if (!bluetoothHardware && !state.audio) {
                                Panel {
                                    Label("Bluetooth unavailable")
                                    Note("This device has no Bluetooth adapter. You can still design and save EQ curves here.")
                                }
                            } else if (!allowed && !state.audio) {
                                Panel {
                                    Label("Link a Bluetooth audio device")
                                    Note("Allow Nearby devices to choose paired earbuds, headphones or speakers and see available controls.")
                                    Action("Allow nearby devices",true) {
                                        if (Build.VERSION.SDK_INT >= 31) permissions.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
                                    }
                                    if (denied) TextButton({ context.settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + context.packageName).toUri()) }) {
                                        Text("Open app permissions")
                                    }
                                }
                            } else if (!state.audio && (!hasProfile || recovery)) {
                                Panel {
                                    if (recovery) Note("Automatic connection paused after the app closed unexpectedly. See Setup → Diagnostics or retry below.")
                                    Label(if (!enabled) "Turn on Bluetooth" else if (pairs.isEmpty()) "Pair an audio device" else if (address == null) "Choose a device" else "Waiting for your device")
                                    Note(when {
                                        pair?.enco == true -> "Connect for media audio. Close HeyMelody if controls don’t appear."
                                        pair != null -> "Connect this device for media audio, then check the connection."
                                        else -> "Pair Bluetooth earbuds, headphones or speakers in Android settings."
                                    })
                                    Action("Bluetooth settings", true) { context.settings(Settings.ACTION_BLUETOOTH_SETTINGS) }
                                    Action(if (recovery) "Retry connection" else "Check connection") {
                                        if (recovery) resumeConnections()
                                        check()
                                    }
                                }
                            } else if (state.audio) {
                                if (state.issue != null) Panel {
                                    Note(state.issue!!)
                                    Action("Retry controls") {
                                        if (state.frames > 0) BudsLink.send("refresh") else BudsLink.connect(context)
                                    }
                                }
                                if (!state.generic) Hardware(state) { page = it }
                            }
                            if (hasProfile) key(address) {
                                StandardControls(state,address,{openEditor(null)}, { soundTab=0; navigate(1) },
                                    pair=pair, retry={resumeConnections();check()},listed=listed)
                            } else if (!state.audio) Panel {
                                StudioShortcut { openEditor(null) }
                                TextButton({ navigate(1) },Modifier.fillMaxWidth()) { Text("Sound settings") }
                            }
                            if (catalog!=null) Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp))) {
                                DeviceRow(13,if (listed==null) "Browse models" else "View model details",
                                    hint=listed?.let { "${it.kind} · ${it.support}" }) { browse=listed?.name.orEmpty() }
                            }
                        }
                        1 -> SoundTools(address, state, ::openEditor, soundTab) {
                            page = if (state.generic) DevicePage.BUILT_IN else DevicePage.EQ
                        }
                        2 -> FindTab(state,address,revision,deviceTitle=title) { revision++ }
                        3 -> SetupTab(state,address,revision,{revision++},setup,{setup=it},{ select(null);setup=null },pair,updates,
                            art=art,
                            browseModels=if (catalog!=null) ({browse=""}) else null)
                        }
                    }
                }
            }
        }
    }
}

private enum class DevicePage(val title: String) {
    EQ("Enco Master EQ"), STUDIO("Custom EQ"), TOUCH("Touch controls"), DUAL("Dual connection"),
    BUILT_IN("Built-in settings")
}

@Composable
internal fun Hero(state: Status,art:DeviceArt=DeviceArt.ENCO) {
    if (art==DeviceArt.OTHER) return
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
        Portrait(art)
        if (state.audio && !state.generic) BatteryStrip(state.batteryParts())
    }
}

@Composable internal fun BatteryStrip(parts:List<Pair<String,Cell?>>) {
    if (parts.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical=6.dp)) {
        val stacked=maxWidth.value/parts.size < 44f + 46f*androidx.compose.ui.platform.LocalDensity.current.fontScale
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            parts.forEachIndexed { i,(name,cell) ->
                if (i>0) Spacer(Modifier.width(1.dp).height(30.dp).background(RuleColor))
                val low = cell != null && cell.level <= 15 && !cell.charging
                Column(Modifier.weight(1f).semantics(mergeDescendants=true) {
                    if (cell==null) stateDescription="Not reported"
                },horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(name,style=MaterialTheme.typography.bodySmall,color=Muted)
                    if (stacked) {
                        Spacer(Modifier.height(4.dp))
                        BatteryIcon(cell,low)
                    }
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        if (!stacked) BatteryIcon(cell,low)
                        Text(cell?.let { "${it.level}%" } ?: "—",style=MaterialTheme.typography.titleSmall,
                            color=if(low) MaterialTheme.colorScheme.error else Ink)
                    }
                }
            }
        }
    }
}

@Composable private fun BatteryIcon(cell: Cell?, low: Boolean) {
    val charging = cell?.charging == true
    val tone = if(low) MaterialTheme.colorScheme.error else Accent
    val track = Muted.copy(.26f)
    val boltColor = OnAccent
    Canvas(Modifier.size(24.dp,12.dp).semantics { if (charging) contentDescription="Charging" }) {
        val u = size.width/24
        drawRoundRect(track,size=Size(21*u,12*u),cornerRadius=CornerRadius(3.5f*u))
        drawRoundRect(track,Offset(22*u,4*u),Size(2*u,4*u),CornerRadius(u))
        if (cell != null && cell.level > 0) {
            drawRoundRect(tone,size=Size(21*u*(cell.level/100f).coerceAtLeast(.14f),12*u),cornerRadius=CornerRadius(3.5f*u))
        }
        if (charging) {
            val bolt = Path().apply {
                moveTo(12*u,0f);lineTo(6*u,7*u);lineTo(10*u,7*u)
                lineTo(9*u,12*u);lineTo(15*u,5*u);lineTo(11*u,5*u);close()
            }
            drawPath(bolt,boltColor)
        }
    }
}

@Composable
private fun Hardware(state: Status, show: (DevicePage) -> Unit) {
    val buds = state.buds
    buds.noise?.let { NoisePanel(it) { value -> BudsLink.send("noise",value) } }
    if (buds.eq != null || buds.touches.isNotEmpty() || buds.game != null || buds.dual != null) {
        Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp))) {
            if (buds.eq != null) {
                EarbudEqRow(buds) { show(DevicePage.EQ) }
            }
            if (buds.touches.isNotEmpty()) DeviceRow(11,DevicePage.TOUCH.title) { show(DevicePage.TOUCH) }
            buds.game?.let { on ->
                DeviceRow(9,"Game mode",checked=on) { BudsLink.send("game",if (on) 0 else 1) }
            }
            buds.dual?.let { on ->
                val description = when { !on -> "Off"; buds.devices.isEmpty() -> "On"; else -> "${buds.devices.size} connected" }
                DeviceRow(10,DevicePage.DUAL.title,description) { show(DevicePage.DUAL) }
            }
        }
    }
    ListeningModes(state)
}

@Composable internal fun EarbudEqRow(buds: BudsState, onClick: () -> Unit) {
    val profile = buds.activePreset?.shortTitle()
        ?: Protocol.eqNames[buds.eq] ?: "Slot #${buds.eq}"
    DeviceRow(1,DevicePage.EQ.title,profile,click=onClick)
}

@Composable internal fun DeviceRow(icon:Int, title:String, detail:String?=null, checked:Boolean?=null,
    inset:Boolean=true,hint:String?=null,enabled:Boolean=true,click:()->Unit) {
    val action = if (checked != null) Modifier.toggleable(checked,role=Role.Switch,enabled=enabled) { click() }
        else Modifier.clickable(role=Role.Button,enabled=enabled,onClick=click)
    Row(Modifier.fillMaxWidth().then(action).heightIn(min=60.dp).padding(horizontal=if (inset) 16.dp else 0.dp,vertical=5.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Glyph(icon,Accent,22)
        val stacked=detail!=null && (androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f ||
            title.length+detail.length>29)
        Column(Modifier.weight(1.45f).padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Label(title)
            if (hint!=null || stacked) Text(hint ?: detail.orEmpty(),color=Muted,style=MaterialTheme.typography.bodySmall)
        }
        if (checked != null) EncoSwitch(checked) else {
            if (detail != null && !stacked) Text(detail,Modifier.weight(1f),textAlign=TextAlign.End,
                style=MaterialTheme.typography.bodySmall,color=Muted)
            Glyph(8,Muted,16)
        }
    }
}

@Composable internal fun DualPage(buds: BudsState) {
    Panel {
        buds.dual?.let { Toggle("Connect two devices",it) { on -> BudsLink.send("dual",if(on) 1 else 0) } }
        Note("Pair another device in its Bluetooth settings. Pause playback on one before starting on the other.")
    }
    if (buds.devices.isNotEmpty()) {
        Section("Connected devices")
        Panel { buds.devices.forEach { Text(it,style=MaterialTheme.typography.bodyLarge) } }
    }
}

@Composable internal fun TouchPage(touches: List<Touch>) {
    val ears = listOf("Left","Right").filter { side -> touches.any { it.label.startsWith(side) } }
    var chosen by rememberSaveable { mutableStateOf("Left") }
    val ear = chosen.takeIf { it in ears } ?: ears.firstOrNull()
    if (ear != null) {
        ChoiceBar(ears,ears.indexOf(ear)) { chosen=ears[it] }
        Panel {
            touches.filter { it.label.startsWith(ear) }.forEach { touch -> TouchRow(touch) }
        }
    }
    val shared = touches.filter { it.label.startsWith("Both") }
    if (shared.isNotEmpty()) {
        Section("Both earbuds")
        Panel { shared.forEach { TouchRow(it) } }
    }
}

@Composable private fun TouchRow(touch: Touch) {
    var expanded by remember(touch.index) { mutableStateOf(false) }
    Box {
        DeviceRow(11,touch.label.substringAfter(" · "),touch.options[touch.function] ?: "Assigned",
            inset=false) { expanded=true }
        DropdownMenu(expanded, { expanded=false }) {
            touch.options.forEach { (id,label) ->
                DropdownMenuItem(text={Text(label)},onClick={
                    expanded=false
                    if (touch.function != id) BudsLink.send("touch:"+touch.index,id)
                },trailingIcon={ if (touch.function == id) Glyph(14,Accent,18) })
            }
        }
    }
}

@Composable
internal fun DeviceEq(buds: BudsState, heading:Boolean=true, openEditor: ((CustomEq?) -> Unit)?=null) {
    if (buds.eq != null) {
        if (heading) Section("Enco Master EQ")
        Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp)).selectableGroup()) {
            Protocol.eqNames.forEach { (index,name) ->
                val active = buds.eq == index && buds.custom.orEmpty().none { it.selected }
                Row(Modifier.fillMaxWidth().selectable(active,role=Role.RadioButton) { if (!active) BudsLink.send("eq",index) }
                    .heightIn(min=60.dp).padding(horizontal=16.dp),
                    horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically) {
                    val tint = if (active) Accent else Muted
                    Canvas(Modifier.size(26.dp)) {
                        val bars = when(index) { 1 -> listOf(19,16,9,6,5); 2 -> listOf(5,9,14,18,11); else -> listOf(7,12,18,12,7) }
                        val u = size.width/26
                        bars.forEachIndexed { i,h ->
                            val x=(3+i*5)*u
                            drawLine(tint,Offset(x,center.y-h*u/2),Offset(x,center.y+h*u/2),2.5f*u,StrokeCap.Round)
                        }
                    }
                    Text(name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,color=if(active) Accent else Ink)
                    RadioButton(active,onClick=null)
                }
            }
        }
    }
    if (openEditor != null) {
        Panel { StudioShortcut { openEditor(null) } }
        buds.custom?.takeIf { it.isNotEmpty() }?.let { presets ->
            EarbudPresets(presets, buds.eq, openEditor)
        }
    }
}
