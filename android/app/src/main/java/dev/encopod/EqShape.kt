package dev.encopod

import kotlin.math.ln
import kotlin.math.roundToInt

/** Starting points for the editor. These curves are local suggestions, independent of OPPO's three slots. */
internal object EqShape {
    val ideas = linkedMapOf(
        "Balanced" to listOf(0,0,0,0,0,0),
        "Bass" to listOf(4,2,0,-1,0,1),
        "Voices" to listOf(-2,-1,2,3,1,0),
        "Warm" to listOf(2,2,1,0,-1,-2),
        "Detail" to listOf(-1,0,0,2,3,2),
        "Cinema" to listOf(3,1,-1,2,1,2)
    )

    fun start(eq: CustomEq, title: String): CustomEq {
        val gains = ideas.getValue(title)
        val hz = Protocol.newEq.frequencies
        return eq.copy(gains=eq.frequencies.map { f ->
            val j = hz.indexOfFirst { it >= f }
            when {
                j < 0 -> gains.last()
                j == 0 -> gains.first()
                else -> {
                    val a = hz[j-1].toDouble()
                    val t = ln(f/a)/ln(hz[j]/a)
                    (gains[j-1] + t*(gains[j]-gains[j-1])).roundToInt()
                }
            }.coerceIn(eq.min,eq.max)
        })
    }

    fun band(hz: Int) = when {
        hz <= 300 -> "Bass"
        hz < 4000 -> "Voices"
        else -> "Treble"
    }
    fun db(n: Int) = (if (n>0) "+" else "") + n + " dB"
    fun label(hz: Int) = if (hz >= 1000 && hz%1000==0) "${hz/1000}k" else hz.toString()

    // Shift the whole group relative to the drag's initial curve, preserving any fine adjustments.
    fun adjust(eq: CustomEq, group: List<Int>, target: Int): CustomEq {
        if (group.isEmpty()) return eq
        val mean = group.map { eq.gains[it] }.average().roundToInt()
        val goal = target.coerceIn(eq.min,eq.max)
        val adjusted = eq.gains.toMutableList()
        group.forEach { i ->
            adjusted[i] = when (goal) {
                eq.min,eq.max -> goal
                else -> (adjusted[i] + goal - mean).coerceIn(eq.min,eq.max)
            }
        }
        // A clipped band can leave the slider at the wrong level. Distribute the
        // difference only when rounding the new average would miss the request.
        val sum = group.sumOf { adjusted[it] }
        if ((sum.toDouble()/group.size).roundToInt() != goal) {
            var left = goal*group.size - sum
            val step = if (left > 0) 1 else -1
            while (left != 0) {
                for (i in group) {
                    if (left == 0) break
                    if (adjusted[i]+step in eq.min..eq.max) {
                        adjusted[i] += step
                        left -= step
                    }
                }
            }
        }
        return eq.copy(gains=adjusted)
    }
    fun invalidName(text: String, slots: List<CustomEq>, id: Int): String? = when {
        text.isBlank() -> "Enter a preset name."
        text.any(Char::isISOControl) -> "Use a single line of text."
        text.trim().encodeToByteArray().size > 20 -> "Shorten the name to 20 bytes. Some characters need more than one."
        slots.any { it.id == id && (it.name == text || it.name == text.trim()) } -> null
        slots.any { it.id != id && it.name.equals(text.trim(),true) } -> "This name is already on your buds. Choose another."
        else -> null
    }
    fun confirmed(request: CustomEq, reported: CustomEq) =
        (request.id == 0 || request.id == reported.id) &&
            (request.name == reported.name || request.name.trim() == reported.name) &&
            request.gains == reported.gains && request.frequencies == reported.frequencies &&
            request.min == reported.min && request.max == reported.max

    fun same(a: CustomEq, b: CustomEq) = a.id==b.id && a.name==b.name && a.gains==b.gains &&
        a.frequencies==b.frequencies && a.min==b.min && a.max==b.max

    fun encode(p: CustomEq) = listOf(p.id,p.min,p.max,p.frequencies.joinToString(","),p.gains.joinToString(","),p.name).joinToString("|")
    fun decode(raw: String): CustomEq? = runCatching {
        val a=raw.split('|',limit=6)
        val eq=CustomEq(a[0].toInt(),a[5],a[3].split(',').map(String::toInt),
            a[4].split(',').map(String::toInt),a[1].toInt(),a[2].toInt())
        require(eq.id==0 || eq.id in Protocol.customIds)
        require(eq.frequencies.size in 1..10 && eq.gains.size==eq.frequencies.size)
        require(eq.frequencies.all { it in 1..24000 } && eq.frequencies.zipWithNext().all { it.first<it.second })
        require(eq.min in -6..-1 && eq.max in 1..6 && eq.gains.all { it in eq.min..eq.max })
        eq
    }.getOrNull()
}
