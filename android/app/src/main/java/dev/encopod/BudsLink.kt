package dev.encopod

import androidx.core.content.edit
import android.Manifest
import android.app.*
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.os.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.util.UUID

internal val Context.prefs get() = getSharedPreferences("enco", Context.MODE_PRIVATE)
internal fun Context.granted(name: String) = checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
internal fun Context.hasBluetooth() = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)
internal val Context.adapter get() = getSystemService(BluetoothManager::class.java)?.adapter
internal val Context.selected get() = prefs.getString("pair", null)
internal const val MODEL = "Enco Buds3 Pro+"
internal val modes = listOf("Off", "ANC", "Transparency")

internal fun isModel(name: String?): Boolean {
    val key = name?.lowercase()?.filterNot(Char::isWhitespace) ?: return false
    return key == "oppoencobuds3pro+" || key == "encobuds3pro+"
}

private val pairAddress = Regex("[0-9a-fA-F]{2}(:[0-9a-fA-F]{2}){5}")
internal fun usablePairAddress(address: String?) = address != null && address.matches(pairAddress) &&
    address != "00:00:00:00:00:00" && address != "02:00:00:00:00:00" &&
    !address.equals("FF:FF:FF:FF:FF:FF", ignoreCase = true)

internal fun matchesPair(selected: String?, address: String, bonded: Boolean) =
    bonded && address == selected && usablePairAddress(selected)

// A dual-mode pair can switch from Classic to LE or back without leaving the user.
// Only a media route already matched to the same address can keep the session alive.
@Suppress("InlinedApi")
internal fun otherTransportRouted(disconnected: Int, routed: Int?) = when (disconnected) {
    BluetoothDevice.TRANSPORT_BREDR -> routed == AudioDeviceInfo.TYPE_BLE_HEADSET ||
        routed == AudioDeviceInfo.TYPE_BLE_SPEAKER
    BluetoothDevice.TRANSPORT_LE -> routed == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
    else -> false
}

data class Status(
    val audio: Boolean = false,
    val connecting: Boolean = false,
    val buds: BudsState = BudsState(),
    val frames: Int = 0,
    val readings: Map<String,Int> = emptyMap(),
    val awaiting: Boolean = false,
    val issue: String? = null,
    val ringing: Boolean = false,
    val stage: String = "Disconnected",
    val deviceName: String? = null,
    val standardBattery: Int? = null,
    val batteryAddress: String? = null,
    val hardwareBattery: Map<String,Int> = emptyMap(),
    val hardwareCharging:Set<String> = emptySet(),
    val hardwareApproximate:Boolean = false,
    val batteryStale:Boolean = false,
    internal val hardwareSettings: List<String> = emptyList(),
    internal val hardwareDetail: String? = null
) {
    val generic get() = deviceName != null
    val title get() = deviceName ?: MODEL
    // A repeated reading changes counters used by the protocol, but no visible control.
    internal fun displayKey() = copy(frames=frames.coerceAtMost(1),readings=emptyMap(),
        hardwareSettings=emptyList(),hardwareDetail=null)
    val batterySummary get() = batteryParts().mapNotNull { (key,cell) ->
        val name=when(key) { "Left" -> "L"; "Right" -> "R"; "Device" -> "Battery"; else -> key }
        cell?.let { "$name ${it.level}%" + if (it.charging) " ↑" else "" }
    }.joinToString("   ").ifEmpty { null }?.let { if (batteryStale) "Last reported · $it" else it }
    val summary get() = if (generic) batterySummary ?: stage else listOf("L" to buds.left, "R" to buds.right, "Case" to buds.case)
        .mapNotNull { (name, cell) -> cell?.let { name + " " + it.level + "%" + if (it.charging) " ↑" else "" } }
        .joinToString("   ").ifEmpty { stage }
}

// The single level from Android describes the device. It cannot identify a missing side.
internal fun Status.batteryParts():List<Pair<String,Cell?>> {
    if (!audio) return emptyList()
    if (!generic) return listOf("Left" to buds.left, "Right" to buds.right, "Case" to buds.case)
    fun reported(name:String)=hardwareBattery[name]?.takeIf { it in 0..100 }?.let { Cell(it,name in hardwareCharging) }
    val left=reported("Left")
    val right=reported("Right")
    val device=reported("Device") ?: standardBattery?.takeIf { it in 0..100 }?.let { Cell(it,false) }
    return buildList {
        if (left!=null || right!=null) {
            add("Left" to left)
            add("Right" to right)
        } else if (device!=null) add("Device" to device)
        reported("Case")?.let { add("Case" to it) }
    }
}

