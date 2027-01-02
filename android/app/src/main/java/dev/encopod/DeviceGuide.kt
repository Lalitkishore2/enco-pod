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
    val boat=model.removePrefix("boat ")
    val noise=model.removePrefix("noise ")
    val bose=model.removePrefix("bose ")
    return when {
        Regex("""\bairpods max\b""").containsMatchIn(model) -> DeviceGuide("AirPods Max",
            "Use the headphones for volume and listening modes. Apple-specific settings need an Apple device.",
            help="https://support.apple.com/airpods")
        Regex("""\bairpods\b""").containsMatchIn(model) -> DeviceGuide("AirPods",
            (if ("airpods pro" in model || "airpods 4 with anc" in model || "airpods 4 (anc)" in model)
                "Hold either stem until the chime to cycle listening modes. " else "") +
                "Open the case with both buds inside, then tap Scan for battery. Move the case to match its signal. Levels may be approximate. Apple-only settings need an Apple device.",
            help="https://support.apple.com/en-euro/guide/airpods/dev499c9718b/web")
        model in setOf("beats fit pro","beats studio buds +","beats studio buds+") ->
            DeviceGuide("Beats","Choose whether holding each earbud changes noise control, calls your assistant or adjusts volume.","com.apple.bnd")
        model in setOf("beats solo 4","beats studio pro","beats solo3 wireless","beats solo pro","beats studio3 wireless",
            "beats solo buds","beats powerbeats fit","beats powerbeats pro 2") ->
            DeviceGuide("Beats","Check the Beats app for supported controls and device information.","com.apple.bnd")
        noise in setOf("airwave max 6","master buds max") ->
            DeviceGuide("Noise Audio","Check the listening modes and EQ for these headphones in Noise Audio.","com.noise.audio")
        model=="noise buds 1" || noise in setOf("master buds","master buds 2","master buds open","alt buds open") ->
            DeviceGuide("Noise Audio",when (noise) {
                "alt buds open" -> "Use Noise Audio for custom EQ, Find and touch controls."
                "master buds" -> "Tap either earbud four times to switch spatial audio. Customize taps in Noise Audio."
                else -> "Use Noise Audio to check EQ and touch controls for this model."
            },"com.noise.audio")
        model.startsWith("noise ") || noise in setOf("alt buds s","alt buds s pro") -> DeviceGuide("Noise",when(noise) {
            "alt buds s" -> "Hold either side for 2 seconds to switch Game mode."
            "alt buds s pro" -> "Hold the left earbud for Game mode or the right for ANC."
            "buds solo" -> "In Basic mode, hold the right earbud for 2 seconds to switch to ANC."
            else -> "Check your model’s button shortcuts, charging guide and supported features."
        },
            help="https://support.gonoise.com/support/solutions")
        boat=="rockerz 518" -> DeviceGuide("boAt Rockerz 518",
            "Use the headphone buttons for playback and volume. Save your EQ and volume ceiling here.",
            help="https://support.boat-lifestyle.com/articles/rockerz-wireless/rockerz-518/621d0b562b115f64864d7eec")
        (boat.startsWith("rockerz ") || boat.startsWith("nirvanaa ") || boat in
            setOf("nirvana 751 anc","nirvana eutopia","rockid rush","sailor play","immortal 1300")) && boatProfile(model)==null ->
            DeviceGuide("boAt","Use the headphone buttons for device controls. Check the model guide for shortcuts.",
                help="https://support.boat-lifestyle.com/")
        model.startsWith("boat ") || model.startsWith("airdopes ") || boatProfile(model)!=null ->
            DeviceGuide("boAt Hearables",when (boat) {
                "airdopes 800" -> "Hold left for 3 seconds to switch Dolby and Signature. Hold right for 3 seconds to switch BEAST and Signature."
                "airdopes 141 elite anc" -> "Hold right for 3 seconds for Off, Ambient or ANC. Hold left for 3 seconds for Signature or Balanced."
                else -> "Check model support for button assignments, audio modes and firmware in boAt Hearables."
            },"com.boAt.hearables")
        galaxyProfile(model)!=null -> DeviceGuide("Galaxy Wearable",
            "More controls may be available in Galaxy Wearable or in your Galaxy phone’s connected device settings.",
            "com.samsung.android.app.watchmanager")
        model.startsWith("realme buds ") || model.startsWith("realme techlife ") ->
            DeviceGuide("realme Link","Check realme Link for your model’s touch controls, sound settings and updates. Close it before refreshing here.","com.realme.link")
        heyProfile(model)!=null -> DeviceGuide("HeyMelody",
            "For gestures and firmware, check Bluetooth settings on OPPO and OnePlus phones or use HeyMelody. Close the other app before refreshing here.",
            "com.heytap.headset")
        model.removePrefix("anker ").startsWith("soundcore ") ->
            DeviceGuide("soundcore",if (model.endsWith("soundcore space a40"))
                "Hold either earbud for 2 seconds to switch listening modes. Change the shortcut under Controls in soundcore."
                else "Check your model’s EQ, shortcuts and updates in soundcore.","com.oceanwing.soundcore")
        honorProfile(model)!=null -> DeviceGuide("HONOR AI Space",
            "Open the device card for additional controls on supported HONOR models.","com.hihonor.magichome")
        model.startsWith("earfun ") -> DeviceGuide("EarFun Audio",
            "Check your model’s EQ, controls and firmware in EarFun Audio.","com.corelink.earfun")
        model.removePrefix("skullcandy ")=="sesh anc" -> DeviceGuide("Skullcandy",
            "Adjust Stay-Aware strength and check presets in the Skullcandy app.","app.skullcandy")
        nothingProfile(model)!=null -> DeviceGuide("Nothing X",
            "Check your model’s gestures, EQ and firmware in Nothing X.","com.nothing.smartcenter")
        sonyProfile(model)!=null -> DeviceGuide("Sony | Sound Connect",
            "Use Sound Connect for additional listening modes and device updates.","com.sony.songpal.mdr")
        boseProfile(model)!=null -> if (bose.startsWith("qc35") || bose.startsWith("quietcomfort 35") ||
            bose.startsWith("soundsport") || bose=="quietcontrol 30") DeviceGuide("Bose Connect",
            "Use Bose Connect to manage paired devices and check for updates.","com.bose.monet")
            else DeviceGuide("Bose","Check model support and settings in the Bose app.","com.bose.bosemusic")
        huaweiProfile(model)!=null -> DeviceGuide("HUAWEI",
            "Open the earbud card in AI Life to check gestures, battery and noise control on supported models.",
            help="https://consumer.huawei.com/en/support/content/en-us15828842/")
        model.removePrefix("google ").startsWith("pixel buds") -> DeviceGuide("Google Pixel Buds",
            "On Pixel phones, open Connected devices and tap the gear by your buds. Elsewhere use Google Pixel Buds.",
            "com.google.android.apps.wearables.maestro.companion")
        model.startsWith("redmi buds ") || model.startsWith("xiaomi buds ") ->
            DeviceGuide("Xiaomi Earbuds",if (model=="redmi buds 5 pro")
                "Hold an earbud for ANC or Transparency. Use Xiaomi Earbuds for custom EQ."
                else "Check your model’s gestures and listening modes in Xiaomi Earbuds.","com.mi.earphone")
        model.startsWith("jabra elite ") -> DeviceGuide("Jabra Sound+",if (model=="jabra elite 10")
            "Outside calls, press left for ANC or HearThrough. Add Off under Headset settings → General."
            else "Check available sound modes and button assignments in Jabra Sound+.","com.jabra.moments")
        model.startsWith("jbl tune ") || model.startsWith("jbl live ") || model.startsWith("jbl tour ") ->
            DeviceGuide("JBL Headphones",if (model=="jbl live beam 3") "Change volume and EQ on the case screen."
                else "Check available presets, gestures and audio modes for your model.","jbl.stc.com")
        model.removePrefix("sennheiser ") in setOf("momentum true wireless 3","momentum true wireless 4","mtw3","mtw4") ->
            DeviceGuide("Smart Control Plus","Check EQ, noise control and transparency modes.","com.sonova.chb.control")
        else -> null
    }
}

