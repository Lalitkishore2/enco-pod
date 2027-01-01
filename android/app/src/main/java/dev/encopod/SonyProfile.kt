package dev.encopod

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID

private val mdr1 = UUID.fromString("96cc203e-5068-46ad-b32d-e316f5e069ba")
private val mdr2 = UUID.fromString("956c7b26-d49a-4ba8-b03f-b17d393cb6e2")
private val sonyModels = setOf(
    "wh-1000xm2","wh-1000xm3","wh-1000xm4","wh-1000xm5","wh-1000xm6","wh-ch720n",
    "wh-ch520","wh-ch530","wh-ch730n","wh-h900n","wh-h910n","wh-xb700","wh-xb900n","wh-xb910n",
    "wf-1000xm3","wf-1000xm4","wf-1000xm5","wf-1000xm6","wf-sp800n","wf-c500",
    "wf-c510","wf-c700n","wf-c710n","wi-c100","wi-sp600n","ult wear","ult",
    "linkbuds","linkbuds s","linkbuds uc","linkbuds open","linkbuds fit","linkbuds clip"
)

internal fun sonyProfile(name: String): HardwareProfile? {
    if (name.removePrefix("sony ") !in sonyModels || name == "ult") return null
    return HardwareProfile("Sony",mdr2,mdr1) { service ->
        val link = Mdr(this)
        val v2 = service == mdr2
        if (link.query(0,0).size != (if (v2) 8 else 4)) return@HardwareProfile
        val features = link.query(6,0)
        val step = if (v2) 2 else 1
        if (features.size < 3 || features.size != 3+step*features.u(2)) return@HardwareProfile
        val functions = (3 until features.size step step).map { features.u(it) }
        if (readBattery) {
            val sources = if (v2) mapOf(0x21 to 1,0x29 to 9,0x20 to 0,0x28 to 8,0x22 to 2,0x2a to 10)
                else mapOf(0x15 to 1,0x11 to 0,0x18 to 2)
            val seen = mutableSetOf<Int>()
            for ((fn,kind) in sources) {
                if (fn !in functions || !seen.add(kind and 7)) continue
                val value = link.query(if (v2) 0x22 else 0x10,kind)
                if (value.size < 4) continue
                when (kind and 7) {
                    0 -> cell("Device",value.u(2))
                    1 -> if (value.size >= 6) {
                        cell("Left",value.u(2).takeIf { it > 0 })
                        cell("Right",value.u(4).takeIf { it > 0 })
                    }
                    2 -> cell("Case",value.u(2))
                }
            }
        }
        if (batteryOnly) return@HardwareProfile
        val types = if (v2) mapOf(0x6d to 0x19,0x6c to 0x18,0x6b to 0x17,0x6a to 0x16,0x68 to 0x15)
            else mapOf(0x62 to 2,0x61 to 1)
        val type = types.entries.firstOrNull { it.key in functions }?.value
        if (type!=null && wants(NOISE)) {
            val status = link.query(0x66,type)
            sonyMode(status,type)?.let { update ->
                link.set(update)
                sonyMode(link.query(0x66,type),type)
            }
        }
        if (wants(SONY_EQ)) {
            val eqTypes=if (v2) listOf(0,2) else listOf(1,3)
            val eqType=eqTypes.firstOrNull { 0x50+it in functions } ?: return@HardwareProfile
            sonyEqualizer(link,eqType)
        }
    }
}

private const val SONY_EQ = "Sony EQ"
private val sonyPresets=mapOf(0 to "Off",1 to "Rock",2 to "Pop",3 to "Jazz",4 to "Dance",5 to "EDM",
    6 to "R&B / Hip-hop",7 to "Acoustic",16 to "Bright",17 to "Excited",18 to "Mellow",19 to "Relaxed",
    20 to "Vocal",21 to "Treble boost",22 to "Bass boost",23 to "Speech")

// Only select factory IDs from this session's capability reply. Never send band values or user slots.
private fun BudWire.sonyEqualizer(link:Mdr,type:Int) {
    val caps=link.query(0x50,type)
    if (caps.size<5 || caps.u(2)>32 || caps.u(4) !in 2..64) return
    val ids=linkedSetOf<Int>()
    var at=5
    repeat(caps.u(4)) {
        if (at+2>caps.size || !ids.add(caps.u(at))) return
        at+=2+caps.u(at+1)
    }
    if (at!=caps.size) return
    val choices=ids.filter { it in sonyPresets }
    if (choices.size<2) return
    fun read():Int? {
        val state=link.query(0x56,type)
        if (state.size<4 || state.size!=4+state.u(3) || state.u(3) !in listOf(0,caps.u(2)) ||
            (4 until state.size).any { state.u(it)>=caps.u(3) }) return null
        val preset=state.u(2)
        if (preset in 0xa0..0xa5 && preset in ids)
            detail="A custom Sony curve is active. Select a factory preset in Sound Connect to use Sony EQ here."
        return offer(SONY_EQ,choices.map(sonyPresets::getValue),choices.indexOf(preset))
    }
    val target=read() ?: return
    link.set(bytes(0x58,type,choices[target],0))
    pause?.invoke(200)
    read()
}

