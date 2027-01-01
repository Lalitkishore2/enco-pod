package dev.encopod

import java.io.IOException
import java.util.UUID

// boAt uses different protocols even within the same product line. Require the matching service.
internal fun boatProfile(name:String):HardwareProfile? {
    val model=name.removePrefix("boat ")
    val neckband=model.startsWith("rockerz ") || model=="nirvana 525anc"
    when (model) {
        "rockerz plus 450 anc","nirvana eutopia 2 anc","airdopes prime 702 anc","airdopes proclip" ->
            return HardwareProfile("boAt",UUID.fromString("b6632277-0642-458b-a7a0-23fb1dc92c93"),serialPort) {
                readBluetrum(model.startsWith("airdopes "),model!="airdopes proclip")
            }
        "airdopes flex 454 anc","nirvana 525anc","nirvana lucid","nirvana space",
        "rockerz 255 pro+","rockerz 330 pro","rockerz 333","rockerz 333 pro" ->
            return HardwareProfile("boAt",UUID.fromString("00000000-0000-0000-0099-aabbccddeeff"),supportsSettings=false) {
                if (reading) SkullLink(input,send).battery(::cell,neckband)
            }
        "nirvana crystl","nirvana ion","nirvana ion anc","nirvana ion anc pro","nirvana iris",
        "rockerz 150 pro","rockerz 255 anc","rockerz trinity gen 2","rockerz trinity grande" -> Unit
        else -> return null
    }
    return HardwareProfile("boAt",UUID.fromString("00007034-0000-1000-8000-00805f9b34fb")) {
        fun query(code:Int):ByteArray {
            send(wuqiFrame(1,code))
            repeat(6) {
                val head=input.takeBytes(9)
                if (!head.copyOf(5).contentEquals(bytes(9,255,0,0,1))) throw IOException("Unexpected header")
                val size=head.le(7)
                if (size !in 10..256) throw IOException("Unexpected size")
                val data=input.takeBytes(size-10)
                if (input.readByte()!=(head.sum()+data.sum()).toByte()) throw IOException("Invalid checksum")
                if (head.u(5)==1 && head.u(6)==code) return data
            }
            throw IOException("No matching response")
        }
        val levels=query(5)
        if (neckband && levels.size==1) cell("Device",levels.u(0).takeIf { it>0 })
        else if (!neckband && levels.size in 2..3) {
            cell("Left",levels.u(0).takeIf { it>0 })
            cell("Right",levels.u(1).takeIf { it>0 })
            if (levels.size==3) cell("Case",levels.u(2).takeIf { it>0 })
        } else return@HardwareProfile
        if (batteryOnly || reply.battery.isEmpty()) return@HardwareProfile
        fun setting(title:String,read:Int,write:Int,values:List<String> = offOn) {
            if (!wants(title)) return
            fun check():Int? {
                val data=query(read)
                if (data.size!=1) return null
                return offer(title,values,data.u(0))
            }
            val target=check() ?: return
            send(wuqiFrame(2,write,target))
            check()
        }
        if (model.contains(" anc") || model=="nirvana crystl" || model=="nirvana iris")
            setting(NOISE,12,5,listOf("Off","ANC","Ambient"))
        if (!neckband) setting(WEAR,9,4)
        if (model!="nirvana ion") setting("Dual connection",10,8)
        if (model in listOf("nirvana crystl","nirvana iris","rockerz 255 anc"))
            setting("Spatial audio",11,if (neckband) 6 else 7)
    }
}

private fun wuqiFrame(group:Int,code:Int,vararg data:Int):ByteArray {
    val head=bytes(8,238,0,0,0,group,code,10+data.size,0,*data)
    return head+head.sum().toByte()
}
