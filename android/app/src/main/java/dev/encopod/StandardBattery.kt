package dev.encopod

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.util.UUID
import kotlinx.coroutines.flow.update

internal fun standardLevel(bytes: ByteArray?): Int? =
    bytes?.singleOrNull()?.let { it.toInt() and 255 }?.takeIf { it <= 100 }

private val serviceId = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
private val levelId = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

// Only the selected bonded device and the standard read-only Battery Level characteristic.
@SuppressLint("MissingPermission")
private suspend fun Context.batteryLevel(address: String): Int? {
    if (!hasBluetooth() || address != selected || address != ListeningSession.address) return null
    val device = adapter?.bondedDevices?.singleOrNull { it.address == address } ?: return null
    if (device.type == BluetoothDevice.DEVICE_TYPE_CLASSIC) return null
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
    val gatt=device.connectGatt(applicationContext,false,callback,BluetoothDevice.TRANSPORT_LE) ?: return null
    return try { withTimeoutOrNull(8000) { result.await() } } finally {
        result.cancel()
        runCatching { gatt.close() }
    }
}

@Composable
internal fun StandardBattery(state: Status, address: String?) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember(address) { mutableStateOf(false) }
    var checked by remember(address) { mutableStateOf(false) }
    val level=state.standardBattery
    if (level!=null) Label("Battery · $level%")
    if (checked && level==null && !busy) Note("No battery level returned. Android may show it in Bluetooth settings.")
    TextButton(enabled=!busy && address!=null,onClick={
        if (address==null || busy) return@TextButton
        busy=true
        scope.launch {
            try {
                val reading=try { context.batteryLevel(address) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                if (address==context.selected && address==ListeningSession.address) {
                    BudsLink.status.update { if(it.generic) it.copy(standardBattery=reading) else it }
                    checked=true
                }
            } finally { busy=false }
        }
    }) { Text(if (busy) "Reading battery…" else if(level==null) "Check battery" else "Refresh battery") }
}
