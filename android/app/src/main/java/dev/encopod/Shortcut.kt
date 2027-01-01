package dev.encopod

internal enum class Shortcut { NOISE, GAME, CHAT, PHONE_EQ }

internal data class QuickState(
    val subtitle: String, val active: Boolean = false, val available: Boolean = true,
    val target: Int? = null
)

/** A tap targets the reading shown to the user. Reject late taps after a mode or route change. */
internal fun Shortcut.describe(
    state: Status, timer: ModeProgress = ModeProgress(), phoneLinked: Boolean = false,
    eqEnabled: Boolean = false, profile: String? = null, verified: Boolean = false,
    preview: Boolean = false
): QuickState {
    fun blocked(label: String) = QuickState(label,available=false)
    if (!state.audio) return blocked("Connect earbuds")
    if (this == Shortcut.PHONE_EQ) {
        if (!phoneLinked) return blocked("No media connection")
        if (preview) return blocked("Preview in progress")
        val requested = eqEnabled || profile != null
        val label = when {
            !requested -> "Off"
            !verified -> "Not confirmed"
            else -> profile ?: "On"
        }
        return QuickState(label,requested && verified,target=if (requested) 0 else 1)
    }
    if (state.generic) return blocked("Unavailable")
    if (state.connecting || state.frames <= 0) return blocked("Connecting")
    if (state.ringing || state.awaiting) return blocked("Busy")
    val buds = state.buds
    return when (this) {
        Shortcut.NOISE -> {
            val value = buds.noise?.takeIf { it in 0..2 } ?: return blocked("Unavailable")
            QuickState(modes[value],value != 0,target=(value + 1) % 3)
        }
        Shortcut.GAME -> {
            val value = buds.game ?: return blocked("Unavailable")
            QuickState(if (value) "On" else "Off",value,target=if (value) 0 else 1)
        }
        Shortcut.CHAT -> when {
            buds.noise == null || buds.noise !in 0..2 -> blocked("Unavailable")
            timer.timed && timer.quick -> QuickState("Return now",true,target=0)
            timer.running -> blocked("Mode in progress")
            buds.noise == 2 -> blocked("Transparency on")
            else -> QuickState("1 min transparency",target=1)
        }
        Shortcut.PHONE_EQ -> error("Phone state handled separately")
    }
}

internal fun Shortcut.freshTarget(state: Status, expected: Int): Int? {
    if (this != Shortcut.GAME && this != Shortcut.NOISE) return null
    return describe(state).target?.takeIf { it == expected }
}
