package dev.encopod

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect

internal const val SETUP_DONE="initialSetupDone"

internal fun Context.hasBluetoothHardware() =
    packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) ||
        runCatching { adapter!=null }.getOrDefault(false)

@Composable internal fun EncoHome() {
    val context=LocalContext.current
    val updates=(context.applicationContext as EncoApp).directUpdates
    var ready by remember { mutableStateOf(context.prefs.getBoolean(SETUP_DONE,false)) }
    LifecycleResumeEffect(ready) {
        updates?.resume(context,ready)
        onPauseOrDispose { updates?.pause(context) }
    }
    if (ready) Dashboard(updates)
    else PermissionSetup(updates,review=false) {
        context.prefs.edit { putBoolean(SETUP_DONE,true) }
        ready=true
    }
}

@Composable private fun AccessRow(icon:Int,title:String,note:String,action:String?,allow:()->Unit) {
    val large=LocalDensity.current.fontScale>1.15f
    @Composable fun button() {
        OutlinedButton(allow,Modifier.heightIn(min=48.dp).semantics {
            contentDescription="$title, $action"
        },contentPadding=PaddingValues(horizontal=16.dp,vertical=8.dp)) { Text(action.orEmpty()) }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Glyph(icon,Accent,22)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Label(title)
            Text(note,style=MaterialTheme.typography.bodySmall,color=Muted)
            if (large && action!=null) button()
        }
        if (action!=null && !large) button()
    }
}

@Composable internal fun PermissionSetup(updates:AppUpdates?,review:Boolean,finish:()->Unit) {
    val context=LocalContext.current
    val bluetooth=remember { context.hasBluetoothHardware() }
    var revision by remember { mutableIntStateOf(0) }
    var deniedBluetooth by rememberSaveable { mutableStateOf(false) }
    var deniedAlerts by rememberSaveable { mutableStateOf(false) }
    val nearby=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        deniedBluetooth=!it
        revision++
    }
    val alerts=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        deniedAlerts=!it
        revision++
    }
    LifecycleResumeEffect(Unit) {
        revision++
        onPauseOrDispose {}
    }
    val connected=remember(revision) { context.hasBluetooth() }
    val enabled=remember(revision) { connected && runCatching { context.adapter?.isEnabled==true }.getOrDefault(false) }
    val notifications=remember(revision) { context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() }
    fun settings()=context.settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,("package:"+context.packageName).toUri())
    BackHandler { finish() }
    Surface(color=Ice) {
        Column(Modifier.fillMaxSize().backdrop().safeDrawingPadding().padding(horizontal=18.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).widthIn(max=520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top=20.dp,bottom=12.dp),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(14.dp)) {
                if (!review) Portrait(DeviceArt.BUDS)
                Text(if (review) "Permissions" else "Set up Enco Pod",
                    Modifier.semantics { heading() },style=MaterialTheme.typography.headlineLarge,textAlign=TextAlign.Center)
                Text(if (review) "Manage access for this phone." else "Choose what to allow. You can change this later in Setup.",
                    color=Muted,style=MaterialTheme.typography.bodyMedium,textAlign=TextAlign.Center)
                Panel {
                    when {
                        !bluetooth -> PanelHeading(16,"Bluetooth unavailable","You can still explore sound tools.")
                        !connected -> AccessRow(16,"Nearby devices","Show paired earbuds, headphones and speakers.",
                            if (deniedBluetooth) "Settings" else "Allow") {
                            if (deniedBluetooth) settings()
                            else if (Build.VERSION.SDK_INT>=31) nearby.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                        !enabled -> AccessRow(16,"Bluetooth is off","Turn it on to connect your devices.","Settings") {
                            context.settings(Settings.ACTION_BLUETOOTH_SETTINGS)
                        }
                        else -> AccessRow(16,"Nearby devices","Allowed · Ready to connect",if (review) "Settings" else null) { settings() }
                    }
                    HorizontalDivider(color=RuleColor)
                    val ask=Build.VERSION.SDK_INT>=33 && !notifications && !deniedAlerts &&
                        !context.granted(Manifest.permission.POST_NOTIFICATIONS)
                    AccessRow(0,"Battery notifications",
                        if (notifications) "Allowed · Show charge while connected" else "See battery levels and low charge alerts.",
                        when { ask -> "Allow"; notifications && !review -> null; else -> "Settings" }) {
                        if (ask) alerts.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else settings()
                    }
                }
                if (updates!=null) Panel { updates.Preferences(context) }
                Text("Microphone and location access are requested only when you use a feature that needs them.",
                    Modifier.padding(horizontal=8.dp),style=MaterialTheme.typography.bodySmall,color=Muted,textAlign=TextAlign.Center)
            }
            Box(Modifier.widthIn(max=520.dp).padding(vertical=12.dp)) {
                Action(if (review) "Done" else "Continue",true,finish)
            }
        }
    }
}
