package dev.encopod

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun EqSharing(curve: PhoneCurve, b: Boolean, apply: (PhoneCurve) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton({ open = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text("Share or import EQ")
    }
    if (!open) return
    val slot = if (b) "B" else "A"
    var importing by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    val incoming = remember(input) { EqTransfer.decode(input) }
    AlertDialog(onDismissRequest = { open = false }, title = { Text("EQ profile") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PhoneTabs(listOf("Share", "Import"), if (importing) 1 else 0) { importing = it == 1 }
            if (!importing) ShareCode(curve, slot)
            else {
                ReadCode(input) { input = it }
                if (incoming != null) {
                    Label(incoming.name)
                    EqualizerCurve(incoming.gains, null)
                    Note(incoming.gains.mapIndexed { i, gain ->
                        ListeningPolicy.bands[i] + " Hz " + (if (gain > 0) "+" else "") + gain
                    }.joinToString(" · ") + " dB")
                    Note("Apply turns on phone EQ and replaces $slot. You can undo this. Saved profiles and earbuds stay unchanged.")
                }
            }
        }
    }, confirmButton = {
        if (importing) Button(enabled = incoming != null, onClick = {
            if (incoming != null) {
                apply(incoming)
                open = false
            }
        }) { Text("Apply to $slot") }
    }, dismissButton = { TextButton({ open = false }) { Text("Close") } })
}

@Composable
private fun ShareCode(curve: PhoneCurve, slot: String) {
    val context = LocalContext.current
    val code = remember(curve) { EqTransfer.encode(curve) }
    var copied by remember(code) { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, code) {
        value = withContext(Dispatchers.Default) {
            Bitmap.createBitmap(EqTransfer.render(code), EqTransfer.SIZE, EqTransfer.SIZE,
                Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }
    Label("$slot · " + curve.name)
    Box(Modifier.fillMaxWidth().height(208.dp), contentAlignment = Alignment.Center) {
        val qr = image
        if (qr == null) CircularProgressIndicator()
        else Image(qr, "QR code for " + curve.name, Modifier.size(208.dp), filterQuality = FilterQuality.None)
    }
    Note("Open Import on the other device. Scan this QR or enter the short code for the gains alone.")
    SelectionContainer {
        Text(code.substringBefore('.'), style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace)
    }
    Action(if (copied) "Copied" else "Copy code", true) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Enco Pod EQ", code))
        copied = true
    }
    Note(if ('.' in code) "QR and copy include the name and ten gains." else "This name can’t be shared. Only the ten gains are included.")
}

@Composable
private fun ReadCode(input: String, change: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun read(load: () -> Bitmap) {
        change("")
        busy = true
        problem = null
        scope.launch {
            val curve = withContext(Dispatchers.IO) {
                runCatching {
                    val photo = load()
                    val w = photo.width
                    val h = photo.height
                    require(w in 1..1536 && h in 1..1536)
                    val pixels = IntArray(w * h)
                    photo.getPixels(pixels, 0, w, 0, 0, w, h)
                    EqTransfer.read(pixels, w, h)
                }.getOrNull()
            }
            busy = false
            if (curve != null) change(EqTransfer.encode(curve))
            else problem = "Couldn’t read an Enco Pod QR. Try a closer photo or enter the code."
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { photo ->
        if (photo != null) read { photo }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) read {
            require(uri.scheme == "content")
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val side = maxOf(info.size.width, info.size.height)
                require(side in 1..32768)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize((side + 1535) / 1536)
            }
        }
    }
    Note("Fill the camera frame with the QR, choose a screenshot, or paste an Enco Pod code.")
    if (busy) CircularProgressIndicator()
    else {
        Action("Take QR photo") {
            runCatching { camera.launch(null) }.onFailure { problem = "Camera unavailable. Choose an image instead." }
        }
        Action("Choose QR image") {
            runCatching { picker.launch("image/*") }.onFailure { problem = "Image picker unavailable. Paste the code instead." }
        }
        val invalid = input.isNotBlank() && EqTransfer.decode(input) == null
        OutlinedTextField(value = input, onValueChange = {
            problem = if (it.length > EqTransfer.MAX_INPUT) "Code is too long." else null
            change(if (problem != null) "" else it)
        }, label = { Text("Profile code") }, singleLine = true, isError = invalid,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth())
        if (invalid) Note("Check the code. It should start with EP1-.")
        problem?.let { Note(it) }
    }
}
