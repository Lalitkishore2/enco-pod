package dev.encopod

/** A missing charge flag is unknown. Never infer an in-ear event from a missing report. */
internal class DockTransition {
    private var bothOut=false
    fun changed(left:Boolean?, right:Boolean?):Boolean {
        val wasOut = bothOut
        bothOut = left==false && right==false
        return wasOut && left!=null && right!=null && left!=right
    }
}

/** Coarse playback totals. Never collect track names, app names, sound levels or raw audio. */
internal class PlaybackWeek(encoded:String?=null, today:Long=0L) {
    private val totals = mutableMapOf<Long,Long>()
    private var previous:Long?=null

    init {
        encoded.orEmpty().split(';').forEach { pair ->
            val parts=pair.split(',',limit=2)
            val date=parts.firstOrNull()?.toLongOrNull()
            val ms=parts.getOrNull(1)?.toLongOrNull()
            if (date!=null && ms!=null && date in today-6..today && ms in 1..86_400_000L) totals[date]=ms
        }
    }
    fun sample(elapsed:Long,day:Long,playing:Boolean) {
        totals.keys.removeAll { it !in day-6..day }
        val last=previous
        previous=elapsed.takeIf {playing}
        if (playing && last!=null && elapsed-last in 1..12_000L) {
            totals[day]=(duration(day)+(elapsed-last)).coerceAtMost(86_400_000L)
        }
    }
    fun clear() { previous=null;totals.clear() }
    fun duration(day:Long)=totals[day] ?: 0L
    fun week(today:Long)=(today-6..today).map(::duration)
    fun encode()=totals.entries.joinToString(";") { "${it.key},${it.value}" }
}

internal class AppProfileGate {
    private var previous:String?=null
    private var manual=false
    fun override() { manual=true }
    fun choose(pkg:String?,rules:Map<String,String>):String? {
        if (pkg!=previous) { previous=pkg; manual=false }
        if (manual || pkg==null) return null
        return rules[pkg]?.takeIf { routineCurve(it) != null }
    }
}

internal const val APP_RULES="sound.rules"
internal const val WEEK_ENABLED="week.enabled"
internal const val WEEK_DATA="week.data"
internal const val PAUSE_ON_DOCK="pause.on.dock"

/** Custom routine settings are immutable copies so changing a draft never changes an app silently. */
internal fun PhoneCurve.routineKey() = "mix:" + encode()

internal fun routineCurve(key:String):PhoneCurve? {
    ListeningPolicy.presets[key]?.let { return PhoneCurve(key,it) }
    if (!key.startsWith("mix:")) return null
    return PhoneCurve.decode(key.removePrefix("mix:"))
}

internal fun routineTitle(key:String):String = if (key.startsWith("mix:"))
    routineCurve(key)?.let { "${it.name} · Custom" } ?: "Unavailable" else key

internal fun soundRules(saved:Set<String>?):Map<String,String> = buildMap {
    saved.orEmpty().forEach {
        val pkg=it.substringBefore('|')
        val preset=it.substringAfter('|',"")
        if (pkg.isNotBlank() && routineCurve(preset) != null) put(pkg,preset)
    }
}
