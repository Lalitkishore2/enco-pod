package dev.encopod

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
    val enco = listOf(
        HeyModel(0x061c14,"OnePlus Nord Buds CE",bass+"Gentle"),
        HeyModel(0x062414,"OnePlus Nord Buds 2",listOf("Balanced","Bass","Bold","Clear vocals"),ancFirst),
        HeyModel(0x062c14,"OnePlus Nord Buds 2r",strong),
        HeyModel(0x065014,"OnePlus Nord Buds 3",voice,ancFirst,dual,3),
        HeyModel(0x064414,"OnePlus Nord Buds 3 Pro",voice,offFirst,listening,3),
        HeyModel(0x065854,"OnePlus Nord Buds 3r",listOf("Balanced","Bass","Serenade"),switches=dual+27),
        HeyModel(0x067014,"OnePlus Nord Buds 4",listOf("Balanced","Serenade","Bass Mode"),offFirst,listening+listOf(27,29)),
        HeyModel(0x066814,"OnePlus Nord Buds 4 Pro",bass,offFirst,listening),
        HeyModel(0x062014,"OnePlus Buds Pro 2",bold,offFirst,listening),
        HeyModel(0x063414,"OnePlus Buds Pro 2R",bold,offFirst,listening),
        HeyModel(0x063c14,"OnePlus Buds 3",bass,offFirst,listening),
        HeyModel(0x064014,"OnePlus Buds Pro 3",listOf("Balanced","Bold","Clear vocals","Bass"),offFirst,listening),
        HeyModel(0x065414,"OnePlus Buds 4",voice,offFirst,listening),
        HeyModel(0x060c14,"OnePlus Buds Pro",bold,switches=listOf(4,17)),
        HeyModel(0x061014,"OnePlus Buds Z2",bold,switches=listOf(4)),
        HeyModel(0x061414,"OnePlus Nord Buds",bold),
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
    )
    // realme uses the same envelope but a different mode table and EQ slot order.
    // Each row limits what we ask for even if the firmware replies to unknown switch IDs.
    val realmeEq = listOf("Nature Balance","Bass Boost","Clear Vocals","Clear Bass")
    fun buds(id:Int, variant:String, anc:Boolean, vararg features:Int, eq:Boolean=true) =
        HeyModel(id, "realme " + if (variant.startsWith("TechLife")) variant else "Buds $variant",
            if (eq) realmeEq else emptyList(), if (anc) listOf(1,8,2) else emptyList(),
            listOf(6) + features.toList())
    val realme = listOf(
        buds(0x061412,"T100",false,eq=false),
        buds(0x062812,"T110",false,eq=false),
        buds(0x064412,"T01",false,eq=false),
        buds(0x061812,"Air 3 Neo",false,eq=false),
        buds(0x061012,"Air 3S",false),
        buds(0x062012,"Air 5",true,4,26),
        buds(0x061c12,"Air 5 Pro",true,4,17,26,27),
        buds(0x063412,"Air6",true,4,26),
        buds(0x063012,"Air6 Pro",true,4,17,26,27),
        buds(0x064812,"Air7",true,4,17,26,27),
        buds(0x064c12,"Air7 Pro",true,4,17,26,27),
        buds(0x066812,"Air8",true,4,17,26,27),
        buds(0x066c12,"Air8 Pro",true,4,17,26,27),
        buds(0x064012,"N1",true,17,26,27),
        buds(0x063812,"N1 Pro",true,4,26),
        buds(0x065c12,"Clip",false,17,27),
        buds(0x065052,"T200 Lite",false,17),
        buds(0x065052,"T02",false,17),
        buds(0x065452,"T200",true,17,27),
        buds(0x065852,"T200x",true,17),
        buds(0x062412,"T300",true,27),
        buds(0x063c12,"T310",true,17,26,27),
        buds(0x066452,"T300 Pro",true,4,17,26,27),
        buds(0x066452,"T500 Pro",true,4,17,26,27),
        buds(0x067052,"T500",true,17,27),
        buds(0x067452,"T500 Pro Harry Potter Edition",true,4,17,26,27),
        buds(0x066012,"TechLife Buds",false,17,27),
        buds(0x067852,"TechLife Buds T500 Pro",true,4,17,26,27),
        buds(0x050812,"Wireless 3",true,17,27),
        buds(0x050c12,"Wireless 3 Neo",false,17),
        buds(0x051412,"Wireless 5 ANC",true,17,26,27),
        buds(0x051812,"Wireless 6 Neo",false,17,27),
        buds(0x051c52,"Wireless 6",false,17,27),
        buds(0x052052,"Wireless 6 ANC",true,17,26,27),
        buds(0x051c52,"TechLife Wireless Z3",false,17,27),
        buds(0x052052,"TechLife Wireless Z3ANC",true,17,26,27)
    )
    (enco + realme).associateBy { it.name.lowercase() }
}

