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
    var state by remember(pair,ready) { mutableStateOf(initial?.reply ?: BudReply()) }
    Panel {
        PanelHeading(3,"${profile.brand} settings · Beta",state.detail.takeIf { ready })
        if (pair.title.lowercase().removePrefix("skullcandy ") == "sesh anc") {
            Note("With both buds connected, hold either for 3 seconds to cycle ANC, Off and Stay-Aware.")
        }
        if (!ready) {
            Note("Select this device for music outside a call to check its settings.")
            return@Panel
        }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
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
            if (job != null || loading) return
            message = null
            job = scope.launch {
                val result = try { context.readHardware(pair,profile,change,settingsOnly=change==null) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { HardwareResult() }
                ensureActive()
                val reply = result.reply
                state = if (change == null || result.reason != null && !reply.writeAttempted) reply
                    else state.afterChange(change,reply)
                if (context.selected == pair.address && ListeningSession.address==pair.address) {
                    val visible=state
                    BudsLink.status.update {
                        val report=it.withHardwareReport(pair.address,pair.title,visible)
                        if (reply.battery.isEmpty()) report else report.withCells(pair.address,reply.battery,reply.charging)
                    }
                }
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
        val pending=job!=null || loading
        // Keep confirmed rows and scroll position while reading back a change.
        // A pending value never replaces a device reading.
        val controls=remember(state.controls) { state.controls.sortedBy { control ->
            when {
                control.title==NOISE -> 0
                control.title.contains("EQ") -> 1
                control.title.startsWith("Touch") -> 2
                control.title==GAME -> 3
                control.title=="Dual connection" -> 4
                else -> 5
            }
        } }
        if (controls.isNotEmpty()) Column(Modifier.fillMaxWidth()) {
            controls.forEachIndexed { i,control ->
                key(control.title) {
                    if (i>0) HorizontalDivider(Modifier.padding(start=34.dp),color=RuleColor)
                    HardwareSetting(control,enabled=!pending) { next ->
                        if (next != control.selected) refresh(BudChange(control,next))
                    }
                }
            }
        }
        if (pending) {
            Note("Checking ${pair.title}…")
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Panel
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
    }
}

@Composable
internal fun HardwareSetting(control: BudControl, enabled:Boolean=true, pick: (Int) -> Unit) {
    val icon=when {
        control.title==NOISE -> 5
        control.title.contains("EQ") -> 1
        control.title==GAME -> 9
        control.title=="Dual connection" -> 10
        control.title.contains("audio",ignoreCase=true) -> 6
        control.title.startsWith("Touch") || control.title==WEAR -> 11
        else -> 3
    }
    when {
        control.options == offOn -> DeviceRow(icon,control.title,checked=control.selected==1,inset=false,enabled=enabled) {
            pick(1-control.selected)
        }
        control.title==NOISE && control.options.size in 2..3 &&
            control.options.all { it in listOf("Off","ANC","Ambient","Transparency","Stay-Aware") } -> {
            Column(Modifier.padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                NoiseChoices(control.options,control.selected,enabled,pick)
            }
        }
        control.title!=NOISE && !control.title.contains("EQ") &&
            control.options.size <= 3 && control.options.all { it.length <= 10 } -> {
            Column(Modifier.padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                PanelHeading(icon,control.title)
                ChoiceBar(control.options,control.selected,enabled=enabled,pick=pick)
            }
        }
        else -> {
            var open by remember(control,enabled) { mutableStateOf(false) }
            DeviceRow(icon,control.title,control.current,inset=false,enabled=enabled) { open=true }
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
