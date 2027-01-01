package dev.encopod

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioFormat
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

internal data class PairedOutput(
    val address: String, val name: String?, val audio: Boolean,
    val deviceClass: Int? = null, val leSpeaker: Boolean = false
) {
    val title get() = name?.trim()?.takeIf { it.isNotBlank() } ?: "Bluetooth device"
    val speaker get() = leSpeaker || when (deviceClass) {
        BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
        BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO,
        BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER -> true
        else -> false
    }
    val enco get() = !speaker && isModel(name)

    // A2DP is also used by speakers and cars. A name alone cannot authorize private audio.
    @Suppress("InlinedApi")
    fun privateAudio(type: Int, product: String?): Boolean = !speaker && when (type) {
        AudioDeviceInfo.TYPE_BLE_HEADSET -> true
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ->
            deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES ||
                deviceClass == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET ||
                (enco && product == Protocol.PRODUCT_ID)
        else -> false
    }

    // Two pairs of the same model can share the last two address bytes.
    fun suffix(pairs: List<PairedOutput>): String {
        var length = 5
        while (length < address.length && pairs.any {
            it.address != address && it.title.equals(title, true) && it.address.endsWith(address.takeLast(length), true)
        }) length += 3
        return address.takeLast(length)
    }
}

@SuppressLint("MissingPermission")
@Suppress("InlinedApi")
internal fun BluetoothDevice.pairedOutput(outputs: List<AudioDeviceInfo>): PairedOutput {
    val info = try { bluetoothClass } catch (_: RuntimeException) { null }
    val label = try { name } catch (_: RuntimeException) { null }
    val matching = outputs.filter { it.mediaAddress()?.equals(address, true) == true }
    return PairedOutput(address, label,
        matching.isNotEmpty() || info?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO,
        info?.deviceClass, matching.any { it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER })
}

// Bluetooth and audio services can restart independently as the active route changes.
// A lost reading must not take other paired devices out of the picker.
private fun AudioDeviceInfo.mediaAddress(): String? = try {
    if (bluetoothMedia(type)) address?.takeIf(::usablePairAddress) else null
} catch (_: RuntimeException) { null }

internal fun AudioManager.attachedOutputs(): List<AudioDeviceInfo> = try {
    getDevices(AudioManager.GET_DEVICES_OUTPUTS).asList()
} catch (_: RuntimeException) { emptyList() }

// Android can retain audio ports with masked addresses after granting Nearby
// devices. A fresh routing callback updates the port list. No samples, focus
// request, or system volume change. Normal address checks still apply.
internal suspend fun Context.refreshGrantedRoute() {
    if (Build.VERSION.SDK_INT < 31 || !hasBluetooth()) return
    val track = try {
        val manager = mediaManager
        if (manager.mode != AudioManager.MODE_NORMAL || manager.attachedOutputs().none {
                bluetoothMedia(it.type) && !usablePairAddress(it.address)
            }) return
        AudioTrack.Builder().setAudioAttributes(mediaMusic)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(48000)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(32768).build()
    } catch (_: RuntimeException) { return }
    val updated = CompletableDeferred<Unit>()
    val listener = AudioRouting.OnRoutingChangedListener { updated.complete(Unit) }
    try {
        track.addOnRoutingChangedListener(listener, Handler(Looper.getMainLooper()))
        track.setVolume(0f)
        track.play()
        withTimeoutOrNull(600) { updated.await() }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: RuntimeException) {
        // If the system cannot refresh, keep controls disabled until the route changes.
    } finally {
        runCatching { track.removeOnRoutingChangedListener(listener) }
        runCatching { track.release() }
    }
}

@SuppressLint("MissingPermission")
internal fun Context.bondedAudioCandidates(): Set<BluetoothDevice> = try {
    if (hasBluetooth()) adapter?.bondedDevices.orEmpty() else emptySet()
} catch (_: RuntimeException) { emptySet() }

@SuppressLint("MissingPermission")
internal fun Context.pairedOutputs(): List<PairedOutput> {
    if (!hasBluetooth()) return emptyList()
    val outputs = try { mediaManager.attachedOutputs() } catch (_: RuntimeException) { emptyList() }
    val addresses = outputs.mapNotNullTo(sortedSetOf(String.CASE_INSENSITIVE_ORDER)) { it.mediaAddress() }
    return bondedAudioCandidates().mapNotNull { device ->
        if (!usablePairAddress(device.address)) return@mapNotNull null
        device.pairedOutput(outputs)
    }.distinctBy { it.address }
        .sortedWith(compareByDescending<PairedOutput> { it.address in addresses }.thenByDescending { it.enco || it.audio }.thenBy { it.title })
}

