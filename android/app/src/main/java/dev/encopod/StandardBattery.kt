package dev.encopod

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.*
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import java.util.UUID
import kotlinx.coroutines.flow.update

internal fun standardLevel(bytes: ByteArray?): Int? =
    bytes?.singleOrNull()?.let { it.toInt() and 255 }?.takeIf { it <= 100 }

internal fun Status.withSystemLevel(address: String, level: Int): Status {
    if (!audio || !generic || address != batteryAddress || level !in -1..100) return this
    return copy(standardBattery=level.takeIf { it >= 0 },batteryStale=batteryStale && hardwareBattery.isNotEmpty())
}

internal fun Status.withCells(address:String, levels:Map<String,Int>, charging:Set<String> = emptySet(), approximate:Boolean=false):Status {
    if (!audio || !generic || address != batteryAddress) return this
    val valid=levels.filterValues { it in 0..100 }
    return copy(hardwareBattery=valid,hardwareCharging=charging.intersect(valid.keys),batteryStale=false,
        hardwareApproximate=approximate && valid.isNotEmpty())
}

internal fun Status.afterBatteryPoll(address:String,cells:Map<String,Int>,level:Int?,charging:Set<String> = emptySet()):Status {
    if (!audio || !generic || batteryAddress!=address) return this
    return when {
        cells.isNotEmpty() -> withCells(address,cells,charging)
        level!=null -> withCells(address,emptyMap()).withSystemLevel(address,level)
        hardwareBattery.isNotEmpty() -> copy(batteryStale=true)
        else -> this
    }
}

// Android's Bluetooth process can announce Classic headset battery changes.
// This optional broadcast is not sticky. Do not use hidden BluetoothDevice methods.
internal class BatteryReceiver : BroadcastReceiver() {
    private val action = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
    fun listen(context: Context) {
        runCatching {
            ContextCompat.registerReceiver(context,this,IntentFilter(action),
                "android.permission.BLUETOOTH_PRIVILEGED",null,ContextCompat.RECEIVER_EXPORTED)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != action || !context.hasBluetooth()) return
        runCatching {
            val device = IntentCompat.getParcelableExtra(intent,BluetoothDevice.EXTRA_DEVICE,BluetoothDevice::class.java)
                ?: return
            val address = device.address
            if (address != context.selected || address != ListeningSession.address) return
            val level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL",Int.MIN_VALUE)
            BudsLink.status.update { it.withSystemLevel(address,level) }
        }
    }
}

private val serviceId = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
private val levelId = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

// Only the selected bonded device and the standard read-only Battery Level characteristic.
@SuppressLint("MissingPermission")
private suspend fun Context.batteryLevel(address: String): Int? {
    if (!hasBluetooth() || address != selected || address != ListeningSession.address) return null
    val device = adapter?.bondedDevices?.singleOrNull { it.address == address } ?: return null
    val transport = if (device.type == BluetoothDevice.DEVICE_TYPE_CLASSIC) {
        if (device.uuids.orEmpty().none { it.uuid == serviceId }) return null
        BluetoothDevice.TRANSPORT_BREDR
    } else BluetoothDevice.TRANSPORT_LE
    val result = CompletableDeferred<Int?>()
    val callback = object: BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt,status: Int,newState: Int) {
            if (result.isCompleted) return
            if (status!=BluetoothGatt.GATT_SUCCESS || newState!=BluetoothProfile.STATE_CONNECTED ||
                !runCatching { gatt.discoverServices() }.getOrDefault(false)) result.complete(null)
        }
        override fun onServicesDiscovered(gatt: BluetoothGatt,status: Int) {
            if (result.isCompleted) return
            val ok=runCatching {
                val battery=gatt.getService(serviceId)?.getCharacteristic(levelId)
                status==BluetoothGatt.GATT_SUCCESS && battery!=null &&
                    battery.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0 &&
                    gatt.readCharacteristic(battery)
            }.getOrDefault(false)
            if (!ok) result.complete(null)
        }
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic,
                                          value: ByteArray, status: Int) {
            result.complete(if (status==BluetoothGatt.GATT_SUCCESS && characteristic.uuid==levelId) standardLevel(value) else null)
        }
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic,status: Int) {
            if (Build.VERSION.SDK_INT<33) result.complete(if (status==BluetoothGatt.GATT_SUCCESS &&
                characteristic.uuid==levelId) standardLevel(characteristic.value) else null)
        }
    }
    val gatt=device.connectGatt(applicationContext,false,callback,transport) ?: return null
    return try { withTimeoutOrNull(8000) { result.await() } } finally {
        result.cancel()
        runCatching { gatt.close() }
    }
}

