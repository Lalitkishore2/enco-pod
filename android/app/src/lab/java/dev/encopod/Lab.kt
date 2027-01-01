package dev.encopod

import android.content.Intent
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Bundle
import kotlinx.coroutines.*

/** Only the lab APK contains this activity. The emulator uses the PC's
 * paired Bluetooth socket for control. It never gets an A2DP audio route. */
class LabActivity : MainActivity() {
    private val relay by lazy { Intent(this,LabService::class.java) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startService(relay)
    }
    override fun onDestroy() {
        if (isFinishing) stopService(relay)
        super.onDestroy()
    }
}

class LabService : BudsService() {
    private var task: Job? = null
    private var link: LocalSocket? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (task?.isActive == true) return START_NOT_STICKY
        task = runMode {
            val socket = LocalSocket()
            link = socket
            try {
                withContext(Dispatchers.IO) {
                    socket.connect(LocalSocketAddress("encopodlab", LocalSocketAddress.Namespace.ABSTRACT))
                }
                BudsLink.status.value = Status(true,true,stage="Reading earbuds…")
                BatteryCare.connected(this@LabService)
                session(socket,socket.inputStream,socket.outputStream)
            } catch (e: Exception) {
                if (currentCoroutineContext().isActive) android.util.Log.w("EncoLab","Relay ended",e)
            } finally {
                runCatching { socket.close() }
                BatteryCare.end(this@LabService)
                if (currentCoroutineContext().isActive) {
                    BudsLink.status.value = Status(stage="Relay closed")
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        runCatching { link?.close() }
        super.onDestroy()
    }
}
