package dev.encopod

import java.io.IOException
import java.util.UUID

// Offsets in the 01 01 body, never the RFCOMM header. No serial number is stored.
// See protocol/research/SETTINGS-18.md for the field and model sources.
private enum class Scale(val max: Int, val offset: Int = 0) {
    FIFTHS(5), TENTHS(10), INDEXED(10,1), PERCENT(100);

    fun percent(raw: Int) = (raw+offset).takeIf { it in offset..max }?.let { it*100/max }
}

private data class ScModel(
    val id: String, val minSize: Int, val serial: Int, val scale: Scale = Scale.FIFTHS,
    val noise: Int = -1, val width: Int = 6, val case: Int = -1, val caseScale: Scale = scale,
    val game: Int = -1, val dual: Int = -1, val touch: Int = -1, val wear: Int = -1
) {
    val stereo get() = serial == 14 || serial == 16
}

private val soundcoreModels by lazy {
    val models = mutableMapOf<String,ScModel>()
    fun add(names: String, entry: ScModel) {
        for (name in names.split('|')) models["soundcore "+name.lowercase()]=entry
    }
    add("Q20i",ScModel("A3004",41,7,noise=35,dual=41))
    add("Q11i",ScModel("A3005",48,7,Scale.INDEXED,dual=41))
    add("Life Q35|Q35",ScModel("A3027",61,44,noise=35,width=4,wear=60))
    add("Life Q30|Q30",ScModel("A3028",60,44,noise=35,width=4))
    add("Life Tune|Tune|Life Tune XR",ScModel("A3029",60,44,noise=35,width=4))
    add("Life Tune Pro",ScModel("A3030",61,44,noise=35,width=4,wear=60))
    add("Life 2 Neo",ScModel("A3033",34,17,wear=33))
    add("Space One|CS 30Q",ScModel("A3035",92,7,noise=69,dual=82))
    add("Space Q45",ScModel("A3040",135,7,noise=49,dual=62))
    add("Space One Pro",ScModel("A3062",87,7,Scale.INDEXED,noise=69,dual=79))
    add("C30i",ScModel("A3330",67,14,case=35,touch=45,dual=47))
    add("AeroClip",ScModel("A3388",62,14,Scale.INDEXED,case=35,touch=45,dual=47))
    add("V20i",ScModel("A3876",82,14,Scale.INDEXED,game=79,dual=81))
    add("Space A40",ScModel("A3936",131,16,noise=117,case=124,caseScale=Scale.PERCENT,
        game=130,dual=127,touch=123))
    add("Life P2 Mini",ScModel("A3944",73,16,touch=72))
    add("Liberty 4 NC",ScModel("A3947",158,16,noise=126,width=7,case=139,game=143,touch=144))
    add("A20i|A25i",ScModel("A3948",88,16,touch=72))
    add("P20i|P25i|R50i",ScModel("A3949",73,16,game=71,touch=72))
    add("Liberty 3 Pro",ScModel("A3952",140,16,noise=121,case=130,touch=127,wear=128))
    add("P40i",ScModel("A3955",143,16,noise=119,width=7,case=37,dual=135,touch=134))
    add("Liberty 5",ScModel("A3957",154,16,Scale.INDEXED,noise=119,width=7,case=37,
        game=146,dual=130,touch=145,wear=144))
    add("A30i",ScModel("A3958",91,16,Scale.TENTHS,noise=64,width=7,dual=73,touch=72))
    add("P30i|R50i NC",ScModel("A3959",91,16,Scale.TENTHS,noise=64,width=7,game=78,dual=73,touch=72))
    add("Sport X20",ScModel("A3968",130,16,noise=117,case=37,dual=126,touch=127))
    add("C50i",ScModel("D1101",58,14,Scale.INDEXED,dual=53))
    add("P31i|R60i NC",ScModel("D1202",139,16,Scale.INDEXED,noise=119,width=8,case=37,touch=128,dual=131))
    models.toMap()
}

private const val SC_PREFIX = "0cf12d31-fac3-4553-bd80-d6832e7"
private const val SC_STATE = 0x0101

internal fun soundcoreProfile(name: String): HardwareProfile? {
    val key=name.removePrefix("anker ")
    val model=soundcoreModels[key] ?: return null
    val suffix=when (key) {
        "soundcore p25i" -> "b394a"
        "soundcore r50i" -> "b394b"
        else -> if (model.id.startsWith("A")) "b"+model.id.drop(1) else model.id.lowercase()
    }
    val vendor=UUID.fromString(SC_PREFIX+suffix)
    return HardwareProfile("soundcore",vendor,serialPort) { SoundcoreSession(this,model).exchange() }
}