// Diagnostics and the Sound shortcut use this snapshot. It expires with the session.
internal fun Status.withHardwareReport(address:String, title:String, reply:BudReply):Status {
    if (audio && generic && address!=batteryAddress) return this
    if (!audio || !generic || title!=deviceName) return copy(hardwareSettings=emptyList(),hardwareDetail=null)
    val settings=reply.controls.mapNotNull { control ->
        control.title.takeIf { it.isNotBlank() && control.selected in control.options.indices }
    }.distinct()
    return copy(hardwareSettings=settings,hardwareDetail=reply.detail?.takeIf { it.isNotBlank() })
}

internal val BudsState.activePreset get() = custom.orEmpty().singleOrNull { it.selected && it.id == eq }

internal data class Command(val key: String, val value: Int, val custom: CustomEq? = null, val automatic: Boolean = false,
    val confirmation: CompletableDeferred<Boolean>? = null, val original: CustomEq? = null) {
    fun matches(buds: BudsState): Boolean = when (key) {
        "noise" -> buds.noise == value
        "game" -> buds.game == (value == 1)
        "dual" -> buds.dual == (value == 1)
        "eq" -> buds.eq == value && buds.custom.orEmpty().none { it.selected }
        "custom" -> custom != null && buds.activePreset?.let { EqShape.confirmed(custom,it) } == true
        else -> key.startsWith("touch:") && buds.touches.any { key == "touch:" + it.index && value == it.function }
    }
}

object BudsLink {
    val status = MutableStateFlow(Status())
    internal val dashboardVisible = MutableStateFlow(false)
    @Volatile internal var service: BudsService? = null
    fun send(action: String, value: Int = 0, custom: CustomEq? = null) {
        ModeRunner.manual(action)
        service?.command(Command(action, value, custom))
    }

    internal suspend fun savePreset(preset: CustomEq, original: CustomEq?): Boolean {
        val control = service ?: return false
        val answer = CompletableDeferred<Boolean>()
        val request = Command("custom",0,custom=preset,confirmation=answer,original=original)
        ModeRunner.manual("eq")
        control.command(request)
        return try { withTimeoutOrNull(11_000) { answer.await() } == true } finally { answer.cancel() }
    }

    fun conversation(context: Context, talking: Boolean) {
        Handler(Looper.getMainLooper()).post {
            if (context.selected != null) service?.conversation(talking)
        }
    }

    // All starts and stops are dispatched on the main thread. A switch can
    // happen before Android delivers the earlier service start.
    internal var generation = 0
        private set
    fun connect(context: Context, popup: Boolean = false) {
        val target = context.selected ?: return
        if (!context.hasBluetooth() || context.prefs.getBoolean(PAUSE_RECONNECT, false)) return
        val request = Intent(context, BudsService::class.java).putExtra("popup", popup)
            .putExtra("generation", generation).putExtra("target", target)
        runCatching {
            // A visible activity can start normally. Cancelling a pending
            // startForegroundService before promotion can terminate the app.
            if (popup) ContextCompat.startForegroundService(context, request)
            else context.startService(request)
        }.onFailure {
            status.update { it.copy(issue = "Open Enco Pod to resume the Bluetooth connection.") }
        }
    }
    fun stop() {
        generation++
        // A queued background start must first promote and then stop itself.
        service?.stopAfterPromotion()
        status.value = Status()
    }
}

class ConnectReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
            if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_OFF) {
                BatteryCare.end(context)
                BudsLink.stop()
            }
            return
        }
        if (!context.hasBluetooth()) return
        val device = androidx.core.content.IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        if (device == null || device.address != context.selected) return
        val action = intent.action
        val transport = when (action) {
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED, "android.bluetooth.action.LE_AUDIO_CONNECTION_STATE_CHANGED" -> when (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)) {
                BluetoothProfile.STATE_CONNECTED -> {
                    BatteryCare.rejoined(context)
                    if (context.prefs.getBoolean("auto", false)) BudsLink.connect(context, true)
                    return
                }
                BluetoothProfile.STATE_DISCONNECTED -> if (action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                    BluetoothDevice.TRANSPORT_BREDR else BluetoothDevice.TRANSPORT_LE
                else -> return
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> if (Build.VERSION.SDK_INT >= 33)
                intent.getIntExtra(BluetoothDevice.EXTRA_TRANSPORT, BluetoothDevice.TRANSPORT_AUTO)
                else BluetoothDevice.TRANSPORT_AUTO
            else -> return
        }
        if (otherTransportRouted(transport, context.mediaManager.selectedMediaOutput(device.address)?.type)) return
        PlaybackSession.disconnected(device.address)
        BatteryCare.lost(context)
        BudsLink.stop()
    }
}

