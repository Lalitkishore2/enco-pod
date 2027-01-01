package dev.encopod

import kotlin.random.Random

/** One independent contrast per round. Equal peaks give both sides the same input trim. */
internal data class SoundMatchRound(
    private val flipped: Int = Random.nextInt(8),
    val index: Int = 0,
    val result: List<Int> = List(10) { 0 },
    private val heard: Set<Int> = emptySet()
) {
    private companion object {
        val contrasts = listOf(
            listOf( 2,  2,  1,  1, 0, 0, -1, -1, -2, -2),
            listOf(-2, -1, -1,  0, 1, 2,  2,  1,  0, -2),
            listOf( 2,  0, -2, -2, 0, 1,  0, -1,  2,  0)
        )
    }

    val complete get() = index == contrasts.size
    val ready get() = heard.size == 2

    fun sample(side: Int): List<Int> {
        check(!complete)
        require(side in 0..1)
        val normal = (flipped shr index) and 1
        val contrast = contrasts[index]
        return if (side == normal) contrast else contrast.map { -it }
    }

    fun confirm(side: Int, verified: List<Int>?): SoundMatchRound =
        if (verified == sample(side)) copy(heard = heard + side) else this

    fun choose(side: Int?): SoundMatchRound {
        check(ready)
        val next = if (side == null) result else result.zip(sample(side), Int::plus)
        return copy(index = index + 1, result = next, heard = emptySet())
    }
}
