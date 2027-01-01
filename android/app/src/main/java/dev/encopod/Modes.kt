package dev.encopod

internal data class ListeningMode(
    val name: String,
    val noise: Int? = null,
    val eq: Int? = null,
    val game: Int? = null,
    val minutes: Int = 0
) {
    fun encode() = listOf(noise ?: -1, eq ?: -1, game ?: -1, minutes, name.trim()).joinToString("|")

    fun changes(buds: BudsState): List<ModeChange> = buildList {
        fun include(key: String, target: Int?) {
            val current = reading(buds, key) ?: return
            if (target != null && current != target) add(ModeChange(key, current, target))
        }
        include("noise", noise)
        include("eq", eq)
        include("game", game)
    }

    fun supported(buds: BudsState) = listOf(
        "noise" to noise, "eq" to eq, "game" to game
    ).any { (key, target) -> target != null && reading(buds, key) != null }

    companion object {
        val defaults = listOf(
            ListeningMode("Focus", 1, 0, 0),
            ListeningMode("Transit", 2, 2, 0),
            ListeningMode("Gaming", 1, 1, 1)
        )
        val durations = listOf(0, 1, 5, 15, 30)

        fun decode(text: String?, fallback: ListeningMode): ListeningMode {
            val parts = text?.split('|', limit = 5) ?: return fallback
            if (parts.size != 5 || parts[4].isBlank() || parts[4].length > 20) return fallback
            val values = parts.take(4).map { it.toIntOrNull() ?: return fallback }
            if (values[0] !in -1..2 || values[1] !in -1..2 || values[2] !in -1..1 ||
                values[3] !in durations || values.take(3).all { it < 0 }) return fallback
            return ListeningMode(parts[4].trim(), values[0].takeIf { it >= 0 },
                values[1].takeIf { it >= 0 }, values[2].takeIf { it >= 0 }, values[3])
        }

        // A custom preset cannot be restored with the built-in preset selector.
        fun reading(buds: BudsState, key: String): Int? = when (key) {
            "noise" -> buds.noise?.takeIf { it in 0..2 }
            "eq" -> buds.eq?.takeIf { it in 0..2 && buds.custom.orEmpty().none { preset -> preset.selected } }
            "game" -> buds.game?.let { if (it) 1 else 0 }
            else -> null
        }
    }
}

internal data class ModeChange(val key: String, val before: Int, val after: Int) {
    fun reversed() = ModeChange(key, after, before)
}

/** An observed manual change permanently relinquishes that setting, even if later changed back. */
internal class ModeRestore {
    private val overridden = mutableSetOf<String>()
    private val applied = mutableListOf<ModeChange>()

    fun confirmed(change: ModeChange) { applied.add(change) }
    fun manual(key: String) { overridden.add(if (key == "custom") "eq" else key) }
    fun observe(buds: BudsState) {
        for (change in applied) {
            if (ListeningMode.reading(buds, change.key) != change.after) manual(change.key)
        }
    }
    fun allowed(change: ModeChange, buds: BudsState) =
        change.key !in overridden && ListeningMode.reading(buds, change.key) == change.before

    fun pending(buds: BudsState) = applied.asReversed().map { it.reversed() }.filter { allowed(it, buds) }
}
