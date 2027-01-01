package dev.encopod

import java.io.IOException
import java.util.UUID

private const val DUAL = "Dual connection"
private data class HeyModel(
    val id: Int, val name: String,
    val eq: List<String> = emptyList(), val noise: List<Int> = emptyList(),
    val switches: List<Int> = listOf(6), val firstPreset: Int = 0
)

private val heyModels by lazy {
    val listening = listOf(6,4,17)
    val dual = listOf(6,17)
    val ancFirst = listOf(2,1,4)
    val offFirst = listOf(1,2,4)
    val nature = listOf("Nature balance","Bass boost","Clear vocals")
    val bass = listOf("Balanced","Bass","Clear vocals")
    val voice = listOf("Balanced","Clear vocals","Bass")
    val bold = listOf("Balanced","Bass","Clear vocals","Bold")
    val dynamic = listOf("Classic","Dynamic bass","Clear vocals","Clear")
    val strong = listOf("Balanced","Bold","Bass")
    listOf(
        HeyModel(0x061c14,"OnePlus Nord Buds CE",bass+"Gentle"),
        HeyModel(0x062414,"OnePlus Nord Buds 2",listOf("Balanced","Bass","Bold","Clear vocals"),ancFirst),
        HeyModel(0x062c14,"OnePlus Nord Buds 2r",strong),
        HeyModel(0x065014,"OnePlus Nord Buds 3",voice,ancFirst,dual,3),
        HeyModel(0x064414,"OnePlus Nord Buds 3 Pro",voice,offFirst,listening,3),
        HeyModel(0x065854,"OnePlus Nord Buds 3r",bass,switches=dual),
        HeyModel(0x067014,"OnePlus Nord Buds 4",listOf("Balanced","Serenade","Bass Mode"),offFirst,listening),
        HeyModel(0x066814,"OnePlus Nord Buds 4 Pro",bass,offFirst,listening),
        HeyModel(0x062014,"OnePlus Buds Pro 2",bold,offFirst,listening),
        HeyModel(0x063414,"OnePlus Buds Pro 2R",bold,offFirst,listening),
        HeyModel(0x063c14,"OnePlus Buds 3",bass,offFirst,listening),
        HeyModel(0x064014,"OnePlus Buds Pro 3",listOf("Balanced","Bold","Clear vocals","Bass"),offFirst,listening),
        HeyModel(0x065414,"OnePlus Buds 4",voice,offFirst,listening),
        HeyModel(0x060c14,"OnePlus Buds Pro",bold,switches=listOf(4,17)),
        HeyModel(0x061014,"OnePlus Buds Z2",bold,switches=listOf(4)),
        HeyModel(0x061414,"OnePlus Nord Buds",bold,switches=emptyList()),
        HeyModel(0x062410,"OPPO Enco Buds"),
        HeyModel(0x064810,"OPPO Enco Buds2",nature),
        HeyModel(0x068010,"OPPO Enco Buds2 Pro",strong),
        HeyModel(0x06a450,"OPPO Enco Buds3",listOf("Nature balance","Clear vocals","Bass boost"),switches=dual),
        HeyModel(0x06a850,"OPPO Enco Buds3 Pro",listOf("Nature balance","Clear vocals","Bass boost"),switches=dual),
        HeyModel(0x062010,"OPPO Enco Free2",dynamic,ancFirst,listening),
        HeyModel(0x064010,"OPPO Enco Free2i",dynamic,ancFirst,listening),
        HeyModel(0x062810,"OPPO Enco Air Lite"),
        HeyModel(0x063410,"OPPO Enco Air2",nature),
        HeyModel(0x063810,"OPPO Enco Air2 Pro",nature,ancFirst,listOf(6,4)),
        HeyModel(0x064c10,"OPPO Enco Air3",nature,switches=dual),
        HeyModel(0x065c10,"OPPO Enco Air3 Pro",listOf("Nature balance","Bass boost","Natural inspiration"),offFirst,listening),
        HeyModel(0x067010,"OPPO Enco Air3i",nature),
        HeyModel(0x067810,"OPPO Enco Air3s",nature,switches=dual),
        HeyModel(0x069010,"OPPO Enco Air4",nature,ancFirst,dual),
        HeyModel(0x067c10,"OPPO Enco Air4 Pro",nature,offFirst,listening),
        HeyModel(0x06d810,"OPPO Enco Air5",listOf("Ultimate sound","Pure vocals","Thundering bass"),offFirst,listening),
        HeyModel(0x06c410,"OPPO Enco Air5 Pro",listOf("Ultimate sound","Thundering bass","Pure vocals"),offFirst,listening),
        HeyModel(0x063010,"OPPO Enco R",nature+"Gentle"),
        HeyModel(0x063c10,"OPPO Enco X2",listOf("Real","Simple and clear","Punchy"),offFirst,listening),
        HeyModel(0x066810,"OPPO Enco X3i",nature,offFirst,listening),
        HeyModel(0x067410,"OPPO Enco X3",listOf("Ultimate sound","HD clarity","Pure vocals","Thundering bass"),offFirst,listening),
        HeyModel(0x06b810,"OPPO Enco Clip",listOf("Default","Vibrant","Pure vocals"),switches=listening)
    ).associateBy { it.name.lowercase() }
}

