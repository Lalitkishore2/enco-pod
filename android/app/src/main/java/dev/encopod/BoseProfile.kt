package dev.encopod

import java.io.IOException
import java.util.UUID

private val bmap = UUID.fromString("00000000-deca-fade-deca-deafdecacaff")
private val boseProducts = mapOf(
    "quietcomfort 35" to listOf(0x400c),"qc35" to listOf(0x400c),
    "quietcomfort 35 series 2" to listOf(0x4020),"qc35 ii" to listOf(0x4020),
    "nc 700 headphones" to listOf(0x4024),"qc 45" to listOf(0x4039),"qc45" to listOf(0x4039),
    "quietcomfort headphones" to listOf(0x4075),"qc ultra headphones" to listOf(0x4066),
    "qc ultra 2 hp" to listOf(0x4082),"qc 2 hp" to listOf(0x4083),"soundsport" to listOf(0x4012),
    "soundsport pulse" to listOf(0x4013),"quietcontrol 30" to listOf(0x4014),
    "soundsport free" to listOf(0x4018),"sport earbuds" to listOf(0x402d),
    "quietcomfort earbuds" to listOf(0x402f,0x0023),"sport open earbuds" to listOf(0x403a,0x4097),
    "qc earbuds ii" to listOf(0x4064),"ultra open earbuds" to listOf(0x4068),
    "qc ultra earbuds" to listOf(0x4072),"qc ultra 2 earbuds" to listOf(0x4062),
    "ultra open 2 earbuds" to listOf(0x4089)
)
private val toneBands = listOf("Bass","Midrange","Treble","Low mids","High mids")

internal fun boseProfile(name: String): HardwareProfile? {
    val model = name.removePrefix("bose ")
    val products = boseProducts[model] ?: boseProducts[model.replace("quietcomfort ","qc ")] ?: return null
    return HardwareProfile("Bose",serialPort,bmap) {
        if (bose(0,1)?.isNotEmpty() != true) return@HardwareProfile
        val info = bose(0,3) ?: return@HardwareProfile
        if (info.size < 2) return@HardwareProfile
        val product = info.u(0)*256 + info.u(1)
        if (product !in products) return@HardwareProfile
        if (!batteryOnly) detail="Product ID · "+product.toString(16).padStart(4,'0').uppercase()
        if (readBattery) bose(2,2)?.let { levels ->
            if (levels.size in 1..3) cell("Device",levels.u(0))
            else if (levels.size % 4 == 0) for (i in levels.indices step 4) {
                val label = listOf("Device","Right","Left","Case").getOrNull(levels.u(i+3)) ?: continue
                cell(label,levels.u(i))
            }
        }
        fun simple(title: String, fn: Int, choices: List<String> = offOn) {
            if (!wants(title)) return
            repeat(2) {
                val value = bose(1,fn)?.singleOrNull() ?: return
                val target = offer(title,choices,value.toInt()) ?: return
                bose(1,fn,target) ?: return
            }
        }
        if (product == 0x400c || product == 0x4020) simple(NOISE,6,listOf("Off","High","Wind","Low"))
        if (toneBands.any(::wants)) {
            fun readTone(): Pair<Int,Int>? {
                val bands = bose(1,7) ?: return null
                if (bands.size !in 4..20 || bands.size % 4 != 0) return null
                val ids = (bands.indices step 4).map { bands.u(it+3) }
                if (ids.distinct().size != ids.size) return null
                for (i in bands.indices step 4) {
                    val min = bands[i].toInt()
                    val max = bands[i+1].toInt()
                    val id = bands.u(i+3)
                    val label = toneBands.getOrNull(id) ?: continue
                    if (min !in -20..0 || max !in 0..20 || min == max) continue
                    val target = offer(label,(min..max).map { if (it > 0) "+$it" else "$it" },bands[i+2]-min)
                    if (target != null) return (min+target) to id
                }
                return null
            }
            readTone()?.let { (level,id) ->
                if (bose(1,7,level,id) != null) readTone()
            }
        }
        simple("Auto play and pause",24)
        simple("Auto answer calls",27)
    }
}

private fun BudWire.bose(block: Int, function: Int, vararg values: Int): ByteArray? {
    send(bytes(block,function,if (values.isEmpty()) 1 else 2,values.size,*values))
    repeat(12) {
        val header = input.takeBytes(4)
        val payload = input.takeBytes(header.u(3))
        if (header.u(0) == block && header.u(1) == function) when (header.u(2) and 15) {
            3 -> return payload
            4 -> return null
        }
    }
    throw IOException("No Bose reply")
}
