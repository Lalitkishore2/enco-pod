package dev.encopod

import androidx.core.content.edit
import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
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
import kotlinx.coroutines.flow.update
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

@Composable internal fun FindTab(state: Status,address: String?, revision: Int,
                                 deviceTitle:String=state.title, refresh: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.prefs
    var ask by remember(address) { mutableStateOf(false) }
    var save by remember(address,revision) { mutableStateOf(prefs.getBoolean("savePlace",false)) }
    var point by remember(address) { mutableStateOf(prefs.getString("point",null)) }
    DisposableEffect(address) {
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
        PanelHeading(2,if (state.audio || address!=null) deviceTitle else "Last connection")
        val last = prefs.getLong("last",0)
        if (!state.audio) Note(if (last > 0) "Last connected · ${date(last)}" else "Connect your device to record the time here.")
        if (state.buds.canFind) {
            if (state.ringing) Action("Stop sound",true) { BudsLink.send("find",0) }
            else Action("Ring both earbuds",true) { ask=true }
        } else if (address != null && state.audio) {
            key(address,deviceTitle) { FindSound(address,deviceTitle) }
        } else Note("Connect your Bluetooth device and select it for media to play a find sound.")
        Action("Open Google Find Hub") { context.external("com.google.android.apps.adm") }
    }
    if (ask && state.buds.canFind) AlertDialog(onDismissRequest={ask=false},title={Text("Take both earbuds out")},
        text={Text("Both earbuds may make a loud sound. Make sure nobody is wearing them. Enco Pod requests a stop after eight seconds. A lost connection may interrupt the stop request.")},
        confirmButton={TextButton({ ask=false; BudsLink.send("find",1) }) {Text("Ring both")}},
        dismissButton={TextButton({ask=false}) {Text("Cancel")}})
    Panel {
        PanelHeading(7,"Last known place")
        Note("Save one phone location while Enco Pod is open and your device is connected. Approximate access is enough. If precise access is already allowed, the saved point can be more accurate.")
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
            Action("Clear location and turn off") {
                prefs.edit { remove("point"); remove("pointTime") }
                setSave(false)
            }
        }
        if (save && context.locationAllowed()) {
            Action("Location settings") { context.settings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
        }
    }
    Panel {
        PanelHeading(11,"Nearby signal")
        Note("Search for 25 seconds using Bluetooth and precise location. A stronger signal can mean you’re closer. Only matched battery readings appear on the Buds tab.")
        if (address != null) key(address,deviceTitle) { Radar(address,state.audio,deviceTitle) } else Note("Select a paired device first.")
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
    Note("Select this device for media. The sound plays for six seconds at your current media volume.")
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

internal fun signalMatches(selected: String, reported: String?, rssi: Int) =
    usablePairAddress(selected) && selected.equals(reported,true) && rssi in -127..-1

// The same bond can reconnect while a scan callback is queued.
internal fun Status.withScannedBattery(session:PairedOutput, current:PairedOutput?, report:RadioBattery):Status {
    if (session!==current || session.title!=deviceName || !usablePairAddress(session.address)) return this
    return withCells(session.address,report.cells,report.charging,report.approximate)
}

@SuppressLint("MissingPermission")
@Composable internal fun Radar(address: String, connected: Boolean, title:String, batteryOnly:Boolean=false,
                               knownCells:Map<String,Int> = emptyMap()) {
    val context = LocalContext.current
    val scope=rememberCoroutineScope()
    val reports=remember(address,title) { NearbyReports(title) }
    var matches by remember { mutableStateOf(emptyList<NearbyReading>()) }
    var candidate by remember { mutableStateOf<String?>(null) }
    var pairedCells by remember(address,title,connected) { mutableStateOf<RadioBattery?>(null) }
    val permissions = if (Build.VERSION.SDK_INT >= 31) locationPermissions + Manifest.permission.BLUETOOTH_SCAN else locationPermissions
    fun allowed() = permissions.all { context.granted(it) } && context.hasBluetooth()
    var scan by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf<Int?>(null) }
    var info by remember { mutableStateOf("") }
    var last by remember { mutableStateOf<String?>(null) }
    var relative by remember { mutableStateOf(false) }
    var linkResponded by remember { mutableStateOf(false) }
    var seen by remember { mutableLongStateOf(0L) }
    var locationOff by remember { mutableStateOf(false) }
    fun start() {
        val manager = context.getSystemService(LocationManager::class.java)
        locationOff = manager == null || !LocationManagerCompat.isLocationEnabled(manager)
        last=null
        level=null
        matches=emptyList()
        candidate=null
        pairedCells=null
        linkResponded=false
        info=when {
            !allowed() -> "Allow Nearby devices and precise location to measure the signal."
            locationOff -> "Turn on Location, then search again."
            runCatching { context.adapter?.isEnabled }.getOrNull()!=true -> "Turn on Bluetooth, then search again."
            else -> ""
        }
        scan=info.isEmpty()
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        start()
    }
    if (scan) {
        LifecycleResumeEffect(address,title,connected) {
            val adapter = context.adapter
            val device = runCatching { adapter?.bondedDevices?.singleOrNull { it.address==address } }.getOrNull()
            val scanner = runCatching { adapter?.bluetoothLeScanner }.getOrNull()
            var active = true
            var discovering = false
            var receiver: BroadcastReceiver? = null
            var gatt: BluetoothGatt? = null
            var linked = false
            var airAddress:String? = null
            var stream:Job?=null
            var bleSeen=0L
            var fallback: Runnable? = null
            val handler = Handler(Looper.getMainLooper())
            val startedAt=SystemClock.elapsedRealtimeNanos()
            val session=ListeningSession.pair?.takeIf { connected && it.address==address && it.title==title }
            fun pairedReport(battery:RadioBattery) {
                if (!active || !scan || context.selected!=address || !allowed() || !usablePairAddress(address)) return
                if (connected && (session==null || session!==ListeningSession.pair)) return
                pairedCells=battery
                if (session!=null) BudsLink.status.update {
                    it.withScannedBattery(session,ListeningSession.pair,battery)
                }
            }
            fun report(id:String?, rssi:Int, link:Boolean=false, advertised:Boolean=false) {
                val valid=if (advertised) advertisementRssi(rssi) && usablePairAddress(address) &&
                    (address.equals(id,true) || airAddress.equals(id,true)) else signalMatches(address,id,rssi)
                if (active && scan && context.selected==address && id!=null && valid) {
                    val now=SystemClock.elapsedRealtime()
                    if (link && now-bleSeen<4500) return
                    if (!link) bleSeen=now
                    level = rssi
                    relative = link
                    last = if(link) "link RSSI $rssi" else "$rssi dBm"
                    info = ""
                    seen = SystemClock.elapsedRealtime()
                }
            }
            val callback = object: ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    if (!active || !scan || !allowed() || context.selected!=address) return
                    val now=SystemClock.elapsedRealtime()
                    val at=result.timestampNanos/1_000_000
                    if (now-at !in 0..4500L || result.dataStatus!=ScanResult.DATA_COMPLETE) return
                    val id=runCatching { result.device.address }.getOrNull() ?: return
                    val record=result.scanRecord
                    val apple=if (reports.apple) record?.getManufacturerSpecificData(76)?.let(::airPodsReport) else null
                    val battery=apple ?: record?.getServiceData(ParcelUuid(fastPairId))?.let(::fastPairCells)
                        ?.takeIf { it.isNotEmpty() }?.let { RadioBattery("Fast Pair",it) }
                    if (address.equals(id,true) || airAddress.equals(id,true)) {
                        report(id,result.rssi,advertised=true)
                        if (battery!=null && result.timestampNanos>=startedAt) pairedReport(battery)
                    } else reports.accept(id,record?.deviceName,result.rssi,at,battery)
                }
                override fun onBatchScanResults(results: MutableList<ScanResult>) {
                    results.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES,it) }
                }
                override fun onScanFailed(errorCode: Int) {
                    if (active && scan && !linked) info="Bluetooth advertising scan unavailable ($errorCode)."
                }
            }
            val poll = object: Runnable {
                override fun run() {
                    if (!active || !scan || !linked || !allowed() || context.selected!=address) return
                    runCatching { gatt?.readRemoteRssi() }
                    handler.postDelayed(this,1200)
                }
            }
            if (device==null || adapter==null || !allowed()) {
                info="Check that this device is still paired and Bluetooth access is allowed."
                scan=false
            } else {
                val type = runCatching { device.type }.getOrNull()
                if (connected) stream=scope.launch {
                    val result=context.fastPair(address,wantAddress=true)
                    if (active && scan && context.selected==address) {
                        airAddress=result.address
                        if (result.cells.isNotEmpty()) pairedReport(result.report)
                    }
                }
                // Even Classic media devices can advertise on a second, private BLE address.
                runCatching {
                    val filters=mutableListOf(ScanFilter.Builder().setDeviceAddress(address).build(),
                        ScanFilter.Builder().setServiceData(ParcelUuid(fastPairId),byteArrayOf()).build())
                    if (title.isNotBlank()) filters+=ScanFilter.Builder().setDeviceName(title).build()
                    if (isModel(title)) filters+=ScanFilter.Builder().setDeviceName("OPPO $MODEL").build()
                    if (reports.apple) filters+=ScanFilter.Builder().setManufacturerData(76,bytes(7,25,1)).build()
                    val settings=ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    if (adapter.isLeExtendedAdvertisingSupported) settings.setLegacy(false)
                    scanner?.startScan(filters,settings.build(),callback)
                }.onFailure { info="Couldn’t start the Bluetooth advertising scan." }
                // Connected devices often stop advertising. Read only the selected bond's link.
                if (connected && !batteryOnly) {
                    val link = object: BluetoothGattCallback() {
                        override fun onConnectionStateChange(client:BluetoothGatt,status:Int,newState:Int) {
                            if (!active || client!==gatt) return
                            linked=status==BluetoothGatt.GATT_SUCCESS && newState==BluetoothProfile.STATE_CONNECTED
                            handler.removeCallbacks(poll)
                            if (linked) poll.run()
                        }
                        override fun onReadRemoteRssi(client:BluetoothGatt,rssi:Int,status:Int) {
                            if (!active || client!==gatt || status!=BluetoothGatt.GATT_SUCCESS) return
                            // Some Classic controllers return a neutral zero or a relative value.
                            // Never turn those into a made-up distance or a full-strength reading.
                            if (rssi in 0..126) linkResponded=true
                            report(client.device.address,rssi,link=true)
                        }
                    }
                    val transport = if (type==BluetoothDevice.DEVICE_TYPE_CLASSIC) BluetoothDevice.TRANSPORT_BREDR
                        else BluetoothDevice.TRANSPORT_LE
                    fun connect(mode:Int) = runCatching {
                        device.connectGatt(context.applicationContext,false,link,mode,BluetoothDevice.PHY_LE_1M_MASK,handler)
                    }.getOrNull()
                    gatt=connect(transport)
                    if (type==BluetoothDevice.DEVICE_TYPE_DUAL) {
                        fallback=Runnable {
                            if (active && scan && last==null && context.selected==address) {
                                handler.removeCallbacks(poll)
                                linked=false
                                runCatching { gatt?.close() }
                                gatt=connect(BluetoothDevice.TRANSPORT_BREDR)
                            }
                        }.also { handler.postDelayed(it,7000) }
                    }
                } else if (!batteryOnly && type!=BluetoothDevice.DEVICE_TYPE_LE) runCatching {
                    // Classic inquiry can interrupt streaming. Avoid starting it during media or a call.
                    val audio=context.mediaManager
                    if (audio.isMusicActive || audio.mode!=android.media.AudioManager.MODE_NORMAL) {
                        info="Pause media and finish calls to search for a disconnected Classic device."
                    } else {
                        val found=object:BroadcastReceiver() {
                            override fun onReceive(c:Context, intent:Intent) {
                                if (intent.action!=BluetoothDevice.ACTION_FOUND) return
                                val remote=IntentCompat.getParcelableExtra(intent,BluetoothDevice.EXTRA_DEVICE,BluetoothDevice::class.java)
                                report(remote?.address,intent.getShortExtra(BluetoothDevice.EXTRA_RSSI,Short.MIN_VALUE).toInt())
                            }
                        }
                        ContextCompat.registerReceiver(context,found,IntentFilter(BluetoothDevice.ACTION_FOUND),
                            ContextCompat.RECEIVER_EXPORTED)
                        receiver=found
                        if (!adapter.isDiscovering) discovering=adapter.startDiscovery()
                    }
                }.onFailure { info="Classic Bluetooth discovery unavailable." }
            }
            onPauseOrDispose {
                active=false
                stream?.cancel()
                reports.clear()
                matches=emptyList()
                candidate=null
                fallback?.let { handler.removeCallbacks(it) }
                handler.removeCallbacks(poll)
                runCatching { gatt?.close() }
                runCatching { scanner?.stopScan(callback) }
                receiver?.let { runCatching { context.unregisterReceiver(it) } }
                if (discovering) runCatching { adapter?.cancelDiscovery() }
                scan=false
            }
        }
        LaunchedEffect(Unit) {
            repeat(25) {
                delay(1000)
                val now=SystemClock.elapsedRealtime()
                if (now-seen > 4500) level=null
                matches=reports.fresh(now)
                if (matches.none { it.id==candidate }) candidate=null
            }
            info=when {
                batteryOnly -> if (pairedCells!=null) "Scan ended." else "No confirmed battery report. Open the case and scan again."
                last!=null -> "Search ended. Last signal $last."
                linkResponded -> "Bluetooth responded without a usable signal level. Try the find sound above."
                connected -> "This connection didn’t report signal strength. Try the find sound above."
                info.isNotEmpty() -> info
                else -> "No matching signal. Open the case or make the device discoverable and try again."
            }
            scan=false
        }
        val selected=matches.firstOrNull { it.id==candidate }
        val signal=level ?: selected?.level
        if (!batteryOnly) {
            val accent = Accent
            val grid = AccentSurface
            Canvas(Modifier.fillMaxWidth().height(122.dp)) {
                val strength = signal?.let { ((it+100)/55f).coerceIn(0f,1f) } ?: 0f
                repeat(4) { i ->
                    drawCircle(if (strength > i/4f) accent else grid, size.height*(.12f+.11f*i),style=Stroke(3.dp.toPx()))
                }
                drawCircle(accent,4.dp.toPx(), Offset(size.width/2,size.height/2))
            }
            Note(signal?.let {
                if (level==null) "Possible match · $it dBm"
                else if(relative) "Link RSSI $it · Look for a rising number as you move."
                else "$it dBm · " + when { it > -55 -> "Strong"; it > -75 -> "Moderate"; else -> "Weak" }
            } ?: if (linkResponded) "Connected. Waiting for a usable signal level…" else "Listening for your pair…")
        } else if (pairedCells==null) Note("Looking for a battery report. Keep the case open near the phone.")
        if ((level==null || pairedCells==null) && matches.isNotEmpty()) {
            Note("Possible matches use a private address. Move your device and watch the signal before choosing. These readings stay separate from your paired device.")
            for ((i,item) in matches.withIndex()) key(item.id) {
                TextButton({ candidate=if (item.id==candidate) null else item.id },Modifier.fillMaxWidth()) {
                    Text((if (item.id==candidate) "✓ " else "") + item.name + " · " + (i+1) + " · " + item.level + " dBm")
                }
            }
            selected?.let {
                Label(it.battery?.let { b -> "Unverified · "+b.label } ?: "No battery data in this signal.")
            }
        }
    }
    pairedCells?.takeUnless { batteryOnly && it.cells.all { (part,level) -> knownCells[part]==level } }
        ?.let { Label("Last paired report · "+it.label) }
    if (info.isNotEmpty()) Note(info)
    if (locationOff) Action("Location settings") { context.settings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
    Action(if(scan) "Stop search" else if (batteryOnly) "Scan for battery" else "Search nearby") {
        if (scan) scan=false else if (allowed()) start() else request.launch(permissions)
    }
}