open class BudsService : Service() {
    private class Outgoing(val packet: ByteArray, val sent: CompletableDeferred<Unit>? = null)
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var connection: Job? = null
    private val profiles = mutableMapOf<Int,BluetoothProfile>()
    private var currentSocket: BluetoothSocket? = null
    private var commands: Channel<Command>? = null
    private var previousNoise: Int? = null
    private var shown = false
    private var audioAddress: String? = null
    private var startedGeneration: Int? = null
    internal fun stopAfterPromotion() {
        if (startedGeneration != null) stopSelf()
    }
    private var popup: ConnectCard? = null
    private val game by lazy { GameAutomation(this) }
    internal fun overrideRoutine() = game.overrideRoutine()
    private var profileTimeout: Job? = null
    private var chimeTimeout: Job? = null
    private var chime: ((Boolean) -> Unit)? = null
    private var requestedPopup = false
    private val batteryReceiver = BatteryReceiver()
    private val state get() = BudsLink.status.value
    internal fun runMode(block: suspend () -> Unit): Job = scope.launch { block() }

    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        BudsLink.service = this
        batteryReceiver.listen(this)
        scope.launch {
            BudsLink.status.distinctUntilChangedBy {
                it.displayKey().copy(issue=null)
            }.collect {
                if (it.audio) {
                    BatteryCare.report(this@BudsService,it.buds)
                    PlaybackSession.current?.report(it.buds)
                    runCatching { getSystemService(NotificationManager::class.java).notify(14, notification(it)) }
                    BudsWidget.update(this@BudsService)
                    popup?.update(it)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            createChannel()
            startForeground(14, notification(state))
        }
        catch (_: RuntimeException) { stopSelf(); return START_NOT_STICKY }
        if (intent?.action == "stop") {
            BatteryCare.end(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!hasBluetooth() || selected == null || intent == null ||
            intent.getIntExtra("generation", -1) != BudsLink.generation ||
            intent.getStringExtra("target") != selected) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startedGeneration = BudsLink.generation
        requestedPopup = requestedPopup || intent.getBooleanExtra("popup", false)
        if (profileTimeout == null) {
            profileTimeout = scope.launch { delay(8000); if (audioAddress == null) stopSelf() }
            val requests = buildList {
                add(BluetoothProfile.A2DP)
                if (Build.VERSION.SDK_INT >= 33) add(BluetoothProfile.LE_AUDIO)
            }
            for (profile in requests) runCatching {
                if (hasBluetooth()) adapter?.getProfileProxy(this, listener, profile)
            }
        }
        checkProfile()
        return START_NOT_STICKY
    }

    private val listener = object : BluetoothProfile.ServiceListener {
        override fun onServiceDisconnected(profile: Int) {
            if (BudsLink.service !== this@BudsService) return
            profiles.remove(profile)
            if (audioAddress != null) checkProfile()
        }
        override fun onServiceConnected(profile: Int, provider: BluetoothProfile) {
            if (BudsLink.service !== this@BudsService) {
                runCatching { adapter?.closeProfileProxy(profile, provider) }
                return
            }
            profiles[profile] = provider
            checkProfile()
        }
    }

    private fun checkProfile() {
        if (BudsLink.service !== this || startedGeneration != BudsLink.generation) return
        val address = selected
        val device = try {
            if (!hasBluetooth()) null else bondedAudioCandidates().singleOrNull {
                it.address == address && matchesPair(address, it.address, it.bondState == BluetoothDevice.BOND_BONDED)
            }
        } catch (_: SecurityException) {
            // Nearby devices access can be revoked between the list and bond reads.
            stopSelf()
            return
        } catch (_: RuntimeException) { null }
        if (address == null || device == null) { stopSelf(); return }
        val connected = profiles.values.any { runCatching { hasBluetooth() && device in it.connectedDevices }.getOrDefault(false) }
        val audio = try { mediaManager } catch (_: RuntimeException) { stopSelf(); return }
        val output = audio.selectedMediaOutput(address)
        if (!connected && output == null) {
            if (audioAddress != null) stopSelf()
            return
        }
        profileTimeout?.cancel()
        val pair = try {
            if (!hasBluetooth()) { stopSelf(); return }
            device.pairedOutput(audio.attachedOutputs() + listOfNotNull(output))
        } catch (_: RuntimeException) { stopSelf(); return }
        val enco = pair.enco
        if (audioAddress != null && (audioAddress != address || (!state.generic && !enco))) { stopSelf(); return }
        if (audioAddress == null) {
            audioAddress = address
            BatteryCare.connected(this)
            prefs.edit { putLong("last", System.currentTimeMillis()) }
            BudsLink.status.value = if (enco) Status(true, true, stage = "Reading earbuds…")
                else Status(audio=true, stage="Audio connected", deviceName=pair.title, batteryAddress=address)
            ListeningSession.connected(this, pair)
            PlaybackSession.attach(this, address) {
                try {
                    val route = mediaManager.selectedMediaOutput(address)
                    // PlaybackSession checks active media separately. A2DP's playing flag excludes LE.
                    hasBluetooth() && route != null && (route.type != android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        (profiles[BluetoothProfile.A2DP] as? BluetoothA2dp)?.isA2dpPlaying(device) == true)
                } catch (_: SecurityException) { false }
            }
            scope.learnVolume(this, address)
            game.start(scope)
        }
        if (!shown && requestedPopup && prefs.getBoolean("popup", false)) {
            shown = true
            scope.launch {
                val listed=try { deviceCatalog().match(pair.title) } catch (_: java.io.IOException) { null }
                if (audioAddress!=address || selected!=address || !state.audio || !prefs.getBoolean("popup",false)) return@launch
                runCatching {
                    popup = ConnectCard(this@BudsService,deviceArt(pair,listed),state.title).also { it.show(scope,state) }
                }
            }
        }
        // Generic devices use Android audio only. Never probe an unknown pair with OPPO commands.
        if (enco && !state.generic && connection?.isActive != true) connection = scope.launch { runLink(device) }
    }

    internal fun command(cmd: Command) {
        if (state.generic) { cmd.confirmation?.complete(false); return }
        if (cmd.key == "find") {
            if (cmd.value == 0 || !state.awaiting) chime?.invoke(cmd.value != 0)
            return
        }
        if (!cmd.automatic) {
            if (state.awaiting || state.ringing) { cmd.confirmation?.complete(false); return }
            if (cmd.key == "noise") {
                previousNoise = null
                ListeningSession.cancelAdaptive?.invoke()
            }
            if (cmd.key == "game") game.override()
        }
        if (commands?.trySend(cmd)?.isSuccess != true) {
            cmd.confirmation?.complete(false)
            BudsLink.status.update { it.copy(issue = "Reconnect to control the earbuds.") }
        }
    }

    internal fun conversation(talking: Boolean) {
        val mode = state.buds.noise ?: return
        if (talking && previousNoise == null && mode != 2) {
            previousNoise = mode
            command(Command("noise", 2, automatic = true))
        } else if (!talking) {
            previousNoise?.let { command(Command("noise", it, automatic = true)) }
            previousNoise = null
        }
    }

    private suspend fun runLink(device: BluetoothDevice) {
        var failures = 0
        while (currentCoroutineContext().isActive && failures < 3) {
            val started = SystemClock.elapsedRealtime()
            BudsLink.status.value = Status(true, true, stage = if (failures == 0) "Reading earbuds…" else "Reconnecting…")
            val socket = try {
                if (hasBluetooth()) device.createRfcommSocketToServiceRecord(UUID.fromString(Protocol.UUID)) else null
            } catch (_: SecurityException) { null } catch (_: IOException) { null } ?: break
            currentSocket = socket
            val timeout = scope.launch {
                delay(14000)
                if (state.connecting) withContext(Dispatchers.IO) { runCatching { socket.close() } }
            }
            try {
                withContext(Dispatchers.IO) {
                    if (!hasBluetooth()) throw IOException()
                    try { socket.connect() } catch (e: SecurityException) { throw IOException(e) }
                }
                delay(300)
                session(socket, socket.inputStream, socket.outputStream)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                val stable = !state.connecting && SystemClock.elapsedRealtime() - started > 30_000
                failures = if (stable) 1 else failures + 1
            }
            finally {
                timeout.cancel()
                commands?.close()
                commands = null
                previousNoise = null
                chimeTimeout?.cancel()
                chime = null
                currentSocket = null
                runCatching { socket.close() }
            }
            if (failures < 3) {
                BudsLink.status.value = Status(true, true, stage = "Reconnecting…")
                delay(2000L * failures)
            }
        }
        BudsLink.status.value = Status(audio = true, stage = "Audio connected",
            issue = "No control response. Close HeyMelody or the other companion, then retry.")
    }

    internal suspend fun session(socket: java.io.Closeable, source: java.io.InputStream, target: java.io.OutputStream) = coroutineScope {
        val protocol = Protocol()
        val out = Channel<Outgoing>(64)
        val input = Channel<Command>(8)
        commands = input
        suspend fun queue(packets: List<ByteArray>) { for (bytes in packets) out.send(Outgoing(bytes)) }
        var lastRefresh = SystemClock.elapsedRealtime()
        var lastFull = lastRefresh
        var watchdog: Job? = null
        suspend fun refresh(brief: Boolean = false, manual: Boolean = false, timedRestore: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            if (!protocol.ready || state.awaiting || state.ringing) return
            // A short poll must not swallow a full refresh or the comparison
            // requested by a listening mode before restoring its old values.
            if (!timedRestore && now - (if (brief) lastRefresh else lastFull) < 2_000) return
            val packets = if (brief) protocol.pollControls() else protocol.refresh(manual)
            if (packets.isEmpty()) return
            lastRefresh = now
            if (!brief) lastFull = now
            if (manual) BudsLink.status.update { it.copy(issue = protocol.error) }
            if (watchdog?.isActive != true) {
                val before = protocol.lastReply
                watchdog = launch {
                    delay(8_000)
                    if (state.ringing) {
                        chime?.invoke(false)
                        delay(500)
                    }
                    // read() may block indefinitely even though A2DP remains connected.
                    if (protocol.lastReply == before) withContext(Dispatchers.IO) { socket.close() }
                }
            }
            queue(packets)
        }
        // A stop must never wait behind a queue of refresh requests. Only the
        // writer touches the stream, including best-effort teardown on cancel.
        val ring = Channel<Boolean>(Channel.CONFLATED)
        chime = { start ->
            if (state.ringing != start && protocol.state.canFind) {
                BudsLink.status.update { it.copy(ringing = start) }
                ring.trySend(start)
                chimeTimeout?.cancel()
                if (start) chimeTimeout = launch {
                    delay(8000)
                    ring.trySend(false)
                    BudsLink.status.update { it.copy(ringing = false) }
                }
            }
        }
        launch(Dispatchers.IO) {
            var sounding = false
            try {
                while (isActive) {
                    var stopping = false
                    val packet = kotlinx.coroutines.selects.select<Outgoing?> {
                        ring.onReceive { start ->
                            if (start == sounding) null else protocol.write("find", if (start) 1 else 0)?.let {
                                if (start) sounding = true else stopping = true
                                Outgoing(it)
                            }
                        }
                        out.onReceive { it }
                    } ?: continue
                    target.write(packet.packet)
                    packet.sent?.complete(Unit)
                    if (stopping) sounding = false
                    delay(165)
                }
            } finally {
                if (sounding) runCatching { protocol.write("find", 0)?.let { target.write(it) } }
                runCatching { socket.close() }
            }
        }
        queue(protocol.start())
        launch {
            for (cmd in input) {
                if (cmd.key == "refresh") {
                    refresh(manual = !cmd.automatic, timedRestore = cmd.automatic)
                    continue
                }
                if (cmd.confirmation?.isActive == false) continue
                if (cmd.custom != null && cmd.confirmation != null) {
                    val prior = cmd.original
                    val list = protocol.state.custom
                    val stale = list == null || EqShape.invalidName(cmd.custom.name,list,cmd.custom.id) != null ||
                        (cmd.custom.id != 0 && (prior == null || list.none { EqShape.same(it,prior) }))
                    if (stale) { cmd.confirmation.complete(false); continue }
                }
                val wire = cmd.custom?.let { protocol.saveEq(it) } ?: if (cmd.custom == null) protocol.write(cmd.key, cmd.value) else null
                if (wire == null) {
                    cmd.confirmation?.complete(false)
                    BudsLink.status.update { it.copy(issue = "This command isn’t available on the current firmware.") }
                    continue
                }
                BudsLink.status.update { it.copy(issue = null, awaiting = true) }
                // Start the firmware settling interval only once this write leaves the queue.
                val sent = CompletableDeferred<Unit>()
                out.send(Outgoing(wire, sent))
                if (withTimeoutOrNull(5_000) { sent.await() } == null) {
                    withContext(Dispatchers.IO) { socket.close() }
                    return@launch
                }
                delay(if (cmd.key == "game") 1600 else 650)
                val requests = protocol.readback(cmd.key)
                fun verified() = protocol.receivedReadback(cmd.key, requests) && cmd.matches(protocol.state) &&
                    (cmd.custom == null || protocol.assignedSlotMatches(cmd.custom))
                queue(requests)
                withTimeoutOrNull(3500) {
                    while (protocol.error == null && !verified()) delay(100)
                }
                val confirmed = verified()
                cmd.confirmation?.complete(confirmed && protocol.error == null)
                BudsLink.status.update { it.copy(awaiting = false, issue = protocol.error ?:
                    if (confirmed) null else if (cmd.custom != null) "Couldn’t confirm the active EQ. Refresh before trying again."
                    else "Change unconfirmed. Showing the last reading.") }
            }
        }
        launch {
            while (isActive) {
                delay(120_000)
                while (state.awaiting || state.ringing || SystemClock.elapsedRealtime() - lastRefresh < 2_000) delay(500)
                refresh()
            }
        }
        launch {
            // This firmware offers battery events, but a gesture or another
            // controller may change a mode silently. Poll only with the app open.
            BudsLink.dashboardVisible.collectLatest { visible ->
                while (visible && isActive) {
                    refresh(brief = true)
                    delay(10_000)
                }
            }
        }
        val buffer = ByteArray(2048)
        try {
            while (isActive) {
                val size = withContext(Dispatchers.IO) { source.read(buffer) }
                if (size <= 0) throw IOException()
                val previousReply = protocol.lastReply
                queue(protocol.feed(buffer, size))
                if (protocol.lastReply != previousReply) watchdog?.cancel()
                if (protocol.ready) BudsLink.status.update {
                    it.copy(buds = protocol.state, frames = protocol.frames, readings = protocol.readingFrames(),
                        connecting = false, stage = "Connected", issue = protocol.error ?: it.issue)
                }
            }
        } finally { out.close() }
    }

    override fun onDestroy() {
        val current = BudsLink.service === this
        runCatching { unregisterReceiver(batteryReceiver) }
        if (current) BudsLink.service = null
        PlaybackSession.detached(this)
        if (current) {
            BackgroundSoundService.stop(this)
            if (audioAddress != null) ListeningSession.disconnected(this)
        }
        audioAddress = null
        val socket = currentSocket
        scope.cancel()
        // Bound a stalled connect or write even if the worker cannot unwind.
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { socket?.close() } }, 500)
        val closing = profiles.toMap()
        profiles.clear()
        for ((profile, provider) in closing) runCatching { adapter?.closeProfileProxy(profile, provider) }
        popup?.dismiss()
        if (current) BudsLink.status.value = Status()
        BudsWidget.update(this)
        super.onDestroy()
    }
}
