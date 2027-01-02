package dev.encopod

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

// Category illustrations are presentation only. They never grant a hardware profile.
internal enum class DeviceArt(val label:String, val icon:Int, val image:Int) {
    ENCO("Earbuds",16,R.drawable.buds),
    BUDS("Earbuds",16,R.drawable.device_buds),
    HEADPHONES("Headphones",17,R.drawable.device_headphones),
    NECKBAND("Neckbands",19,R.drawable.device_neckband),
    SPEAKER("Speakers",18,R.drawable.device_speaker),
    OTHER("Audio device",1,0)
}

internal val ListedModel?.art get() = when (this?.kind) {
    "Earbuds" -> DeviceArt.BUDS
    "Headphones" -> DeviceArt.HEADPHONES
    "Neckbands" -> DeviceArt.NECKBAND
    "Speakers" -> DeviceArt.SPEAKER
    else -> DeviceArt.OTHER
}

internal fun deviceArt(pair:PairedOutput?,listed:ListedModel?):DeviceArt = when {
    pair?.speaker==true -> DeviceArt.SPEAKER
    pair?.enco==true -> DeviceArt.ENCO
    pair==null -> DeviceArt.BUDS
    else -> listed.art
}

internal fun Status.displayName(pair:PairedOutput?):String = when {
    audio -> title
    pair?.enco==true -> MODEL
    else -> pair?.title ?: "My earbuds"
}

@Composable internal fun Portrait(art:DeviceArt) {
    if (art.image==0) return
    val monochrome=if (art==DeviceArt.ENCO) remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    } else null
    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
        Image(painterResource(art.image),art.label,colorFilter=monochrome,
            modifier=Modifier.widthIn(max=if (art==DeviceArt.ENCO) 300.dp else 200.dp)
                .fillMaxWidth(.86f).aspectRatio(2f))
    }
}