private fun ByteArray.scChecksum() = sumOf { it.toInt() and 255 }.toByte()

private class SoundcoreSession(private val wire: BudWire, private val model: ScModel) {
    private fun send(cmd: Int, data: ByteArray = byteArrayOf()) {
        val size=data.size+10
        val packet=bytes(8,238,0,0,0,cmd shr 8,cmd,size,size shr 8)+data
        wire.send(packet+packet.scChecksum())
    }

    private fun reply(cmd: Int): ByteArray {
        repeat(10) {
            val head=wire.input.takeBytes(9)
            if (head.u(0)!=9 || head.u(1)!=255 || head.le(2)!=0 || head.u(4)>1)
                throw IOException("Invalid soundcore header")
            val count=head.le(7)-10
            if (count !in 0..1024) throw IOException("Invalid soundcore size")
            val body=wire.input.takeBytes(count)
            if ((head+body).scChecksum()!=wire.input.readByte()) throw IOException("Invalid soundcore sum")
            if ((head.u(5) shl 8)+head.u(6)!=cmd) return@repeat
            if (head.u(4)==0) {
                wire.issue="The device declined the request. Refresh settings to check its current state."
                throw IOException("Refused")
            }
            return body
        }
        throw IOException("No matching soundcore reply")
    }

    private fun version(state:ByteArray, offset:Int):String? {
        val value=String(state,offset,5,Charsets.US_ASCII)
        return value.takeIf { it.matches(Regex("[0-9]{2}[.][0-9]{2}")) }
    }

    private fun readState():ByteArray {
        send(SC_STATE)
        val data=reply(SC_STATE)
        if (data.size<model.minSize) wire.rejectIdentity()
        val prefix=String(data,model.serial,4,Charsets.US_ASCII)
        if (prefix!=model.id.drop(1)) wire.rejectIdentity()
        val versions=if (model.stereo) listOfNotNull(version(data,model.serial-10),version(data,model.serial-5))
            else listOfNotNull(version(data,model.serial-5))
        if (versions.isEmpty()) wire.rejectIdentity()
        wire.detail="Model ${model.id} · Firmware "+versions.distinct().joinToString(" / ")
        if (model.stereo) {
            wire.cell("Left",model.scale.percent(data.u(2)))
            wire.cell("Right",model.scale.percent(data.u(3)))
            if (model.case>=0) wire.cell("Case",model.caseScale.percent(data.u(model.case)))
        } else wire.cell("Device",model.scale.percent(data.u(0)))
        return data
    }

    fun exchange() {
        val state=readState()
        if (wire.batteryOnly) return
        val change=controls(state) ?: return
        send(change.first,change.second)
        reply(change.first)
        wire.pause?.invoke(300)
        controls(readState())
    }

    private fun controls(data:ByteArray):Pair<Int,ByteArray>? {
        if (model.noise>=0 && wire.wants(NOISE)) {
            val modes=data.copyOfRange(model.noise,model.noise+model.width)
            val order=listOf(2,0,1)
            val target=wire.offer(NOISE,listOf("Off","ANC","Transparency"),order.indexOf(modes.u(0)))
            if (target!=null) {
                // Preserve independent strengths, profiles and flags from this same connection.
                modes[0]=order[target].toByte()
                if (model.id in setOf("A3004","A3958","A3959","D1202"))
                    modes[4]=(modes.u(4) and 1).toByte()
                if (model.id=="A3958" || model.id=="A3959")
                    modes[5]=if (modes.u(5)==1) 1 else 0
                if (model.id=="A3968") modes[5]=(-1).toByte()
                if (model.id=="D1202") modes[2]=if (modes.u(2)==1) 1 else 0
                return 0x0681 to modes
            }
        }
        fun setting(name:String, at:Int, cmd:Int):Pair<Int,ByteArray>? {
            if (at !in data.indices || !wire.wants(name)) return null
            val next=wire.offer(name,offOn,data.u(at)) ?: return null
            return cmd to bytes(next)
        }
        val gameAllowed=when(model.id) {
            "A3959" -> listOf(6,11).all { (version(data,it) ?: "") >= "01.60" }
            "A3947" -> data.u(146)==0
            else -> true
        }
        if (gameAllowed) {
            val command=if (model.id=="A3947" || model.id=="A3957") 0x1085 else 0x0187
            setting(GAME,model.game,command)?.let { return it }
        }
        if (model.id!="A3936" || data.u(126)==0)
            setting("Dual connection",model.dual,0x0b84)?.let { return it }
        setting(WEAR,model.wear,0x0181)?.let { return it }
        return setting("Touch tones",model.touch,0x0183)
    }
}
