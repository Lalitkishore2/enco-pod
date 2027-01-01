package dev.encopod

import java.io.IOException
import java.util.UUID

private val galaxyService = UUID.fromString("2e73a4ad-332d-41fc-90e2-16bef06523f2")
private val galaxyLegacy = UUID.fromString("00001102-0000-1000-8000-00805f9b34fd")
private val galaxySuffix = Regex(""" [(][0-9a-f]{4}[)]$""")
private val galaxyEq = listOf("Normal","Bass boost","Soft","Dynamic","Clear","Treble boost")

internal fun galaxyProfile(name: String): HardwareProfile? {
    val model = name.removePrefix("samsung ").replace(galaxySuffix,"")
    val service = when (model) {
        "galaxy buds" -> galaxyLegacy
        "galaxy buds+", "galaxy buds live", "galaxy buds pro" -> serialPort
        "galaxy buds2", "galaxy buds2 pro", "galaxy buds fe", "galaxy buds core",
        "galaxy buds3", "galaxy buds3 pro", "galaxy buds3 fe", "galaxy buds4", "galaxy buds4 pro" -> galaxyService
        else -> return null
    }
    return HardwareProfile("Samsung",service) {
        val legacy = service == galaxyLegacy
        // The extended status is sent by the buds. A name and an open SPP port are insufficient.
        val state = galaxyRead(legacy,0x61)
        if (state.size < 13) return@HardwareProfile
        if (reading) {
            cell("Left",state.u(2).takeIf { it > 0 })
            cell("Right",state.u(3).takeIf { it > 0 })
            if (!legacy) cell("Case",state.u(7).takeIf { it > 0 })
        }
        fun setting(title: String, choices: List<String>, id: Int, offset: Int) {
            val to = offer(title,choices,state.u(offset)) ?: return
            send(galaxyFrame(legacy,id,to))
            val result = galaxyRead(legacy,id,offset)
            if (result.size == 1) offer(title,choices,result.u(0))
        }
        when (model) {
            "galaxy buds","galaxy buds+" -> setting("Ambient sound",offOn,0x80,if (legacy) 7 else 8)
            "galaxy buds live" -> setting("Noise cancellation",offOn,0x98,12)
            else -> {
                val choices = listOf("Off","ANC","Ambient")
                val adaptive = model in setOf("galaxy buds3 pro","galaxy buds4 pro")
                setting(NOISE,if (adaptive) choices + "Adaptive" else choices,0x78,12)
            }
        }
        if (!legacy) {
            val plus = model == "galaxy buds+"
            setting(ONBOARD_EQ,galaxyEq,0x86,if (plus) 11 else 9)
            setting(GAME,offOn,0x85,if (plus) 10 else 8)
        }
    }
}

internal fun galaxyFrame(legacy: Boolean, id: Int, value: Int): ByteArray {
    val data = bytes(id,value)
    val check = data.xmodem()
    return (if (legacy) bytes(0xfe,0,4) else bytes(0xfd,4,0)) + data +
        bytes(check,check shr 8,if (legacy) 0xee else 0xdd)
}

private fun BudWire.galaxyRead(legacy: Boolean, wanted: Int, offset: Int = -1): ByteArray {
    repeat(18) {
        val marker = input.readUnsignedByte()
        if (marker == 0) return@repeat
        if (marker != (if (legacy) 0xfe else 0xfd)) throw IOException("Galaxy frame start")
        val header = input.takeBytes(2).le(0)
        val count = if (legacy) header ushr 8 else header and 0x3ff
        if (count < 3 || (!legacy && header and 0x2000 != 0)) throw IOException("Invalid Galaxy length")
        val frame = input.takeBytes(count)
        val body = frame.copyOf(count-2)
        if (input.readUnsignedByte() != (if (legacy) 0xee else 0xdd) ||
            body.xmodem() != frame.le(count-2)) throw IOException("Galaxy integrity")
        val id = body.u(0)
        // A basic report can arrive on its own. Never infer controls from it.
        if (reading && wanted==0x61 && id==0x60 && body.size >= (if (legacy) 7 else 8)) {
            cell("Left",body.u(2).takeIf { it > 0 })
            cell("Right",body.u(3).takeIf { it > 0 })
            if (!legacy) cell("Case",body.u(7).takeIf { it > 0 })
            if (batteryOnly && reply.battery.isNotEmpty()) return byteArrayOf()
        }
        if (wanted == 0x61 && id == wanted) return body.copyOfRange(1,body.size)
        if (wanted == 0x61) return@repeat
        if (id == 0x61 && body.size >= 14 && offset in 0..12) return bytes(body.u(1+offset))
        // Accept only an acknowledgement containing the actual setting or a mode notification.
        if (id == 0x42 && body.size == 3 && body.u(1) == wanted) return bytes(body.u(2))
        if (body.size == 2 && (id == 0x77 && wanted == 0x78 ||
                id == 0x81 && wanted == 0x80 || id == 0x9b && wanted == 0x98)) return bytes(body.u(1))
    }
    throw IOException("Missing Galaxy status")
}
