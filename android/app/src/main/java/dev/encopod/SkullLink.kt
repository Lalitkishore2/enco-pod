package dev.encopod

import java.io.DataInputStream
import java.io.IOException

// Airoha RACE module reads and transient controls only. See VERIFICATION.md for sources.
internal enum class SkullMode(val module: Int, val label: String) {
    OFF(5,"Off"), ANC(5,"ANC"), AWARE(5,"Stay-Aware"),
    GAME_OFF(6,"Off"), GAME_ON(6,"On")
}

internal class SkullLink(
    private val input: DataInputStream,
    private val output: (ByteArray) -> Unit
) {
    private fun send(command: Int, vararg body: Int) {
        val bytes = ByteArray(6 + body.size)
        bytes[0] = 5
        bytes[1] = 0x5a
        bytes[2] = (2 + body.size).toByte()
        bytes[4] = command.toByte()
        bytes[5] = (command shr 8).toByte()
        body.forEachIndexed { i, value -> bytes[6+i] = value.toByte() }
        output(bytes)
    }

    private fun word() = input.readUnsignedByte() or (input.readUnsignedByte() shl 8)

    private fun response(command: Int, module: Int? = null, indication: Boolean = false): ByteArray? {
        repeat(12) {
            if (input.readUnsignedByte() != 5) throw IOException("Invalid RACE header")
            val type = input.readUnsignedByte()
            val count = word()
            if (count !in 2..1004) throw IOException("Invalid RACE length")
            val id = word()
            val data = input.takeBytes(count-2)
            if (id != command || (type != 0x5b && !(indication && type == 0x5d))) return@repeat
            if (indication && type == 0x5b && data.size == 1 && data.u(0) == 0) return@repeat
            if (module == null) return data
            if (data.size < 3 || data.le(0) != module) return@repeat
            if (data.u(2) != 0) return null
            return data.copyOfRange(3,data.size)
        }
        return null
    }

    private fun current(module: Int): Int? {
        send(0x0901,module,0)
        return response(0x0901,module)?.firstOrNull()?.toInt()
    }

    fun battery(cell: (String,Int?) -> Unit, boatSingle:Boolean?=null) {
        send(0x0cd4)
        val side = response(0x0cd4) ?: return
        if (side.size != 2 || side.u(0) != 0 || side.u(1) !in 0..1) return
        val primary = if (side.u(1) == 1) "Right" else "Left"
        val partner = if (primary == "Left") "Right" else "Left"

        fun readBud(role: Int, label: String) {
            send(0x0cd6,role)
            val reply = response(0x0cd6,indication=true) ?: return
            if (reply.size == 3 && reply.u(0) == 0 && reply.u(1) == role) cell(label,reply.u(2))
        }
        fun readCase() {
            send(0x000b)
            val box = response(0x000b,indication=true) ?: return
            if (box.size == 2 && box.u(0) == 0 && box.u(1) in 1..100) cell("Case",box.u(1))
        }
        readBud(0,if (boatSingle==true) "Device" else primary)
        if (boatSingle!=null) {
            if (!boatSingle) readCase()
            return
        }
        val chip = readKey(0x1002)?.decodeToString()?.take(6)
        if (chip == "AB1562") {
            // Only relay the fixed battery read to a single, explicitly identified peer.
            send(0x0d00)
            val peers = response(0x0d00)
            if (peers != null && peers.size % 2 == 0) {
                val pos = (peers.indices step 2).singleOrNull { peers.u(it) == 5 }
                if (pos != null) {
                    val destination = peers.u(pos+1)
                    send(0x0d01,5,destination,5,0x5a,3,0,0xd6,0x0c,0)
                    val answer = response(0x0d01,indication=true)
                    val header = bytes(5,destination,5,0x5d,5,0,0xd6,0x0c,0,0)
                    if (answer?.size == 11 && answer.copyOf(10).contentEquals(header)) cell(partner,answer.u(10))
                }
            }
        } else if (chip?.startsWith("AB155") == true || chip?.startsWith("AB158") == true ||
            chip in listOf("AB1565","AB1568")) readBud(1,partner)
        readCase()
    }

    fun read(module: Int): SkullMode? {
        require(module == 5 || module == 6)
        val value = current(module) ?: return null
        return if (module == 5) when (value) {
            0 -> SkullMode.OFF
            in 1..4 -> SkullMode.ANC
            in 9..11 -> SkullMode.AWARE
            else -> null
        } else when (value) {
            0 -> SkullMode.GAME_OFF
            1 -> SkullMode.GAME_ON
            else -> null
        }
    }

    private fun readKey(key: Int): ByteArray? {
        send(0x0a00,key,key shr 8,0xe8,3)
        val reply = response(0x0a00) ?: return null
        if (reply.size < 2 || reply.le(0) != reply.size-2) return null
        return reply.copyOfRange(2,reply.size)
    }

    // Read only the chip, layout and existing preset table. Never program coefficients or slots.
    fun presets(active: Boolean, choose: (List<String>,Int) -> Int?) {
        val chip = readKey(0x1002)?.decodeToString()?.take(6) ?: return
        val modern = when {
            chip.startsWith("AB158") -> true
            chip == "AB1565" || chip == "AB1568" -> (readKey(0x1001)?.firstOrNull()?.toInt() ?: return) > 1
            chip.startsWith("AB155") || chip == "AB1562" -> false
            else -> return
        }
        val base = if (modern) 0xe402 else 0xf234
        val coefficients = if (modern) 0xe410 else 0xf260
        val path = readKey(base-1) ?: return
        if (path.size < 2 || path.le(0) !in 0..12 || path.size < 2+4*path.le(0)) return
        val slot = (0 until path.le(0)).firstOrNull { path.u(3+4*it) == 0 }
        val key = if (slot == null) base else path.le(4+4*slot)
        if (key !in base until coefficients) return
        val groups = readKey(key) ?: return
        if (groups.size < 2 || groups.le(0) !in 3..4) return
        val keys = mutableSetOf<Int>()
        var pos = 2
        repeat(groups.le(0)) { index ->
            if (pos+2 > groups.size) return
            val entries = groups.le(pos)
            pos += 2
            if (entries !in 1..12 || pos+entries*4 > groups.size) return
            val filter = groups.le(pos+2)
            if (filter == 0 || filter == 0xffff || !keys.add(filter)) return
            if (index == 3 && filter != coefficients+28) return
            if (index < 3 && filter in coefficients+28..coefficients+31) return
            pos += entries*4
        }
        val labels = listOf("Music","Podcast",if (active) "Bass boost" else "Movie","Custom").take(keys.size)
        val group = current(0) ?: return
        if (group !in 1..labels.size) return
        val index = choose(labels,group-1) ?: return
        if (index !in labels.indices || index+1 == group) return
        send(0x0900,0,0,index+1)
        response(0x0900,0) ?: return
        val actual = current(0) ?: return
        if (actual in 1..labels.size) choose(labels,actual-1)
    }

    fun change(module: Int, choose: (SkullMode) -> SkullMode?): SkullMode? {
        val current = read(module) ?: return null
        val next = choose(current) ?: return current
        require(module == next.module)
        if (current == next) return current
        when (next) {
            SkullMode.OFF -> send(0x0e06,0,11,1)
            SkullMode.ANC -> send(0x0e06,0,10,3,0,1)
            SkullMode.AWARE -> send(0x0e06,0,10,4,4,1)
            SkullMode.GAME_ON -> send(0x1101,0xa4,0)
            SkullMode.GAME_OFF -> send(0x1101,0xa5,0)
        }
        return read(next.module)
    }
}
