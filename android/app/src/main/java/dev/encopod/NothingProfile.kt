package dev.encopod

import java.io.IOException
import java.util.UUID

private val nothingService = UUID.fromString("aeac4a03-dff5-498f-843a-34487cf133eb")
private val nothingModels = mapOf(
    "nothing ear (2)" to listOf(0xb155), "nothing ear (stick)" to listOf(0xb157),
    "nothing ear (a)" to listOf(0xb162), "nothing ear" to listOf(0xb171),
    "nothing ear (3)" to listOf(0xb173), "nothing ear (open)" to listOf(0xb174),
    "nothing ear (3a)" to listOf(0xb190), "cmf buds pro" to listOf(0xb163),
    "cmf neckband pro" to listOf(0xb164), "cmf buds" to listOf(0xb168),
    "cmf buds pro 2" to listOf(0xb172,0xb187,0xb195), "cmf buds 2" to listOf(0xb179),
    "cmf buds 2 plus" to listOf(0xb184), "cmf buds 2a" to listOf(0xb185),
    "nothing headphone (1)" to listOf(0xb170), "cmf headphone pro" to listOf(0xb175),
    "nothing headphone (a)" to listOf(0xb186,0xb198), "nothing headphone (1) pro" to listOf(0xb192),
    "cmf clip pro" to listOf(0xb189), "cmf buds neo" to listOf(0xb193)
)
private val nothingNoise = mapOf(5 to "Off",7 to "Transparency",1 to "High",2 to "Mid",3 to "Low",4 to "Adaptive")

internal fun nothingProfile(name: String): HardwareProfile? {
    val ids = nothingModels[name] ?: nothingModels["nothing $name"] ?: return null
    return HardwareProfile(if (name.startsWith("cmf ")) "CMF" else "Nothing",nothingService) {
        var seq = 0
        fun request(command: Int, vararg data: Int): ByteArray? {
            val n = seq++
            if (n > 0) Thread.sleep(40)
            val frame = bytes(0x55,0x60,1,command,command shr 8,data.size,0,n) + bytes(*data)
            val crc = frame.modbus()
            send(frame + bytes(crc,crc shr 8))
            repeat(12) {
                val head = input.takeBytes(8)
                if (head.u(0) != 0x55 || head.u(1) and 0xe0 !in listOf(0x20,0x60) || head.u(2) != 1)
                    throw IOException("Nothing frame")
                val body = input.takeBytes(head.le(5))
                if ((head + body).modbus() != input.takeBytes(2).le(0)) throw IOException("Nothing checksum")
                if (head.le(3) == (command and 0x7fff) && head.u(7) == n)
                    return body.takeIf { head.u(1) and 31 == 0 }
            }
            throw IOException("Missing Nothing reply")
        }

        if (ids.first() !in listOf(0xb155,0xb162)) request(0xc001) ?: return@HardwareProfile
        val product = request(0xc01c) ?: return@HardwareProfile
        if (product.size != 2 || product.le(0) !in ids) return@HardwareProfile
        val id = product.le(0)
        if (!batteryOnly) detail="Product ID · "+id.toString(16).uppercase()

        fun entries(data: ByteArray?): List<Pair<Int,Int>> {
            if (data == null || data.isEmpty() || data.size != 1+data.u(0)*2) return emptyList()
            return List(data.u(0)) { data.u(1+2*it) to data.u(2+2*it) }
        }
        if (readBattery) for ((key,level) in entries(request(0xc007))) {
            val label = when (key) { 2 -> "Left"; 3 -> "Right"; 4 -> "Case"; 6 -> "Device"; else -> continue }
            cell(label,level and 127)
        }
        val modes = when (id) {
            0xb157,0xb174,0xb189 -> emptyList()
            0xb168,0xb185 -> listOf(5,7,1)
            0xb163 -> listOf(5,7,1,2,3)
            else -> nothingNoise.keys.toList()
        }
        if (wants(NOISE) && modes.isNotEmpty()) {
            val labels = modes.map { nothingNoise.getValue(it) }
            fun readNoise(): Int? {
                val values = request(0xc01e,3) ?: return null
                if (values.size % 3 != 0) return null
                val pos = (values.indices step 3).singleOrNull { values.u(it) == 1 } ?: return null
                return offer(NOISE,labels,modes.indexOf(values.u(pos+1)))
            }
            readNoise()?.let {
                request(0xf00f,1,modes[it],0) ?: return@HardwareProfile
                readNoise()
            }
        }
        if (wants(GAME)) {
            fun readLag() = request(0xc041)?.firstOrNull()?.let { offer(GAME,offOn,2-it.toInt()) }
            readLag()?.let {
                request(0xf040,2-it) ?: return@HardwareProfile
                readLag()
            }
        }
        if (wants(WEAR) && id !in setOf(0xb174,0xb164,0xb185,0xb175,0xb198,0xb186,0xb189,0xb193)) {
            fun readWear() = entries(request(0xc00e)).singleOrNull { it.first == 1 }?.let { offer(WEAR,offOn,it.second) }
            readWear()?.let {
                request(0xf004,1,1,it) ?: return@HardwareProfile
                readWear()
            }
        }
    }
}

internal fun ByteArray.modbus(): Int {
    var crc = 0xffff
    for (b in this) {
        crc = crc xor (b.toInt() and 255)
        repeat(8) { crc = (crc ushr 1) xor if (crc and 1 != 0) 0xa001 else 0 }
    }
    return crc
}
