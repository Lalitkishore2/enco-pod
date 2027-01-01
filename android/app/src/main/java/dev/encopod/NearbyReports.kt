package dev.encopod

// ScanResult RSSI is in dBm. Link RSSI from a connected Classic device has different semantics.
internal fun advertisementRssi(value:Int) = value in -127..126

internal data class RadioBattery(
    val model:String, val cells:Map<String,Int>, val charging:Set<String> = emptySet(), val approximate:Boolean=false
) {
    val label get() = cells.entries.joinToString("   ") { (name,value) ->
        val title=when(name) { "Left" -> "L"; "Right" -> "R"; else -> name }
        "$title " + (if (approximate) "≈" else "") + "$value%" + if (name in charging) " ↑" else ""
    }
}

// Manufacturer data after Android strips the company ID. Ignore the private tail.
internal fun airPodsReport(data:ByteArray):RadioBattery? {
    if (data.size!=27 || data.u(0)!=7 || data.u(1)!=25 || data.u(2)!=1 || data.u(4)!=0x20) return null
    val model=when (data.u(3)) {
        0x02 -> "AirPods"
        0x0f -> "AirPods 2"
        0x13 -> "AirPods 3"
        0x19,0x1b -> "AirPods 4"
        0x36,0x30 -> "AirPods 5"
        0x0e -> "AirPods Pro"
        0x14,0x24 -> "AirPods Pro 2"
        0x27 -> "AirPods Pro 3"
        0x0a,0x1f,0x2d -> "AirPods Max"
        else -> return null
    }
    val values=linkedMapOf<String,Int>()
    val charging=mutableSetOf<String>()
    fun add(name:String,level:Int,mask:Int) {
        if (level>10) return
        values[name]=level*10
        if (data.u(7) and mask != 0) charging+=name
    }
    if (model=="AirPods Max") add("Device",data.u(6) and 15,16)
    else {
        val left=data.u(5) and 32 != 0
        add("Left",if (left) data.u(6) and 15 else data.u(6) shr 4,if (left) 16 else 32)
        add("Right",if (left) data.u(6) shr 4 else data.u(6) and 15,if (left) 32 else 16)
        add("Case",data.u(7) and 15,64)
    }
    return if (values.isEmpty()) null else RadioBattery(model,values,charging,true)
}

internal data class NearbyReading(val id:String, val name:String, val level:Int, val at:Long,
    val battery:RadioBattery?, val batteryAt:Long)

// Private advertisers are never written to the selected pair's settings or history.
internal class NearbyReports(private val title:String) {
    private val recent=linkedMapOf<String,NearbyReading>()
    val apple=title.contains("airpods",true)
    fun clear()=recent.clear()
    fun accept(id:String, name:String?, level:Int, at:Long, battery:RadioBattery?) {
        if (!usablePairAddress(id) || !advertisementRssi(level)) return
        val previous=recent[id]
        if (previous!=null && previous.at>at) return
        val same=name!=null && (title.equals(name,true) || (isModel(title) && isModel(name)))
        val model=when {
            same -> title
            apple && battery?.approximate==true -> battery.model
            previous!=null && name==null && at-previous.at<=4500 -> previous.name
            else -> return
        }
        if (recent.size>=5 && id !in recent) return
        recent[id]=NearbyReading(id,model,level,at,battery ?: previous?.battery,
            if (battery!=null) at else previous?.batteryAt ?: 0L)
    }
    fun fresh(now:Long):List<NearbyReading> {
        recent.entries.removeAll { now-it.value.at !in 0..4500L }
        return recent.values.map { if (now-it.batteryAt>4500) it.copy(battery=null) else it }
    }
}
