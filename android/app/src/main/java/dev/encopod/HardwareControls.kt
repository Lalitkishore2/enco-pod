package dev.encopod

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.DataInputStream

internal data class HardwareResult(val reply: BudReply = BudReply(), val reason: String? = null)
private val controlSocket = Mutex()

@SuppressLint("MissingPermission")
internal suspend fun Context.readHardware(
    pair: PairedOutput, profile: HardwareProfile, change: BudChange?, batteryOnly: Boolean = false,
    settingsOnly: Boolean = false
): HardwareResult = controlSocket.withLock { withContext(Dispatchers.IO) {
    val operation = currentCoroutineContext()
    fun ready() = operation.isActive && selected == pair.address && ListeningSession.address == pair.address &&
        hasBluetooth() && mediaManager.musicReady(pair.address)
    val lost = HardwareResult(reason="Choose this device for music and try again outside a call.")
    if (!ready()) return@withContext lost
    val device = bondedAudioCandidates().singleOrNull { it.address == pair.address } ?: return@withContext lost
    val actual = device.pairedOutput(mediaManager.attachedOutputs())
    if (actual.title != pair.title || actual.hardware?.brand != profile.brand) return@withContext lost
    fun available()=profile.select(device.uuids.orEmpty().map { it.uuid })
    // Some phones populate the service cache only after the first connection.
    if (available()==null && !batteryOnly && device.fetchUuidsWithSdp()) {
        withTimeoutOrNull(2800) { while (ready() && available()==null) delay(250) }
    }
    if (!ready()) return@withContext lost
    val service = available()
        ?: return@withContext HardwareResult(reason="Android didn’t list a compatible control service. Phone EQ and playback are still available.")

    val socket = device.createRfcommSocketToServiceRecord(service)
    var result = BudReply(issue="Couldn’t open the settings connection. Close other earbud apps and retry.")
    coroutineScope {
        val io = launch(Dispatchers.IO) {
            try {
                socket.connect()
                val out = socket.outputStream
                val wire = BudWire(DataInputStream(socket.inputStream.buffered()),change,batteryOnly,
                    pause = { millis -> ensureActive(); Thread.sleep(millis); ensureActive() },
                    settingsOnly = settingsOnly) {
                    ensureActive()
                    check(ready() && device.bondState == BluetoothDevice.BOND_BONDED)
                    out.write(it)
                    out.flush()
                }
                result = profile.run(wire,service)
            } catch (_: java.io.IOException) {
                // The system or another companion may hold the serial connection.
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                result = BudReply(issue="The settings connection changed. Refresh before trying again.")
            }
        }
        try { withTimeoutOrNull(if (batteryOnly) 4000L else 9000L) { io.join() } }
        finally {
            io.cancel()
            runCatching { socket.close() }
        }
    }
    if (ready()) HardwareResult(result,result.issue) else lost
} }

@Composable
internal fun HardwareControls(pair: PairedOutput, ready: Boolean, initial: HardwareResult?, loading: Boolean, separateBuds:Boolean=true) {
    val profile = remember(pair) { pair.hardware } ?: return
    if (!profile.supportsSettings) return
    Panel {
        Label("${profile.brand} settings · Beta")
        if (pair.title.lowercase().removePrefix("skullcandy ") == "sesh anc") {
            Note("With both buds connected, hold either for 3 seconds to cycle ANC, Off and Stay-Aware.")
        }
        if (!ready) {
            Note("Select this device for music outside a call to check its settings.")
            return@Panel
        }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var state by remember { mutableStateOf(initial?.reply ?: BudReply()) }
        var message by remember { mutableStateOf(initial?.reason) }
        var job by remember { mutableStateOf<Job?>(null) }
        LifecycleResumeEffect(pair.address) {
            onPauseOrDispose {
                job?.cancel()
                job = null
                state = BudReply()
                message = null
            }
        }
        fun refresh(change: BudChange? = null) {
            if (job != null) return
            message = null
            job = scope.launch {
                val result = try { context.readHardware(pair,profile,change,settingsOnly=change==null) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { HardwareResult() }
                ensureActive()
                val reply = result.reply
                if (reply.battery.isNotEmpty() && context.selected == pair.address) {
                    BudsLink.status.update { it.withCells(pair.address,reply.battery) }
                }
                state = if (change == null || result.reason != null && !reply.writeAttempted) reply
                    else state.afterChange(change,reply)
                message = result.reason ?: when {
                    change != null && reply.confirmed -> "${change.before.title} · ${change.before.options[change.index]} confirmed by the device."
                    change != null -> "Change unconfirmed. Refresh before trying again."
                    reply.empty -> "No compatible reply. Close other earbud apps and try again. Phone controls still work."
                    reply.controls.isEmpty() -> "This device reported battery only. Use phone EQ below."
                    else -> null
                }
                job = null
            }
        }
        LaunchedEffect(initial,loading) {
            if (initial!=null && !loading && job==null) {
                state=initial.reply
                message=initial.reason
            }
        }
        if (job == null && !loading) {
            state.detail?.let { Note(it) }
            for (control in state.controls) key(control.title) {
                HardwareSetting(control) { next ->
                    if (next != control.selected) refresh(BudChange(control,next))
                }
            }
            if (state.controls.isNotEmpty()) {
                Note("These settings change the device and may play a voice prompt. Refresh after using its buttons.")
                if (state.controls.any { it.title=="3D audio" }) Note("The 3D audio effect also depends on your phone and player.")
            }
            else if (message == null && state.battery.isNotEmpty())
                Note("Battery reported. This connection didn’t confirm any controls. Use Phone EQ below.")
            else if (message == null) Note(when {
                initial==null -> "Check which controls this device reports. Reading leaves your settings unchanged."
                separateBuds -> "No settings reported. Close other earbud apps, keep both buds out of the case and try again."
                else -> "Close other headphone apps, keep the device awake and try again."
            })
            message?.let { Note(it) }
            val noun=if (separateBuds) "earbud" else "device"
            Action(if (state.empty) "Read $noun settings" else "Refresh $noun settings") { refresh() }
        } else {
            Note("Checking ${pair.title}…")
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun HardwareSetting(control: BudControl, pick: (Int) -> Unit) {
    when {
        control.options == offOn -> Toggle(control.title,control.selected == 1) { pick(if (it) 1 else 0) }
        control.options.size <= 3 && control.options.all { it.length <= 10 } -> {
            Label(control.title)
            PhoneTabs(control.options,control.selected,pick)
        }
        else -> {
            var open by remember(control) { mutableStateOf(false) }
            TextButton({ open = true },Modifier.fillMaxWidth()) {
                Text(control.title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                Text(control.current,color=Muted)
                Spacer(Modifier.width(8.dp))
                Text("›")
            }
            if (open) AlertDialog(
                onDismissRequest = { open = false }, title = { Text(control.title) },
                text = {
                    LazyColumn(Modifier.selectableGroup()) {
                        items(control.options.size) { index ->
                            val active = index == control.selected
                            Row(Modifier.fillMaxWidth().selectable(active, role=Role.RadioButton) {
                                open = false
                                pick(index)
                            }.heightIn(min=48.dp), verticalAlignment=Alignment.CenterVertically) {
                                RadioButton(active,null)
                                Spacer(Modifier.width(12.dp))
                                Text(control.options[index])
                            }
                        }
                    }
                },
                confirmButton = { TextButton({ open = false }) { Text("Cancel") } }
            )
        }
    }
}