// Preserve every unrelated byte, including voice focus, ambient level and adaptation settings.
private fun BudWire.sonyMode(status: ByteArray, type: Int): ByteArray? {
    val next = status.copyOf()
    next[0] = 0x68
    val choices = listOf("Off","ANC","Ambient")
    if (type == 1) {
        if (status.size != 4 || status.u(2) != 0) return null
        next[3] = (offer(NOISE,offOn,status.u(3)) ?: return null).toByte()
    } else if (type == 2) {
        if (status.size != 8 || status.u(2) !in 0..1 || status.u(3) !in listOf(0,2)) return null
        val high = if (status.u(3) == 2) 2 else 1
        if (status.u(4) !in 0..high) return null
        val mode = if (status.u(2) == 0) 0 else if (status.u(4) == 0) 2 else 1
        val target = offer(NOISE,choices,mode) ?: return null
        next[2] = if (target == 0) 0 else 0x11
        if (target != 0) next[4] = if (target == 1) high.toByte() else 0
    } else {
        val sizes = when (type) {
            0x17 -> 7..8
            0x18 -> 7..7
            0x19 -> 9..9
            else -> 8..8
        }
        if (status.size !in sizes || (2..4).any { status.u(it) !in 0..1 }) return null
        val mode = if (status.u(3) == 0) 0 else 1+status.u(4)
        val target = offer(NOISE,choices,mode) ?: return null
        next[2] = 1
        next[3] = if (target == 0) 0 else 1
        if (target != 0) next[4] = (target-1).toByte()
        if (target == 1 && next.size == 8 && next.u(5) == 0) next[5] = 2
    }
    return next
}

private class Mdr(private val wire: BudWire) {
    private var sequence = 0
    private var received = -1

    fun query(command: Int, kind: Int) = exchange(bytes(command,kind),true)
    fun set(data: ByteArray) { exchange(data,false) }

    private fun exchange(message: ByteArray, read: Boolean): ByteArray {
        wire.send(sonyFrame(12,sequence,message))
        var accepted = false
        var response: ByteArray? = null
        repeat(24) {
            val packet = frame()
            val n = packet.u(1)
            when (packet.u(0)) {
                1 -> if (packet.size == 7 && n == (sequence xor 1)) accepted = true
                12,14 -> {
                    wire.send(sonyFrame(1,n xor 1,byteArrayOf()))
                    if (received == n) return@repeat
                    received = n
                    if (packet.u(0) == 12 && packet.size >= 9 && packet.u(6) == message.u(0)+1 &&
                        packet.u(7) == message.u(1)) response = packet.copyOfRange(6,packet.lastIndex)
                }
            }
            if (accepted && (!read || response != null)) {
                sequence = sequence xor 1
                return response ?: byteArrayOf()
            }
        }
        throw IOException("Incomplete Sony exchange")
    }

    private fun frame(): ByteArray {
        val source = wire.input
        if (source.readUnsignedByte() != 0x3e) throw IOException("Sony frame start")
        val data = ByteArrayOutputStream()
        while (data.size() < 4096) {
            when (val b = source.readUnsignedByte()) {
                0x3c -> {
                    val raw = data.toByteArray()
                    if (raw.size < 7 || raw.u(1) > 1 || raw.le(2) != 0 ||
                        raw.u(4)*256+raw.u(5) != raw.size-7 ||
                        (raw.dropLast(1).sumOf { it.toInt() } and 255) != raw.u(raw.lastIndex))
                        throw IOException("Invalid Sony packet")
                    return raw
                }
                0x3d -> {
                    val low = source.readUnsignedByte()
                    if (low !in 0x2c..0x2e) throw IOException("Sony escape")
                    data.write(low+16)
                }
                0x3e -> throw IOException("Nested Sony packet")
                else -> data.write(b)
            }
        }
        throw IOException("Oversized Sony packet")
    }
}

internal fun sonyFrame(kind: Int, sequence: Int, data: ByteArray): ByteArray {
    val raw = bytes(kind,sequence,0,0,data.size shr 8,data.size) + data
    val out = ByteArrayOutputStream()
    out.write(0x3e)
    for (byte in raw + raw.sumOf { it.toInt() }.toByte()) {
        if (byte.toInt() in 0x3c..0x3e) {
            out.write(0x3d)
            out.write(byte-16)
        } else out.write(byte.toInt())
    }
    out.write(0x3c)
    return out.toByteArray()
}
