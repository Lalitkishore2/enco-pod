package dev.encopod

import androidx.core.content.edit
import android.Manifest
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.app.NotificationManager
import android.content.*
import android.graphics.drawable.Icon
import androidx.core.net.toUri
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*

private data class TileChoice(val label:String,val icon:Int,val cls:Class<*>,val hint:String)
private val tileChoices = listOf(
    TileChoice("Noise control",R.drawable.tile_noise,NoiseTile::class.java,"Cycle ANC, Transparency and Off."),
    TileChoice("Game mode",R.drawable.tile_game,GameTile::class.java,"Switch low latency on or off."),
    TileChoice("Quick chat",R.drawable.tile_chat,ChatTile::class.java,"Use Transparency for one minute. Tap again to return early."),
    TileChoice("Phone EQ",R.drawable.tile_phone_eq,PhoneEqTile::class.java,"Toggle your ten-band phone effect.")
)

internal fun offersHeyMelody(address:String?, pair:PairedOutput?) =
    pair != null && pair.address == address && (pair.enco || pair.hardware?.brand in listOf("OPPO","OnePlus"))

internal enum class SetupGroup(val title:String, val icon:Int, val hint:String) {
    CONNECTION("Connection",10,"Auto connect, notification and pop-up"),
    BATTERY("Battery & reminders",0,"Low charge, left behind and history"),
    SHORTCUTS("Quick access",3,"Quick Settings and battery widget"),
    APPS("App routines",9,"Game mode and automatic phone EQ"),
    BACKGROUND("Background access",7,"Reconnects and battery use"),
    DETAILS("Diagnostics",13,"Firmware, connection and app details"),
    PRIVACY("Privacy policy",15,"Permissions, local data and deletion")
}

/** Check the actual ROM. A device name alone does not imply that the vendor panel exists. */
internal fun Context.autostartSettings(): Intent? {
    val component = ComponentName("com.miui.securitycenter","com.miui.permcenter.autostart.AutoStartManagementActivity")
    val info = runCatching { packageManager.getActivityInfo(component,0) }.getOrNull() ?: return null
    if (!info.enabled || !info.exported || !info.applicationInfo.enabled) return null
    if (info.permission?.let { !granted(it) } == true) return null
    return Intent().setComponent(component)
}

@Composable internal fun MenuGroup(entries:List<SetupGroup>, open:(SetupGroup)->Unit) {
    Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp))) {
        entries.forEachIndexed { i,entry ->
            if (i!=0) HorizontalDivider(Modifier.padding(start=50.dp,end=16.dp),color=RuleColor)
            DeviceRow(entry.icon,entry.title,hint=entry.hint) { open(entry) }
        }
    }
}

