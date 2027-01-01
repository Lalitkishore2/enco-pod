package dev.encopod

import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri

// These labels only select instructions and a public support link. They never authorize device commands.
internal data class DeviceGuide(val title:String,val detail:String,val app:String?=null,val help:String?=null)

internal fun deviceGuide(name:String):DeviceGuide? {
    val model=name.trim().lowercase()
    return when {
        Regex("""\bairpods\b""").containsMatchIn(model) -> DeviceGuide("AirPods",
            "Open the case with both buds inside, then tap Scan for battery. A private signal may show approximate levels. Match it by moving your case. Use an Apple device for Apple-only settings.",
            help="https://support.apple.com/en-euro/guide/airpods/dev499c9718b/web")
        model in setOf("noise buds 1","master buds","master buds 2","master buds open",
            "noise master buds","noise master buds 2","noise master buds open") ->
            DeviceGuide("Noise Audio","Use the Noise app for device EQ and touch actions on supported Master Buds.",
                "com.noise.audio")
        model.startsWith("noise ") -> DeviceGuide("Noise",
            "Check your model’s button shortcuts, charging guide and supported features.",
            help="https://support.gonoise.com/support/solutions")
        model.startsWith("boat ") || model.startsWith("airdopes ") || boatProfile(model)!=null ->
            DeviceGuide("boAt Hearables","Check model support for button assignments, audio modes and firmware in boAt Hearables.",
                "com.boAt.hearables")
        galaxyProfile(model)!=null -> DeviceGuide("Galaxy Wearable",
            "More controls may be available in Galaxy Wearable or in your Galaxy phone’s connected device settings.",
            "com.samsung.android.app.watchmanager")
        heyProfile(model)!=null -> DeviceGuide("HeyMelody",
            "For gestures and firmware, check Bluetooth settings on OPPO and OnePlus phones or use HeyMelody. Close the other app before refreshing here.",
            "com.heytap.headset")
        else -> null
    }
}

@Composable
internal fun MoreDeviceSettings(pair:PairedOutput) {
    if (pair.speaker || !pair.audio) return
    val guide=remember(pair.title) { deviceGuide(pair.title) } ?: return
    val context=LocalContext.current
    Panel {
        Label("More for ${pair.title}")
        Note(guide.detail)
        Action(if (guide.app==null) "${guide.title} support" else "Open ${guide.title}") {
            val intent=guide.app?.let { runCatching { context.packageManager.getLaunchIntentForPackage(it) }.getOrNull() }
            val url=guide.help ?: "https://play.google.com/store/apps/details?id=${guide.app}"
            if ((intent==null || !context.open(intent)) && !context.open(Intent(Intent.ACTION_VIEW,url.toUri()))) {
                Toast.makeText(context,"No app could open this link.",Toast.LENGTH_SHORT).show()
            }
        }
    }
}