internal fun heyProfile(name: String): HardwareProfile? {
    val model = heyModels[name] ?: heyModels["oppo $name"] ?: return null
    return HardwareProfile(model.name.substringBefore(' '),UUID.fromString(Protocol.UUID)) {
        val stream = FrameStream()
        var seq = 0
        var silentId = false
        fun matchesId(data:List<Int>) = data.size >= 3 && data[0]+256*data[1]+65536*data[2] == model.id
        fun request(command: Int, vararg args: Int, optionalId: Boolean = false): List<Int>? {
            val n = ++seq
            send(bytes(0xaa,7+args.size,0,0,command,command shr 8,n,args.size,0,*args))
            if (optionalId) {
                // Some Nord 4 firmware answers battery queries but never replies to 0103.
                val deadline = System.nanoTime() + 450_000_000L
                while (input.available()==0 && System.nanoTime()<deadline) Thread.sleep(25)
                if (input.available()==0) {
                    silentId = true
                    return null
                }
            }
            val byte = ByteArray(1)
            var result: List<Int>? = null
            repeat(8192) {
                input.readFully(byte)
                stream.consume(byte,1) { cmd, index, body ->
                    if (silentId && cmd==0x8103 && index==2 &&
                        (body.firstOrNull()!=0 || !matchesId(body.drop(1)))) throw IOException("Unexpected model")
                    if (index == n && cmd == (command or 0x8000)) result = body
                }
                result?.let { return if (it.firstOrNull() == 0) it.drop(1) else null }
            }
            throw IOException("No HeyMelody reply")
        }
        val capabilities = request(0x0100) ?: return@HardwareProfile
        val nord = reading && model.id == 0x067014 &&
            capabilities == listOf(0xff,0x77,0xd0,0xab,0x45,0x14,0x02,0x8e)
        val id = request(0x0103, optionalId=nord)
        if (!silentId && (id==null || !matchesId(id))) return@HardwareProfile
        fun has(bit: Int) = (capabilities.getOrNull(bit/8) ?: 0) and (1 shl (bit%8)) != 0
        if (reading) request(0x0106)?.let { battery ->
            if (battery.isNotEmpty() && battery[0] in 1..3 && battery.size == 1+2*battery[0]) {
                val parts=battery.drop(1).chunked(2)
                if (parts.all { it.first() in 1..3 } && parts.distinctBy { it.first() }.size==parts.size) {
                    for ((part,level) in parts) {
                        cell(listOf("Left","Right","Case")[part-1],(level and 127).takeIf { it > 0 })
                    }
                }
            }
        }
        if (silentId || batteryOnly) return@HardwareProfile
        if (has(8) && model.noise.isNotEmpty() && wants(NOISE)) {
            fun readNoise(): Int? {
                val data = request(0x010c,1,1) ?: return null
                if (data.size !in 3..6 || data[0] != 1 || data[1] != 1 || data.drop(3).any { it != 0 }) return null
                return offer(NOISE,listOf("Off","ANC","Transparency"),model.noise.indexOf(data[2]))
            }
            readNoise()?.let {
                if (request(0x0404,1,1,model.noise[it]) != null) readNoise()
            }
        }
        if (has(10) && model.eq.isNotEmpty() && wants(ONBOARD_EQ)) {
            fun readEq() = request(0x010f)?.singleOrNull()?.let { offer(ONBOARD_EQ,model.eq,it-model.firstPreset) }
            readEq()?.let {
                if (request(0x0406,it+model.firstPreset) != null) readEq()
            }
        }
        if (has(7)) for (feature in model.switches) {
            val title = when (feature) { 6 -> GAME; 4 -> WEAR; 17 -> DUAL; else -> continue }
            if (!wants(title)) continue
            fun readSwitch(): Int? {
                val data = request(0x010d,1,feature) ?: return null
                if (data.size != 3 || data[0] != 1 || data[1] != feature) return null
                return offer(title,offOn,data[2])
            }
            readSwitch()?.let {
                if (request(0x0403,feature,it) != null) readSwitch()
            }
        }
    }
}
