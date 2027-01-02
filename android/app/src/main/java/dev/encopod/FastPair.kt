package dev.encopod

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.DataInputStream
import java.util.UUID

private val streamId = UUID.fromString("df21fe2c-2515-4fdb-8886-f12c4d67927c")
internal val fastPairId: UUID = UUID.fromString("0000fe2c-0000-1000-8000-00805f9b34fb")
private val streamLock = Mutex()

// The device information stream and the advertising extension use the same
// seven-bit level. A charging bit on an unknown component is not a reading.
private fun cellValues(data:ByteArray): RadioBattery {
    val levels=linkedMapOf<String,Int>()
    val charging=mutableSetOf<String>()
    val names=if (data.size==1) listOf("Device") else listOf("Left","Right","Case")
    for (i in data.indices) {
        val value=data.u(i) and 127
        if (value>100) continue
        levels[names[i]]=value
        if (data.u(i)>=128) charging.add(names[i])
    }
    return RadioBattery("Fast Pair",levels,charging)
}

// A Fast Pair service record (UUID stripped) may contain multiple length/type fields.
internal fun fastPairCells(data:ByteArray): Map<String,Int> {
    if (data.size !in 6..255 || data.u(0) !in listOf(0,0x10)) return emptyMap()
    var at=1
    var hasFilter=false
    var hasSalt=false
    var cells:Map<String,Int>?=null
    while (at<data.size) {
        val header=data.u(at++)
        val count=header ushr 4
        if (count==0 || at+count>data.size) return emptyMap()
        when (header and 15) {
            0,2 -> if (hasFilter) return emptyMap() else hasFilter=true
            1 -> if (hasSalt || count !in 1..2) return emptyMap() else hasSalt=true
            3,4 -> {
                if (cells!=null || count !in listOf(1,3)) return emptyMap()
                cells=cellValues(data.copyOfRange(at,at+count)).cells
            }
        }
        at+=count
    }
    return if (hasFilter && hasSalt) cells.orEmpty() else emptyMap()
}

internal class FastPairInfo {
    var address:String?=null
        private set
    var report=RadioBattery("Fast Pair",emptyMap())
        private set
    val cells get()=report.cells
    val charging get()=report.charging

    fun read(input:DataInputStream) {
        val group=input.readUnsignedByte()
        val code=input.readUnsignedByte()
        val data=input.takeBytes(input.readUnsignedShort())
        if (group!=3) return
        when (code) {
            2 -> if (data.size==6) address=data.joinToString(":") { "%02X".format(it) }.takeIf(::usablePairAddress)
            3 -> if (data.size in 1..3) report=cellValues(data)
        }
    }
}

// Only receive public device information from the selected, bonded media device.
// Android may already own the stream. Keep earlier messages if the connection times out.
@SuppressLint("MissingPermission")
internal suspend fun Context.fastPair(address:String, wantAddress:Boolean=false):FastPairInfo =
    streamLock.withLock { withContext(Dispatchers.IO) {
        val result=FastPairInfo()
        fun ready()=selected==address && ListeningSession.address==address && hasBluetooth() && mediaManager.musicReady(address)
        if (!ready()) return@withContext result
        val device=runCatching { adapter?.bondedDevices?.singleOrNull { it.address==address } }.getOrNull()
            ?: return@withContext result
        val socket=runCatching {
            if (device.bondState!=BluetoothDevice.BOND_BONDED || device.uuids.orEmpty().none { it.uuid==streamId })
                return@withContext result
            device.createRfcommSocketToServiceRecord(streamId)
        }.getOrNull() ?: return@withContext result
        coroutineScope {
            val io=launch(Dispatchers.IO) {
                try {
                    socket.connect()
                    val input=DataInputStream(socket.inputStream.buffered())
                    repeat(12) {
                        if (!isActive || !ready()) return@launch
                        result.read(input)
                        if (result.cells.isNotEmpty() && (!wantAddress || result.address!=null)) return@launch
                    }
                } catch (_:java.io.IOException) { /* Already in use or closed. */ }
                catch (_:RuntimeException) { /* Bluetooth permission or route changed. */ }
            }
            try { withTimeoutOrNull(3200L) { io.join() } }
            finally { runCatching { socket.close() } }
        }
        if (ready()) result else FastPairInfo()
    } }