// Some models omit 8103 entirely. These signatures are tied to exact model names,
// not family prefixes. The status and battery still have to come from this connection.
private val silentModels = mapOf(
    0x062412 to "eb7550830510",     // realme Buds T300
    0x065854 to "ff74d0a305140006", // Nord Buds 3r
    0x067014 to "ff77d0ab4514028e", // Nord Buds 4
    0x062c14 to "eb7450830510",     // Nord Buds 2r
    0x068010 to "eb7450830510",     // Enco Buds2 Pro
    0x06a850 to "ff74d0a305140202", // Enco Buds3 Pro
    0x067010 to "cb74508b0108",     // Enco Air3i
    0x06d810 to "ff77d0ab0514028e"  // Enco Air5
).mapValues { (_,hex) -> hex.chunked(2).map { it.toInt(16) } }
private val primary = UUID.fromString(Protocol.UUID)
private val alternate = UUID.fromString("00001107-d102-11e1-9b23-00025b00a5a5")
private val alternateFirst = setOf(0x061014,0x062414,0x062c14,0x068010)
private val heySwitches = mapOf(6 to GAME,40 to GAME,4 to WEAR,17 to DUAL,26 to "Wind noise reduction",
    27 to "3D audio",29 to "BassWave")
private val ownCounter = setOf(0x061412,0x062812,0x064412,0x050c12)
private val airSpacing = Regex("""^realme buds air ?([3-8])( pro|s| neo)?$""")

internal fun heyProfile(name: String): HardwareProfile? {
    val spaced = airSpacing.matchEntire(name)?.let {
        val generation=it.groupValues[1]
        "realme buds air" + (if (generation.toInt()<6) " " else "") + generation + it.groupValues[2]
    }
    val model = heyModels[spaced ?: name] ?: heyModels["oppo $name"] ?: return null
    val services = if (model.id in alternateFirst) arrayOf(alternate,primary) else arrayOf(primary)
    return HardwareProfile(model.name.substringBefore(' '),*services) {
        HeySession(this,model).exchange()
    }
}

private class HeySession(private val wire:BudWire, private val model:HeyModel) {
    private val stream = FrameStream()
    private var sequence = 0
    private var idSequence = -1
    private var nextSend = 0L
    private var refused = false
    private var signature = ""
    private val independentCounter = model.id in ownCounter

    private fun matchesId(data:List<Int>):Boolean {
        if (data.size < 3) return false
        val id=data[0]+256*data[1]+65536*data[2]
        if (id==model.id) return true
        // Some model numbers are shared across product lines. Require the reported
        // capability bytes as well as the exact name before accepting a shared ID.
        return when(model.id) {
            0x064810 -> id==0x060c12 && signature=="9b2c5080"
            0x061412 -> id==0x060020 && signature=="8f0c"
            0x061012 -> id==0x200006 && signature=="af1c900204000000"
            0x062012 -> id==0x062414 && signature=="bf0f5a00"
            0x061c12 -> id==0x060c12 && signature=="bf2f5a64"
            0x050812 -> id==0x200005 && signature=="8f1d1a204504"
            else -> false
        }
    }

    // A push or a late answer to a different request cannot satisfy the current read.
    // Use a per-command deadline inside the socket deadline so optional reads can fail independently.
    private fun request(command:Int, vararg args:Int, waitMs:Int=750):List<Int>? {
        val seq=++sequence
        refused=false
        if (command==0x0103) idSequence=seq
        val delayMs=(nextSend-System.nanoTime())/1_000_000
        if (delayMs>0) wire.pause?.invoke(delayMs)
        wire.send(bytes(0xaa,7+args.size,0,0,command,command shr 8,seq,args.size,0,*args))
        val start=System.nanoTime()
        nextSend=start+200_000_000
        val deadline=start+waitMs*1_000_000L
        var response:List<Int>?=null
        val octet=ByteArray(1)
        var remaining=8192
        while (remaining>0 && System.nanoTime()<deadline) {
            if (wire.input.available()==0) {
                val pause=wire.pause ?: break
                pause(15)
                continue
            }
            wire.input.readFully(octet)
            remaining--
            stream.consume(octet,1) { cmd, index, body ->
                if (cmd==0x8103 && ((!independentCounter && index!=idSequence) || body.firstOrNull()!=0 ||
                    !matchesId(body.drop(1)))) wire.rejectIdentity()
                if ((index==seq || independentCounter) && cmd==(command or 0x8000)) response=body
            }
            response?.let {
                refused=it.firstOrNull()!=0
                if (refused && command in 0x0400..0x04ff) {
                    wire.issue=if (command==0x0404 && it.firstOrNull()==14)
                        "Put at least one earbud in your ear before changing noise control."
                    else "The earbuds declined this change. Refresh settings and try again."
                }
                return if (refused) null else it.drop(1)
            }
        }
        return null
    }

