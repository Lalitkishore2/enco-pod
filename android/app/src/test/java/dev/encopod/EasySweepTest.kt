package dev.encopod

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

/** Enumerate every possible Easy group and every target, including opposing clipped bands. */
class EasySweepTest {
    @Test fun everyEarbudAndPhoneGroupReachesTheRequestedLevel() {
        var count=0
        fun checkGroup(size:Int, range:IntRange, adjust:(List<Int>,Int) -> List<Int>) {
            var cases=1
            repeat(range.count()) { cases*=13 }
            repeat(cases) { code ->
                var digits=code
                val original=List(size) { i ->
                    if (i in range) (digits % 13 - 6).also { digits/=13 } else i % 9 - 4
                }
                for (target in -6..6) {
                    val next=adjust(original,target)
                    check(next.size==original.size)
                    val actual=(range.sumOf { next[it] }.toDouble()/range.count()).roundToInt()
                    check(target==actual) { "$range in $original at $target → $next" }
                    check(next.indices.all { if (it in range) next[it] in -6..6 else next[it]==original[it] })
                    count++
                }
            }
        }
        val base=Protocol.newEq
        for (ids in base.frequencies.indices.groupBy { EqShape.band(base.frequencies[it]) }.values) {
            checkGroup(base.gains.size,ids.first()..ids.last()) { values,target ->
                EqShape.adjust(base.copy(gains=values),ids,target).gains
            }
        }
        assertEquals(30_927,count)
        for ((_,range) in PhoneCurve.ranges) checkGroup(10,range) { values,target ->
            PhoneCurve.adjust(values,range,target)
        }
        assertEquals(459_342,count)
    }
}