@Composable
internal fun StandardBattery(state: Status, address: String?, pair: PairedOutput?, ready: Boolean, listed:ListedModel?=null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(address) { mutableStateOf(false) }
    var refresh by remember(address) { mutableIntStateOf(0) }
    val profile = remember(pair,ready) { if (ready) pair?.hardware else null }
    var initial by remember(pair,ready) { mutableStateOf<HardwareResult?>(null) }
    LifecycleResumeEffect(address to ready,profile,refresh) {
        val check = scope.launch {
            if (address == null) return@launch
            initial=null
            var first=true
            while (isActive && address == context.selected && address == ListeningSession.address) {
                busy = true
                try {
                    val previous=BudsLink.status.value.hardwareBattery
                    val full=first && profile?.supportsSettings==true
                    val result = if (profile != null && pair != null) {
                        try { context.readHardware(pair,profile,null,batteryOnly=!full) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { HardwareResult() }
                    } else null
                    if (full) {
                        initial=result
                        if (result!=null && pair!=null && context.selected==address && ListeningSession.address==address) {
                            BudsLink.status.update { it.withHardwareReport(address,pair.title,result.reply) }
                        }
                    }
                    var reading=result?.reply
                    // Skullcandy uses a separate exchange for battery. Show controls immediately.
                    if (first && profile?.brand=="Skullcandy" && pair!=null && result?.reason==null) {
                        reading=try { context.readHardware(pair,profile,null,batteryOnly=true).reply }
                            catch (e:CancellationException) { throw e }
                            catch (_:Exception) { null }
                    }
                    val fallback=if (ready && reading?.battery.isNullOrEmpty()) context.fastPair(address).report else null
                    val cells=fallback?.cells ?: reading?.battery.orEmpty()
                    val charging=fallback?.charging ?: reading?.charging.orEmpty()
                    val level = if (cells.isEmpty()) try { context.batteryLevel(address) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { null }
                    else null
                    ensureActive()
                    if (context.selected == address && ListeningSession.address == address) {
                        BudsLink.status.update {
                            when {
                                !ready -> if (level==null) it else it.withSystemLevel(address,level)
                                cells.isEmpty() && it.hardwareBattery!=previous -> it
                                else -> it.afterBatteryPoll(address,cells,level,charging)
                            }
                        }
                    }
                    first=false
                } finally { busy = false }
                delay(120_000)
            }
        }
        onPauseOrDispose { check.cancel() }
    }
    Panel {
        val parts=state.batteryParts()
        val missing=parts.isEmpty()
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (missing) Label(if (busy) "Reading battery…" else "Battery unavailable")
                else PanelHeading(0,"Battery")
            }
            TextButton(enabled=!busy && address!=null,onClick={ refresh++ },
                modifier=Modifier.weight(1f).wrapContentWidth(Alignment.End)) {
                Text(if (busy) "Checking…" else if (missing) "Check battery" else "Refresh battery")
            }
        }
        BatteryStrip(parts)
        if (state.batteryStale) Note("Last reported levels. The device didn’t send a new reading.")
        if (state.hardwareApproximate || profile?.brand=="soundcore" && state.hardwareBattery.isNotEmpty()) {
            Note("Battery levels are estimates based on the charge steps your device reports.")
        }
        val hasCase = pair?.speaker!=true && listed?.separateBuds!=false
        if (!busy && missing) {
            Note(if (hasCase) "Open the case near your phone. Some devices report battery only when the level changes."
                 else "Keep the device awake and connected. Some models report battery only when the level changes.")
            TextButton({ context.settings(Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text("Check in Android settings") }
        }
        if (hasCase && address!=null && (state.hardwareBattery["Left"]==null || state.hardwareBattery["Right"]==null)) {
            key(address) { Radar(address,state.audio,state.title,batteryOnly=true,knownCells=state.hardwareBattery) }
        }
    }
    if (pair!=null) key(pair.address,pair.title) { HardwareControls(pair,ready,initial,busy && initial==null,listed?.separateBuds!=false) }
}