@Composable
internal fun SetupTab(state: Status, address: String?, revision: Int, refresh: () -> Unit, group: SetupGroup?, open: (SetupGroup)->Unit, forget: () -> Unit, pair: PairedOutput? = null, updates:AppUpdates? = null, art:DeviceArt=DeviceArt.BUDS, browseModels:(()->Unit)?=null, permissions:(()->Unit)?=null) {
    if (group==null) {
        AppearancePicker()
        if (permissions!=null) Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp))) {
            DeviceRow(15,"Permissions",hint="Review your setup",click=permissions)
        }
        updates?.Settings(LocalContext.current)
        Section(art.label)
        MenuGroup(listOf(SetupGroup.CONNECTION,SetupGroup.BATTERY,SetupGroup.SHORTCUTS),open)
        if (browseModels!=null) Column(Modifier.fillMaxWidth().glass().clip(RoundedCornerShape(26.dp))) {
            DeviceRow(13,"Browse models",hint="Search by name or filter by support",click=browseModels)
        }
        Section("Phone")
        MenuGroup(listOf(SetupGroup.APPS,SetupGroup.BACKGROUND,SetupGroup.DETAILS,SetupGroup.PRIVACY),open)
        Text("Enco Pod " + BuildConfig.VERSION_NAME + " · Build " + BuildConfig.VERSION_CODE, Modifier.fillMaxWidth().padding(6.dp), textAlign=androidx.compose.ui.text.style.TextAlign.Center,
            color=Muted, style=MaterialTheme.typography.bodySmall)
        return
    }
    val context = LocalContext.current
    val prefs = context.prefs
    val app = ("package:"+context.packageName).toUri()
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    val enabled = remember(revision) { context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() }
    val canOverlay = remember(revision) { Settings.canDrawOverlays(context) }
    val hasUsage = remember(revision) { context.usageGranted() }
    var auto by remember { mutableStateOf(prefs.getBoolean("auto",false)) }
    var popup by remember { mutableStateOf(prefs.getBoolean("popup",false)) }
    var preview by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var soundPicker by remember { mutableStateOf<String?>(null) }
    var rules by remember { mutableStateOf(soundRules(prefs.getStringSet(APP_RULES,null))) }
    var games by remember { mutableStateOf(prefs.getStringSet("games",null).orEmpty()) }
    fun saveGames(value: Set<String>) {
        prefs.edit { putStringSet("games",value) }
        games = value
    }

    fun updateRules(updated: Map<String,String>) {
        prefs.edit { putStringSet(APP_RULES,updated.map { (pkg,profile) -> "$pkg|$profile" }.toSet()) }
        rules=updated
        if (ListeningSession.appProfile.value != null) ListeningSession.applyRoutine(context,null)
    }
    when (group) {
        SetupGroup.PRIVACY -> {
            val sections = remember {
                context.resources.openRawResource(R.raw.privacy).bufferedReader().use { it.readText() }
                    .replace("\r\n","\n").trim().split("\n\n")
            }
            sections.forEach { paragraph ->
                Panel {
                    Label(paragraph.substringBefore('\n'))
                    Note(paragraph.substringAfter('\n'))
                }
            }
            if (BuildConfig.BUILD_TYPE == "store") Panel {
                Label("Optional spoken app names")
                Note("Notification access lets this optional build speak names of apps you select. Your Android text-to-speech engine processes the names. Revoke notification access in system settings to stop.")
            }
            Panel {
                Action("Open app info") { context.settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app) }
                Action("Open support on GitHub") {
                    if (!context.open(Intent(Intent.ACTION_VIEW,"https://github.com/Lalitkishore2/enco-pod/issues".toUri()))) {
                        Toast.makeText(context,"No browser available. See the address above.",Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        SetupGroup.CONNECTION -> {
            Panel {
                Toggle("Connect automatically",auto) {
                    auto = it
                    prefs.edit { putBoolean("auto",it) }
                }
                Note("When your selected pair connects for media, start a background session for battery readings and enabled audio tools. Stop it here or from the notification. With this off, open Enco Pod to reconnect.")
                if (!enabled) {
                    Action("Allow battery notification") {
                        if (Build.VERSION.SDK_INT >= 33 && !context.granted(Manifest.permission.POST_NOTIFICATIONS))
                            notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else context.settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,app)
                    }
                    TextButton({context.settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,app)}) {Text("App settings")}
                } else Note("Notifications allowed")
                if (canOverlay) Toggle("Show connection card",popup) {
                    popup = it
                    prefs.edit { putBoolean("popup",it) }
                } else {
                    Label("Connection card")
                    Note("Allow display over other apps, then turn on the card here. It appears briefly when the phone is unlocked.")
                    Action("Display over other apps") { context.settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,app) }
                }
                TextButton({ preview=true }) { Text("Preview connection card") }
                if (address != null) {
                    Note("Paired device ending " + address.takeLast(5))
                    if (state.audio) Action("End current session") { BatteryCare.end(context); BudsLink.stop() }
                    Note("Forgetting removes this device’s phone mix, playback preferences, app rules and history. Saved curves stay in your library.")
                    Action("Forget in Enco Pod") { forget() }
                }
            }
            if (preview) Dialog(onDismissRequest={ preview=false },properties=DialogProperties(usePlatformDefaultWidth=false)) {
                key(art,state.displayName(pair)) {
                    val card = remember(context) { ConnectCard(context,art,state.displayName(pair)) }
                    AndroidView(
                        factory = { card.preview(state) { preview=false } },
                        modifier = Modifier.padding(16.dp).widthIn(max=368.dp).fillMaxWidth(),
                        update = { card.update(state) }
                    )
                }
            }
        }
        SetupGroup.BATTERY -> {
            BatterySettings(state.audio,state.generic)
        }
        SetupGroup.SHORTCUTS -> {
            Section("Quick Settings")
            Panel {
                fun request(label:String, cls:Class<*>, icon:Int) {
                    if (Build.VERSION.SDK_INT >= 33) runCatching {
                        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                            ComponentName(context,cls),label,Icon.createWithResource(context,icon),
                            context.mainExecutor) { code ->
                            val msg = when (code) {
                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "$label added"
                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "$label is already in Quick Settings"
                                else -> "You can add tiles from Quick Settings → Edit."
                            }
                            Toast.makeText(context,msg,Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { Toast.makeText(context,"Open Quick Settings → Edit.",Toast.LENGTH_LONG).show() }
                }
                tileChoices.filter { !state.generic || it.cls==PhoneEqTile::class.java }.forEachIndexed { i,tile ->
                    if (i != 0) HorizontalDivider(color=RuleColor)
                    Row(Modifier.fillMaxWidth().heightIn(min=58.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Icon(androidx.compose.ui.res.painterResource(tile.icon),null,Modifier.size(24.dp),tint=Accent)
                        Column(Modifier.weight(1f)) {
                            Label(tile.label)
                            Text(tile.hint,color=Muted,style=MaterialTheme.typography.bodySmall)
                        }
                        if (Build.VERSION.SDK_INT >= 33) TextButton(
                            { request(tile.label,tile.cls,tile.icon) },
                            Modifier.semantics { contentDescription="Add ${tile.label} tile" }
                        ) { Text("Add") }
                    }
                }
                Note("Tiles need a live connection. Swipe down and choose Edit in Quick Settings or Control center to add them manually.")
            }
            Section("Battery at a glance")
            Panel {
                Note("For the home screen, touch and hold an empty space and choose Widgets. Battery readings and available controls depend on your device.")
                val widgets = runCatching { AppWidgetManager.getInstance(context)?.takeIf { it.isRequestPinAppWidgetSupported } }.getOrNull()
                if (widgets != null) Action("Add battery widget") {
                    runCatching { widgets.requestPinAppWidget(ComponentName(context,BudsWidget::class.java),null,null) }
                }
            }
        }
        SetupGroup.APPS -> {
            Panel {
                Label("Foreground app access")
                Note("The picker reads names of installed launcher apps. With usage access, active rules check the foreground app every three seconds while connected, even in the background. This switches EQ or Game mode locally. Remove rules or revoke access to stop.")
                if (!hasUsage) Action("Allow usage access") { context.settings(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
                else Note("Usage access allowed")
            }
            Section("Phone EQ by app")
            Panel {
                Note("Pick a sound, then choose its apps. Opening an app uses its sound temporarily, even when regular phone EQ is off. Leaving the app restores your usual EQ.")
                val current by ListeningSession.appProfile.collectAsState()
                current?.let { Note("Running · ${it.name}") }
                val all=ListeningPolicy.presets.keys
                rules.values.distinct().sortedBy(::routineTitle).forEach { name ->
                    val count=rules.values.count { it==name }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Label(routineTitle(name))
                            Note(if (count==1) "1 app" else "$count apps")
                        }
                        TextButton({soundPicker=name}) { Text("Edit") }
                        TextButton({updateRules(rules.filterValues { it!=name })}) { Text("Remove") }
                    }
                }
                Action("Assign a sound") { soundPicker="" }
                if (soundPicker=="") AlertDialog(onDismissRequest={soundPicker=null},title={Text("Choose a sound")},
                    text={
                        val groups=remember(context) { context.routineOptions() }
                        LazyColumn(Modifier.heightIn(max=400.dp)) {
                            item { Note("Custom routines keep a copy of the sound. Assign it again to use later edits.") }
                            groups.forEach { (group,mixes) ->
                                item { Label(group) }
                                items(mixes) { curve ->
                                    TextButton({soundPicker=curve.routineKey()},Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                                        Text(curve.name)
                                    }
                                }
                            }
                            item { Label("Built-in sounds") }
                            items(all.toList()) { name ->
                                TextButton({soundPicker=name},Modifier.fillMaxWidth().heightIn(min=48.dp)) { Text(name) }
                            }
                        }
                    }, confirmButton={TextButton({soundPicker=null}) {Text("Cancel")}})
                soundPicker?.takeIf { it.isNotBlank() }?.let { name ->
                    GamePicker(rules.filterValues { it==name }.keys, { selected ->
                        val next=rules.filterValues { it!=name }.toMutableMap()
                        selected.forEach { next[it]=name }
                        updateRules(next)
                        soundPicker=null
                    }, {soundPicker=null}, "Apps for ${routineTitle(name)}",rules.mapValues { routineTitle(it.value) })
                }
            }
            if (!state.generic) {
            Section("Auto game mode")
            Panel {
                Note("Request low latency for selected games and return to your previous setting afterward. Manual changes take priority.")
                Action(if (games.isEmpty()) "Choose games" else "Selected apps · " + games.size) { picker = true }
                if (games.isNotEmpty()) TextButton({ saveGames(emptySet()) }) { Text("Clear selection") }
            }
            if (picker) GamePicker(games, { saveGames(it); picker = false }, { picker = false })
            }
        }
        SetupGroup.BACKGROUND -> {
            val autostart = remember(revision) { context.autostartSettings() }
            val restricted = remember(revision) {
                context.getSystemService(android.app.ActivityManager::class.java).isBackgroundRestricted
            }
            Panel {
                Label(if (restricted) "Background use restricted" else "Automatic reconnect")
                Note("Turn on Connect automatically in Connection. If the card or notification stops appearing, check background battery use in App info.")
                if (autostart != null) {
                    Label("Background autostart")
                    Note("On HyperOS or MIUI, allow Enco Pod to start in the background. If sessions still stop, choose No restrictions under Battery saver.")
                    Action("Open autostart settings") {
                        if (!context.open(autostart)) context.settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,app)
                    }
                }
                Note("Allowing background use can increase battery consumption. Setting names vary by device.")
                Action("Enco Pod app info") { context.settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,app) }
                Action("Battery optimization") { context.settings(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }
            }
        }
        SetupGroup.DETAILS -> {
            Panel {
                val b = state.buds
                Label(state.stage)
                val hardware = state.takeIf { it.audio && it.generic && it.batteryAddress == address &&
                    pair != null && pair.address == address && pair.title == it.deviceName }
                if (state.generic) Note(state.batterySummary ?: "Battery readings depend on what Android or the connected device reports.")
                else Note("Firmware  " + (b.firmware ?: "Unavailable") + "\nProduct  " + (b.product ?: "Unavailable") +
                    "\nValid control frames  " + state.frames)
                hardware?.hardwareDetail?.let { Note(it) }
                val responses = listOfNotNull(
                    "Battery".takeIf { state.batterySummary!=null || b.left != null || b.right != null || b.case != null },
                    "Noise control".takeIf { b.noise != null }, "Game mode".takeIf { b.game != null },
                    "Dual connection".takeIf { b.dual != null }, "EQ".takeIf { b.eq != null },
                    "Custom EQ".takeIf { b.custom != null }, "Gestures".takeIf { b.touches.isNotEmpty() },
                    "Chime".takeIf { b.canFind })
                b.custom?.let { list ->
                    val active=b.activePreset?.shortTitle() ?: Protocol.eqNames[b.eq]
                    Note("Earbud EQ   ${active ?: "Unknown"}\nSaved slots   ${list.size} of 3")
                }
                val phone by ListeningSession.eqMessage.collectAsState()
                phone?.let { Note("Phone EQ   $it") }
                // The clipboard report below deliberately excludes device-specific details and setting names.
                val visibleResponses = responses + hardware?.hardwareSettings.orEmpty()
                Note(if (state.generic && visibleResponses.isEmpty()) "Phone sound controls are available. Check battery on the Buds screen."
                    else if (visibleResponses.isEmpty()) "No hardware readings yet. Connect for media audio and close other earbud apps." else
                    "Reported this session\n" + visibleResponses.joinToString(" · "))
                state.issue?.let { Note(it) }
                var failure by remember { mutableStateOf(context.prefs.getString(LAST_FAILURE, null)) }
                failure?.let {
                    Label("Last app error")
                    Note(it)
                    TextButton(onClick = {
                        context.prefs.edit { remove(LAST_FAILURE) }
                        failure = null
                    }) { Text("Clear error") }
                }
                val report = listOf("Enco Pod ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", state.stage,
                    "Product " + (b.product ?: "unknown"),"Firmware " + (b.firmware ?: "unknown"),
                    "Frames " + state.frames, "Features " + responses.joinToString(),state.issue.orEmpty(),failure.orEmpty())
                    .joinToString("\n").trim()
                Action("Copy diagnostics") {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Enco Pod",report))
                    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context,"Copied",Toast.LENGTH_SHORT).show()
                }
                if (offersHeyMelody(address,pair)) {
                    Action("Open HeyMelody") { context.external("com.heytap.headset") }
                    Note("End the current session before opening HeyMelody for earbud firmware updates.")
                }
                var license by remember { mutableStateOf(false) }
                TextButton({ license = true }) { Text("Manrope font license") }
                if (license) AlertDialog(onDismissRequest={ license=false },title={ Text("Manrope") },
                    text={
                        val text = remember { context.resources.openRawResource(R.raw.manrope_license).bufferedReader().use { it.readText() } }
                        LazyColumn { item { Note(text) } }
                    },confirmButton={TextButton({ license=false }) {Text("Close")}})
            }
        }
    }
}

@Composable private fun GamePicker(current: Set<String>, save: (Set<String>) -> Unit, close: () -> Unit, title:String="Choose games", assignments:Map<String,String>?=null) {
    var selected by remember { mutableStateOf(current) }
    val context=LocalContext.current
    val pm = context.packageManager
    var options by remember { mutableStateOf<List<Pair<String,String>>?>(null) }
    var search by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        options = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
                    .filter { it.activityInfo.packageName!=context.packageName }
                    .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                    .distinctBy { it.first }.sortedBy { it.second.lowercase() }
            }.getOrDefault(emptyList())
        }
    }
    AlertDialog(onDismissRequest=close,title={Text(title)},text={
        Column {
            if (assignments!=null) Note("Each app gets one sound. Saving replaces any previous assignment for selected apps.")
            OutlinedTextField(search,{search=it},label={Text("Search apps")},singleLine=true)
            val matching=remember(options,search) {
                options.orEmpty().filter { it.second.contains(search.trim(),true) }
            }
            when {
                options == null -> LinearProgressIndicator()
                options.isNullOrEmpty() -> Note("No other apps are available to choose.")
                matching.isEmpty() -> Note("No matching apps. Try a different name.")
            }
            LazyColumn(Modifier.heightIn(max=350.dp)) {
                items(matching,key={it.first}) { (pkg,label) ->
                    Toggle(label+(assignments?.get(pkg)?.let { " · $it" } ?: ""),pkg in selected) { selected = if (it) selected+pkg else selected-pkg }
                }
            }
        }
    },confirmButton={TextButton({save(selected)}) {Text("Save")}},dismissButton={TextButton(close){Text("Cancel")}})
}