@Composable
internal fun MoreDeviceSettings(pair:PairedOutput,listed:ListedModel?=null) {
    if (pair.speaker || !pair.audio) return
    val guide=remember(pair.title,listed) { deviceGuide(listed?.name ?: pair.title) }
    if (guide==null) {
        if (listed!=null && pair.controlLevel()=="Phone controls")
            Note(listed.detail.takeIf { it.isNotEmpty() && listed.support=="Phone controls" }
                ?: "Use this device’s buttons for built-in settings. Phone EQ and playback are saved separately.")
        else if (pair.hardware?.supportsSettings!=true)
            Note("No built-in controls are known for this model. Phone EQ and playback settings are saved separately for this device.")
        return
    }
    val context=LocalContext.current
    val intent=remember(context,guide.app) {
        guide.app?.let { runCatching { context.packageManager.getLaunchIntentForPackage(it) }.getOrNull() }
    }
    Panel {
        PanelHeading(13,"More for ${pair.title}")
        if (pair.hardware?.supportsSettings!=true) Note("Phone EQ and playback are saved separately for this device.")
        Note(guide.detail)
        val label=when {
            guide.app==null -> "${guide.title} support"
            intent==null -> "${guide.title} on Google Play"
            else -> "Open ${guide.title}"
        }
        Action(label) {
            val url=guide.help ?: "https://play.google.com/store/apps/details?id=${guide.app}"
            if ((intent==null || !context.open(intent)) && !context.open(Intent(Intent.ACTION_VIEW,url.toUri()))) {
                Toast.makeText(context,"No app could open this link.",Toast.LENGTH_SHORT).show()
            }
        }
    }
}
