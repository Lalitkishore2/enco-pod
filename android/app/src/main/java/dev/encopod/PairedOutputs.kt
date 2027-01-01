package dev.encopod

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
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
import androidx.lifecycle.compose.LifecycleResumeEffect

internal data class PairedOutput(val address: String, val name: String?, val audio: Boolean) {
    val title get() = name?.trim()?.takeIf { it.isNotBlank() } ?: "Bluetooth device"
    val enco get() = isModel(name)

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
internal fun Context.pairedOutputs(): List<PairedOutput> {
    if (!hasBluetooth()) return emptyList()
    val outputs = mediaManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        .filter { bluetoothMedia(it.type) }.mapTo(sortedSetOf(String.CASE_INSENSITIVE_ORDER)) { it.address }
    return adapter?.bondedDevices.orEmpty().mapNotNull { device ->
        if (!usablePairAddress(device.address)) return@mapNotNull null
        PairedOutput(device.address,device.name,device.address in outputs ||
            device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO)
    }.sortedWith(compareByDescending<PairedOutput> { it.address in outputs }.thenByDescending { it.enco || it.audio }.thenBy { it.title })
}

@Composable
internal fun OutputPicker(pairs: List<PairedOutput>, address: String?, dismiss: () -> Unit, select: (String) -> Unit) {
    val context = LocalContext.current
    AlertDialog(onDismissRequest=dismiss, title={ Text("Choose earbuds") },text={
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Note("Choose your paired audio device. To switch playback, select the same output in Android.")
            if (pairs.isEmpty()) Note("No paired devices found. Pair your earbuds in Bluetooth settings first.")
            LazyColumn(Modifier.weight(1f,fill=false)) {
                items(pairs,key={it.address}) { pair ->
                    TextButton({ select(pair.address) },Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(pair.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Text((if(pair.enco) "Enco controls" else if(pair.audio) "Bluetooth audio" else "Other paired device")+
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

@Composable
internal fun StandardControls(state: Status, address: String?, edit: () -> Unit, sound: () -> Unit) {
    val context = LocalContext.current
    val manager = context.mediaManager
    var output by remember(address) { mutableStateOf<AudioDeviceInfo?>(null) }
    LifecycleResumeEffect(address) {
        val callback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) { output = manager.budsOutput(address) }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) { output = manager.budsOutput(address) }
        }
        output = manager.budsOutput(address)
        manager.registerAudioDeviceCallback(callback,null)
        onPauseOrDispose { manager.unregisterAudioDeviceCallback(callback) }
    }
    Panel {
        Label(when (output?.type) {
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE Audio"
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
        StandardBattery(state,address)
    }
    Panel {
        StudioShortcut(edit)
        Action("Phone EQ and playback", true, sound)
    }
    Panel {
        Label("Device controls")
        Note("Use the earbuds’ own gestures for noise cancellation and touch settings. This pair has no compatible control profile in Enco Pod.")
        Note("Sound includes balance, app presets, background sounds, a sleep timer and pause on disconnect.")
    }
}

@Composable private fun MediaButtons(address: String?) {
    val audio = LocalContext.current.mediaManager
    var problem by remember(address) { mutableStateOf(false) }
    fun request(action: () -> Unit) {
        problem=runCatching {
            check(address!=null && address==ListeningSession.address && audio.mode==AudioManager.MODE_NORMAL &&
                audio.budsOutput(address)!=null)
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
    if (!audio.isVolumeFixed) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("Media volume",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
        for (step in listOf(AudioManager.ADJUST_LOWER,AudioManager.ADJUST_RAISE)) {
            TextButton({ request {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, step, AudioManager.FLAG_SHOW_UI)
            } }) { Text(if(step<0) "Lower" else "Raise") }
        }
    }
    if (problem) Note("Choose these earbuds for media and finish any calls before trying again.")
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