    fun exchange() {
        wire.pause?.invoke(300)
        val capabilities=request(0x0100,waitMs=950)
            ?: if (!refused && wire.pause!=null) request(0x0100,waitMs=1100) else null
        if (capabilities.isNullOrEmpty()) {
            wire.issue="The earbuds didn’t answer the settings handshake. Close other earbud apps and retry."
            return
        }
        fun has(bit:Int)=(capabilities.getOrNull(bit/8) ?: 0) and (1 shl (bit%8)) != 0
        signature=capabilities.joinToString("") { it.toString(16).padStart(2,'0') }
        val known=silentModels[model.id]==capabilities
        val product=request(0x0103,waitMs=if (known) 500 else 950)
        val missingId=product==null
        if (missingId && (!known || refused)) {
            wire.issue="This firmware didn’t confirm the model. Use Bluetooth settings for device controls."
            return
        }
        if (wire.readBattery || missingId) request(0x0106)?.let(::battery)
        if (missingId && wire.reply.battery.isEmpty()) {
            wire.issue="The earbuds didn’t confirm a battery level on the settings connection. Wake both buds and retry."
            return
        }
        if (wire.batteryOnly) return
        wire.detail=if (product==null) "Matched the device’s feature and battery reports."
            else "Model ID · "+product.take(3).asReversed().joinToString("") { it.toString(16).padStart(2,'0').uppercase() }
        if (has(8) && model.noise.isNotEmpty() && wire.wants(NOISE)) noise()
        if (has(10) && model.eq.isNotEmpty() && wire.wants(ONBOARD_EQ)) equalizer()
        if (has(7)) switches(has(49))
        if (wire.reply.controls.isEmpty() && wire.issue==null && wire.reading)
            wire.issue="The earbud link opened, but no supported settings answered. Refresh while both buds are awake."
    }

    private fun battery(data:List<Int>) {
        val count=data.firstOrNull() ?: return
        if (count !in 1..3 || data.size!=1+count*2) return
        val parts=data.drop(1).chunked(2)
        if (parts.any { it.first() !in 1..3 } || parts.distinctBy { it.first() }.size!=count) return
        for ((part,raw) in parts) {
            val name=if ("Wireless" in model.name && count==1) "Device" else listOf("Left","Right","Case")[part-1]
            wire.cell(name,(raw and 127).takeIf { it>0 },plugged=raw>=128)
        }
    }

    // Some firmware acknowledges before applying the change. Retry only the read.
    private fun verify(slow:Boolean=false, read:()->Unit) {
        val delays=if (slow) listOf(250L,400L,650L) else listOf(220L,360L)
        for (delay in delays) {
            wire.pause?.invoke(delay)
            read()
            if (wire.reply.confirmed) return
        }
    }

    private fun noise() {
        fun read():Int? {
            val data=request(0x010c,1,1) ?: return null
            if (data.size !in 3..6 || data[0]!=1 || data[1]!=1 || data.drop(4).any { it!=0 }) return null
            val mask=data[2] or ((data.getOrNull(3) ?: 0) shl 8)
            // A level or a child mode can be reported instead of its parent's SET bit.
            val index=when {
                mask in model.noise -> model.noise.indexOf(mask)
                model.noise[1]==8 && mask in setOf(4,16,32) -> 1
                model.noise[0]==1 && mask==8 -> 0
                model.noise[1]==2 && mask in setOf(16,32,64,128) -> 1
                model.noise[2]==4 && mask==256 -> 2
                else -> return null
            }
            return wire.offer(NOISE,listOf("Off","ANC","Transparency"),index)
        }
        val next=read() ?: return
        // T200x can send a push before the acknowledgement and increment the sequence.
        // A missing acknowledgement can only trigger a new read, never another write.
        if (request(0x0404,1,1,model.noise[next])!=null || (model.id==0x065852 && !refused)) verify { read() }
    }

    private fun equalizer() {
        fun read()=request(0x010f)?.singleOrNull()?.let { wire.offer(ONBOARD_EQ,model.eq,it-model.firstPreset) }
        val next=read() ?: return
        if (request(0x0406,next+model.firstPreset)!=null) verify { read() }
    }

    private fun switches(mainGame:Boolean) {
        val features=model.switches.map { if (it==6 && mainGame) 40 else it }
            .filter { wire.wants(heySwitches.getValue(it)) }
        if (features.isEmpty()) return
        val ids=(listOf(5)+features+if (40 in features) listOf(6) else emptyList()).distinct().sorted()
        fun read():Pair<Int,Int>? {
            val data=request(0x010d,ids.size,*ids.toIntArray()) ?: return null
            val count=data.firstOrNull() ?: return null
            if (count !in 1..32 || data.size!=1+2*count) return null
            val values=data.drop(1).chunked(2).filter { it.first() in features }
            if (values.distinctBy { it.first() }.size!=values.size) return null
            for ((key,value) in values) {
                val target=wire.offer(heySwitches.getValue(key),offOn,value) ?: continue
                return key to target
            }
            return null
        }
        val (key,next)=read() ?: return
        if (request(0x0403,key,next)!=null) verify(heySwitches[key]==GAME) { read() }
    }
}
