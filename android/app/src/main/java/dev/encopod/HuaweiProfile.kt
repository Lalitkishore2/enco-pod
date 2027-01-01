package dev.encopod

import java.io.IOException

private val huaweiAnc = setOf(
    "freebuds 4i","freebuds 5i","freebuds 6i","freebuds 7i","freebuds 4","freebuds 4e",
    "freebuds 5","freebuds 6","freebuds 7","freebuds pro","freebuds pro 2","freebuds pro 2+",
    "freebuds pro 3","freebuds pro 4","freebuds pro 5","freebuds se 4 anc","freebuds se 5 max",
    "freebuds lipstick","freebuds lipstick 2","freebuds studio","freebuds neo","freelace pro 2"
)
private val huaweiBattery = setOf("freebuds se","freebuds se 2","freebuds se 3","freeclip","freeclip 2","freearc")

internal fun huaweiProfile(name: String): HardwareProfile? {
    val model = name.removePrefix("huawei ")
    if (model !in huaweiAnc && model !in huaweiBattery) return null
    return HardwareProfile("Huawei",serialPort,supportsSettings=model in huaweiAnc) {
        if (readBattery) {
            val status = huaweiGet(1,8,bytes(1,0,2,0,3,0))
            val parts = status[2]
            if (parts != null && parts.size in 2..3) {
                parts.indices.forEach { cell(listOf("Left","Right","Case")[it],parts.u(it)) }
            } else status[1]?.singleOrNull()?.let { cell("Device",it.toInt()) }
        }
        if (model !in huaweiAnc || !wants(NOISE)) return@HardwareProfile
        val options = listOf("Off","ANC","Awareness")
        repeat(2) {
            val state = huaweiGet(0x2b,0x2a,bytes(1,0))[1] ?: return@HardwareProfile
            if (state.size != 2 || state.u(0) !in 0..4) return@HardwareProfile
            val mode = offer(NOISE,options,state.u(1)) ?: return@HardwareProfile
            // A GET returns level then mode. A SET takes mode first. Levels are mode-specific.
            huaweiSend(0x2b,4,bytes(1,2,mode,if (state.u(0) == 0) 0 else 0xff))
        }
    }
}

internal fun BudWire.huaweiSend(service: Int, command: Int, tags: ByteArray) {
    val frame = bytes(0x5a,0,tags.size+3,0,service,command) + tags
    val crc = frame.xmodem()
    send(frame + bytes(crc shr 8,crc))
}

internal fun BudWire.huaweiGet(service: Int, command: Int, query: ByteArray): Map<Int,ByteArray> {
    huaweiSend(service,command,query)
    // Some firmware omits individual replies. Keep time for the other settings on this socket.
    val deadline = System.nanoTime() + 1_250_000_000L
    repeat(12) {
        while (pause!=null && input.available()==0) {
            if (System.nanoTime() >= deadline) return emptyMap()
            pause.invoke(15)
        }
        val start = input.readUnsignedByte()
        val size = input.readUnsignedShort()
        if (start != 0x5a || size !in 3..1024) throw IOException("Huawei header")
        val frame = input.takeBytes(size)
        if ((bytes(start,size shr 8,size) + frame).xmodem() != input.readUnsignedShort())
            throw IOException("Huawei checksum")
        if (frame.u(0) != 0 || frame.u(1) != service || frame.u(2) != command) return@repeat
        val tags = mutableMapOf<Int,ByteArray>()
        var pos = 3
        while (pos < size) {
            if (pos+2 > size) throw IOException("Missing tag length")
            val tag = frame.u(pos++)
            val end = pos + 1 + frame.u(pos)
            if (end > size || tag in tags) throw IOException("Malformed Huawei response")
            tags[tag] = frame.copyOfRange(pos+1,end)
            pos = end
        }
        return tags
    }
    throw IOException("Missing Huawei status")
}
