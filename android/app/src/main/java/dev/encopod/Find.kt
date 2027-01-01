package dev.encopod

import androidx.core.content.edit
import android.Manifest
import android.bluetooth.le.*
import android.content.Context
import android.location.LocationManager
import androidx.core.net.toUri
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import java.util.Locale
import kotlin.math.*

private val locationPermissions = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION)
private fun Context.locationAllowed() = granted(Manifest.permission.ACCESS_COARSE_LOCATION) || granted(Manifest.permission.ACCESS_FINE_LOCATION)

@Composable
internal fun RememberPlace(address: String?, connected: Boolean, revision: Int) {
    val context = LocalContext.current
    LifecycleResumeEffect(address,connected,revision) {
        val prefs = context.prefs
        val cancel = CancellationSignal()
        if (address != null && connected && context.locationAllowed() && prefs.getBoolean("savePlace",false)) {
            val manager = context.getSystemService(LocationManager::class.java)
            try {
                val providers = if (context.granted(Manifest.permission.ACCESS_FINE_LOCATION))
                    listOf(LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER)
                else listOf(LocationManager.NETWORK_PROVIDER)
                val provider = providers
                    .firstOrNull { manager.isProviderEnabled(it) }
                if (provider != null && context.locationAllowed()) {
                    LocationManagerCompat.getCurrentLocation(manager,provider,cancel,context.mainExecutor) { point ->
                        if (point != null && !cancel.isCanceled && address == context.selected && BudsLink.status.value.audio &&
                            prefs.getBoolean("savePlace",false)) {
                            val coords = String.format(Locale.ROOT,"%.5f,%.5f",point.latitude,point.longitude)
                            prefs.edit { putString("point",coords); putLong("pointTime",point.time) }
                        }
                    }
                }
            } catch (_: SecurityException) { cancel.cancel() }
        }
        onPauseOrDispose { cancel.cancel() }
    }
}

@Composable internal fun FindTab(state: Status,address: String?, revision: Int, refresh: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.prefs
    var ask by remember(address) { mutableStateOf(false) }
    var save by remember(revision) { mutableStateOf(prefs.getBoolean("savePlace",false)) }
    var point by remember { mutableStateOf(prefs.getString("point",null)) }
    DisposableEffect(Unit) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,_ -> point=prefs.getString("point",null) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    fun setSave(on: Boolean) {
        save=on
        prefs.edit { putBoolean("savePlace",on) }
        refresh()
    }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        setSave(context.locationAllowed())
    }
    Panel {
        Label(if (state.audio) "Connected to this phone" else "Last connection")
        val last = prefs.getLong("last",0)
        if (!state.audio) Note(if (last > 0) date(last) else "Connect your pair to record the time here.")
        if (state.buds.canFind) {
            if (state.ringing) Action("Stop sound",true) { BudsLink.send("find",0) }
            else Action("Ring both earbuds",true) { ask=true }
        } else if (address != null && state.audio) {
            key(address) { FindSound(address,state.title) }
        } else Note("Connect your Bluetooth device and select it for media to play a find sound.")
        Action("Open Google Find Hub") { context.external("com.google.android.apps.adm") }
    }
    if (ask && state.buds.canFind) AlertDialog(onDismissRequest={ask=false},title={Text("Take both earbuds out")},
        text={Text("Both earbuds may make a loud sound. Make sure nobody is wearing them. Enco Pod requests a stop after eight seconds. A lost connection may interrupt the stop request.")},
        confirmButton={TextButton({ ask=false; BudsLink.send("find",1) }) {Text("Ring both")}},
        dismissButton={TextButton({ask=false}) {Text("Cancel")}})
    Panel {
        Label("Last known place")
        Note("Save one phone location while Enco Pod is open and the buds are connected. Approximate access is enough. If precise access is already allowed, the saved point can be more accurate.")
        Toggle("Save on this phone",save && context.locationAllowed()) {
            if (it && !context.locationAllowed()) location.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)) else setSave(it)
        }
        point?.let { coords ->
            Note(date(prefs.getLong("pointTime",0)) + "\n" + coords)
            Note("Opening a map sends these coordinates to your chosen maps app.")
            Action("Open in maps") {
                if (!context.open(Intent(Intent.ACTION_VIEW,("geo:"+coords+"?q="+coords).toUri()))) {
                    android.widget.Toast.makeText(context,"No map app found.",android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            TextButton({
                prefs.edit { remove("point"); remove("pointTime") }
                setSave(false)
            }) {Text("Clear location and turn off")}
        }
        if (save && context.locationAllowed()) {
            Action("Location settings") { context.settings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
        }
    }
    Panel {
        Label("Nearby signal")
        Note("Nearby search uses Bluetooth scanning and precise location access to estimate proximity from signal strength for 25 seconds. It does not save scan results. Private addresses or a closed case can hide the buds.")
        if (address != null) Radar(address) else Note("Select a paired device first.")
    }
}

// Two short ascending chirps each second, starting softly. Never raise system volume.
internal fun locatorSamples(): ShortArray {
    val rate = AuditionNoise.RATE
    val pulse = rate / 5
    return ShortArray(6*rate) { i ->
        val part = i % rate
        val offset = if (part >= rate/3) part-rate/3 else part
        if (offset >= pulse) 0 else {
            val hz = if (part >= rate/3) 1560 else 1040
            val ramp = minOf(offset,pulse-1-offset,rate/60).toDouble() / (rate/60)
            val volume = 1800 + (i/rate)*1100
            (volume*ramp*sin(2*PI*hz*offset/rate)).roundToInt().toShort()
        }
    }
}

@Composable internal fun FindSound(address: String, name: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    fun stop() {
        job?.cancel()
        job = null
        ask = false
    }
    LifecycleResumeEffect(address) { onPauseOrDispose { stop() } }
    Note("Use $name as your media output. The sound plays for six seconds at your current media volume.")
    if (job != null) Action("Stop sound",true) { stop() }
    else Action("Play find sound",true) { ask = true }
    message?.let { Note(it) }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Play sound on $name?") },
        text = { Text("Remove headphones and earbuds first. Make sure nobody is wearing them and check your media volume. The sound gets louder over six seconds.") },
        dismissButton = { TextButton({ ask=false }) { Text("Cancel") } },
        confirmButton = {
            TextButton({
                ask = false
                message = null
                if (job != null) return@TextButton
                job = scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            check(context.hasBluetooth() && address == context.selected)
                            withTimeout(8500) { playSample(context.mediaManager,address,locatorSamples(),locator=true) }
                        }
                        message = "Find sound finished."
                    } catch (_: Exception) {
                        ensureActive()
                        message = "Check the media output and volume, then try again outside a call."
                    } finally {
                        if (job === coroutineContext.job) job = null
                    }
                }
            }) { Text("Play sound") }
        }
    )
}