@Composable
internal fun OutputPicker(pairs: List<PairedOutput>, address: String?, dismiss: () -> Unit, select: (String) -> Unit) {
    val context = LocalContext.current
    AlertDialog(onDismissRequest=dismiss, title={ Text("Choose audio device") },text={
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Note("Choose your paired audio device. To switch playback, select the same output in Android.")
            if (pairs.isEmpty()) Note("Pair headphones or a speaker in Bluetooth settings first.")
            LazyColumn(Modifier.weight(1f,fill=false)) {
                items(pairs,key={it.address}) { pair ->
                    TextButton({ select(pair.address) },Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(pair.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Text((if(pair.enco) "Enco controls" else if(pair.speaker) "Speaker or stereo" else if(pair.audio) "Bluetooth audio" else "Other paired device")+
                                " · "+pair.suffix(pairs),color=Muted,style=MaterialTheme.typography.bodySmall)
                        }
                        if (pair.address==address) Text("Selected",style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }, confirmButton={TextButton({ dismiss();context.settings(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text("Bluetooth settings") }},
        dismissButton={TextButton(dismiss) { Text("Cancel") }})
}

// A media switch between connected devices need not add or remove a device.
// This is UI state only. Every playback action checks its route independently.
@Composable
internal fun selectedOutput(address: String?, privateAudio: Boolean): AudioDeviceInfo? {
    val manager = LocalContext.current.mediaManager
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var output by remember(address, privateAudio) { mutableStateOf<AudioDeviceInfo?>(null) }
    LaunchedEffect(address, privateAudio, lifecycle) {
        if (address == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                output = if (privateAudio) manager.budsOutput(address) else manager.selectedMediaOutput(address)
                delay(2000)
            }
        }
    }
    return output
}

@Composable
internal fun StandardControls(state: Status, address: String?, edit: () -> Unit, sound: () -> Unit) {
    val context = LocalContext.current
    val output = selectedOutput(address, privateAudio = false)
    Panel {
        Label(when (output?.type) {
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE Audio"
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> "LE Audio speaker"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth audio"
            else -> "Choose media output"
        })
        Note(when {
            output == null -> "Choose this device for media in Android. Disconnect competing audio outputs if needed."
            android.os.Build.VERSION.SDK_INT < 33 -> "Bluetooth audio is connected. Confirm your media output in Android."
            else -> "Selected for media. Sound controls run on this phone."
        })
        if (output==null) Action("Bluetooth settings") { context.settings(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS) }
        else {
            MediaButtons(address)
        }
        key(address) { StandardBattery(state,address) }
    }
    Panel {
        StudioShortcut(edit)
        Action("Phone EQ and playback", true, sound)
    }
    Panel {
        Label("Device controls")
        Note("Use the device’s own controls for hardware settings. Enco Pod can adjust compatible music players on this phone.")
        Note("Sound includes balance, app presets, a sleep timer and pause on disconnect. Microphone and private playback tools require headphones.")
    }
}

@Composable private fun MediaButtons(address: String?) {
    val audio = LocalContext.current.mediaManager
    var problem by remember(address) { mutableStateOf(false) }
    fun request(action: () -> Unit) {
        problem=runCatching {
            check(address!=null && address==ListeningSession.address && audio.mode==AudioManager.MODE_NORMAL &&
                audio.selectedMediaOutput(address)!=null)
            action()
        }.isFailure
    }
    fun key(code: Int) = request {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP,code))
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
        TextButton({ key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }) { Text("Previous") }
        OutlinedButton({ key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }) { Text("Play / pause") }
        TextButton({ key(KeyEvent.KEYCODE_MEDIA_NEXT) }) { Text("Next") }
    }
    if (runCatching { !audio.isVolumeFixed }.getOrDefault(false)) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("Media volume",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
        for (step in listOf(AudioManager.ADJUST_LOWER,AudioManager.ADJUST_RAISE)) {
            TextButton({ request {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, step, AudioManager.FLAG_SHOW_UI)
            } }) { Text(if(step<0) "Lower" else "Raise") }
        }
    }
    if (problem) Note("Choose this device for media and finish any calls before trying again.")
}

// Preserve 1.3's active keys while keeping measurements and opt-ins separate across pairs.
internal fun Context.switchHistory(old: String?, next: String?) {
    fun SharedPreferences.swap(vararg keys: String) {
        val values=all
        edit {
            fun store(key: String, value: Any?) {
                when(value) {
                    is Boolean -> putBoolean(key,value)
                    is Long -> putLong(key,value)
                    is String -> putString(key,value)
                    else -> remove(key)
                }
            }
            for (key in keys) {
                if (old!=null && next!=null) store("$old.$key",values[key])
                store(key,if(next!=null) values["$next.$key"] else null)
                if(next!=null) remove("$next.$key")
            }
        }
    }
    prefs.swap("last","point","pointTime","savePlace")
    batteryPrefs.swap("samples","warned")
    listeningPrefs.swap("Morning","Afternoon","Evening","Night")
}
