package dev.encopod

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import java.io.DataInputStream
import java.util.UUID

private val airohaService = UUID.fromString("00000000-0000-0000-0099-aabbccddeeff")

@SuppressLint("MissingPermission")
private suspend fun Context.readSkull(
    pair: PairedOutput, previous: SkullMode?, next: SkullMode?
): List<SkullMode> = withContext(Dispatchers.IO) {
    val operation = currentCoroutineContext()
    fun ready() = operation.isActive && pair.address == selected &&
        pair.address == ListeningSession.address && hasBluetooth() && mediaManager.musicReady(pair.address)
    if (!pair.skullControls || !ready()) return@withContext emptyList()
    val device = bondedAudioCandidates().singleOrNull { it.address == pair.address }
        ?: return@withContext emptyList()
    if (device.uuids?.none { it.uuid == airohaService } != false ||
        device.pairedOutput(mediaManager.attachedOutputs()).let { !it.skullControls || it.skullModel != pair.skullModel })
        return@withContext emptyList()

    val socket = device.createRfcommSocketToServiceRecord(airohaService)
    // Closing the socket unblocks a stalled connect/read, including on navigation and calls.
    val readings = mutableListOf<SkullMode>()
    coroutineScope {
        val io = launch(Dispatchers.IO) {
            try {
                socket.connect()
                val link = SkullLink(DataInputStream(socket.inputStream.buffered()),
                    socket.outputStream) { ready() && device.bondState == BluetoothDevice.BOND_BONDED }
                if (previous != null && next != null) {
                    link.change(previous,next)?.let(readings::add)
                } else {
                    for (module in 5..6) link.read(module)?.let(readings::add)
                }
            } catch (_: java.io.IOException) {
                // Keep completed readings from this request if the other module didn't reply.
            } catch (_: RuntimeException) {
                readings.clear()
            }
        }
        try { withTimeoutOrNull(6500) { io.join() } }
        finally { runCatching { socket.close() } }
    }
    if (ready()) readings else emptyList()
}

@Composable
internal fun SkullControls(pair: PairedOutput, ready: Boolean) {
    Panel {
        Label("Earbud controls · Beta")
        if (pair.skullModel == "sesh anc") {
            Note("With both buds connected, hold either for 3 seconds to cycle ANC, Off and Stay-Aware.")
        }
        if (!ready) {
            Note("Use these buds for music outside a call to check noise and game modes.")
            return@Panel
        }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var readings by remember { mutableStateOf(emptyList<SkullMode>()) }
        var message by remember { mutableStateOf<String?>(null) }
        var job by remember { mutableStateOf<Job?>(null) }
        LifecycleResumeEffect(pair.address) {
            onPauseOrDispose {
                job?.cancel()
                job = null
                readings = emptyList()
                message = null
            }
        }
        fun checkModes(previous: SkullMode? = null, next: SkullMode? = null) {
            if (job != null) return
            message = null
            job = scope.launch {
                val result = try { context.readSkull(pair,previous,next) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { emptyList() }
                ensureActive()
                readings = if (next == null) result else readings.filter { it.module != next.module } + result
                message = when {
                    next != null && next !in result -> "Change unconfirmed. Check the buds and refresh."
                    next != null -> "Confirmed by the earbuds."
                    result.isEmpty() -> "No compatible reply. Close the Skullcandy app and try again. Phone settings still work."
                    result.size == 1 -> "Only one setting replied."
                    else -> null
                }
                job = null
            }
        }
        for (mode in readings.sortedBy { it.module }) {
            if (mode.module == 5) {
                Label("Noise control")
                val options = SkullMode.entries.filter { it.module == 5 }
                PhoneTabs(options.map { it.label },options.indexOf(mode)) {
                    if (mode != options[it]) checkModes(mode,options[it])
                }
            } else {
                Toggle("Game mode",mode == SkullMode.GAME_ON) {
                    checkModes(mode,if (it) SkullMode.GAME_ON else SkullMode.GAME_OFF)
                }
            }
        }
        if (readings.isNotEmpty()) Note("Changes can trigger a voice prompt. Refresh after using the earbud buttons.")
        message?.let { Note(it) }
        if (job != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else Action(if (readings.isEmpty()) "Read earbud settings" else "Refresh earbud settings") { checkModes() }
    }
}