@Composable private fun Radar(address: String) {
    val context = LocalContext.current
    val permissions = if (Build.VERSION.SDK_INT >= 31) locationPermissions + Manifest.permission.BLUETOOTH_SCAN else locationPermissions
    fun allowed() = permissions.all { context.granted(it) } && context.hasBluetooth()
    var scan by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf<Int?>(null) }
    var info by remember { mutableStateOf("") }
    var seen by remember { mutableLongStateOf(0L) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (allowed()) scan = true else info="Signal search needs Nearby devices and precise location."
    }
    if (scan) {
        LifecycleResumeEffect(address) {
            val scanner = runCatching { context.adapter?.bluetoothLeScanner }.getOrNull()
            val callback = object: ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    if (scan && result.device.address.equals(address,true) && result.rssi in -127..-1) {
                        level = result.rssi
                        seen = android.os.SystemClock.elapsedRealtime()
                    }
                }
                override fun onScanFailed(errorCode: Int) { info="Bluetooth scan failed ($errorCode).";scan=false }
            }
            val filter = ScanFilter.Builder().setDeviceAddress(address).build()
            info=""
            level=null
            try {
                if (!allowed() || scanner == null) error("No scanner")
                scanner.startScan(listOf(filter),ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),callback)
            } catch (_: SecurityException) { info="Nearby devices access is required.";scan=false }
            catch (_: IllegalStateException) { info="Turn on Bluetooth and location, then try again.";scan=false }
            onPauseOrDispose {
                try { scanner?.stopScan(callback) } catch (_: SecurityException) { /* Permission revoked. */ }
                catch (_: IllegalStateException) { /* Bluetooth switched off. */ }
                scan=false
            }
        }
        LaunchedEffect(Unit) {
            repeat(25) {
                delay(1000)
                if (android.os.SystemClock.elapsedRealtime()-seen > 4500) level=null
            }
            info=if (level == null) "No recent signal from the selected address." else "Search ended."
            scan=false
        }
        val accent = Accent
        val grid = AccentSurface
        Canvas(Modifier.fillMaxWidth().height(122.dp)) {
            val strength = level?.let { ((it+100)/55f).coerceIn(0f,1f) } ?: 0f
            repeat(4) { i ->
                drawCircle(if (strength > i/4f) accent else grid, size.height*(.12f+.11f*i),style=Stroke(3.dp.toPx()))
            }
            drawCircle(accent,4.dp.toPx(), Offset(size.width/2,size.height/2))
        }
        Note(level?.let { "$it dBm · " + when { it > -55 -> "Strong"; it > -75 -> "Moderate"; else -> "Weak" } } ?: "Listening for your pair…")
    }
    if (info.isNotEmpty()) Note(info)
    Action(if(scan) "Stop search" else "Search nearby") {
        if (scan) scan=false else if (allowed()) scan=true else request.launch(permissions)
    }
}
