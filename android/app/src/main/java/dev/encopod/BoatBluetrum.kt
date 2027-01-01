package dev.encopod

import java.io.ByteArrayOutputStream
import java.io.IOException

// boAt ABmate information records. Ignore notifications and write acknowledgements.
// Only a complete reply to our outstanding read can supply the state for a change.
private fun BudWire.boatInfo(sequence:Int,tags:List<Int>):Map<Int,ByteArray> {
    send(bytes(sequence,0x27,1,0,tags.size*2,*tags.flatMap { listOf(it,0) }.toIntArray()))
    val data=ByteArrayOutputStream()
    var count=0
    var index=0
    repeat(24) {
        val frame=input.takeBytes(5)
        val chunk=input.takeBytes(frame.u(4))
        if (frame.u(0)!=sequence || frame.u(1)!=0x27 || frame.u(2)!=2) return@repeat
        val parts=(frame.u(3) shr 4)+1
        if (index==0) count=parts
        if (count!=parts || (frame.u(3) and 15)!=index || chunk.isEmpty()) throw IOException("Invalid boAt fragment")
        data.write(chunk)
        if (++index<count) return@repeat
        val body=data.toByteArray()
        val fields=mutableMapOf<Int,ByteArray>()
        var at=0
        while (at<body.size) {
            if (at+2>body.size) throw IOException("Missing field length")
            val id=body.u(at)
            val end=at+2+body.u(at+1)
            if (end>body.size || id in fields) throw IOException("Invalid boAt field")
            fields[id]=body.copyOfRange(at+2,end)
            at=end
        }
        return fields
    }
    throw IOException("Missing boAt information")
}

internal fun BudWire.readBluetrum(buds:Boolean,noise:Boolean) {
    val tags=when {
        batteryOnly -> listOf(1,2)
        noise -> listOf(1,2,12,24,25)
        else -> listOf(1,2,25)
    }
    var version:ByteArray?=null
    for (seq in listOf(0,2)) {
        val fields=boatInfo(seq,tags)
        val firmware=fields[2]?.takeIf { it.size in 1..8 && it.any { b-> b.toInt()!=0 } } ?: return
        if (version!=null && !firmware.contentEquals(version)) rejectIdentity()
        version=firmware
        val levels=fields[1]?.takeIf { it.size==1 || it.size==3 }?.map { it.toInt() and 127 } ?: return
        if (levels.none { it in 1..100 } || levels.any { it>100 && it!=127 }) return
        if (readBattery) {
            if (buds && levels.size==3) {
                levels.forEachIndexed { i,n -> cell(listOf("Left","Right","Case")[i],n.takeIf { it in 1..100 }) }
            } else cell("Device",levels.first().takeIf { it in 1..100 })
        }
        if (batteryOnly) return
        detail="Firmware "+firmware.joinToString(".") { (it.toInt() and 255).toString() }
        fun current(id:Int)=fields[id]?.singleOrNull()?.toInt() ?: -1
        val mode=current(12)
        val next=when {
            noise && wants(NOISE) && mode in 0..5 -> offer(NOISE,listOf("Off","ANC","Ambient"),if (mode>2) 1 else mode)
                ?.let { bytes(1,0x35,1,0,3,1,1,it) }
            else -> null
        } ?: (if (noise) offer("Spatial audio",offOn,current(24))?.let { bytes(1,0x32,1,0,1,it) } else null)
          ?: offer("Dual connection",offOn,current(25))?.let { bytes(1,0x33,1,0,3,1,1,it) }
          ?: return
        send(next)
        pause?.invoke(200)
    }
}
