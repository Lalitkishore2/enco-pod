package dev.encopod

/** Positive IDs come from the player's OPEN broadcast or its explicit panel request. Never attach to arbitrary tracks. */
internal class PlayerSessions {
    private val owners = mutableMapOf<Int, String>()
    val ids get() = owners.keys.toSet()

    fun register(owner: String, id: Int): Boolean = owners[id] == owner || change(owner,id,true)

    fun change(owner: String, id: Int, open: Boolean): Boolean {
        if (id <= 0 || owner.isBlank()) return false
        if (open) {
            // Bound effect allocation even if a player never closes its sessions.
            if (id in owners || owners.size >= 4) return false
            owners[id] = owner
        } else {
            if (owners[id] != owner) return false
            owners.remove(id)
        }
        return true
    }
}

internal data class EqRoute(val check: EqCheck, val players: Int, val message: String)

/** Session zero and player inserts must never be active at the same time. */
internal class PlayerEq(
    private val standard: (Int) -> SessionEffect,
    private val regular: (Int) -> SessionEffect
) {
    constructor(regular: (Int) -> SessionEffect) : this(::CompatEffect, regular)
    private var usingCompat = false
    private fun create(id: Int) = if (usingCompat) standard(id) else regular(id)
    private val shared = PhoneEqEngine { create(0) }
    private val direct = mutableMapOf<Int, PhoneEqEngine>()
    private var retryAt = 0L

    fun close() {
        shared.close()
        direct.values.forEach { it.close() }
        direct.clear()
        retryAt = 0L
    }

    fun check(request: EqProgram, now: Long, force: Boolean, sessions: Set<Int>, compat: Boolean = false): EqRoute {
        if (compat != usingCompat) {
            close()
            usingCompat = compat
        }
        fun mapping(bands: Int?, uniform: Boolean): String {
            if (!compat) return ""
            val count = bands?.let { "$it bands" } ?: "limited bands"
            val note = if (uniform && request.gains.any { it != request.gains.first() })
                "One or more effects mapped every band to the same level. Try a wider adjustment."
            else "Fine changes may sound alike."
            return " Mapped to $count without balance. $note"
        }
        for (id in direct.keys - sessions) direct.remove(id)?.close()
        val retry = force || now >= retryAt
        if (retry) retryAt = now + 30_000L
        if (sessions.isNotEmpty()) {
            // Leave the fallback running between retries when all inserts were denied.
            if (retry || sessions.any { direct[it]?.failed != true }) shared.close()
            val count = sessions.count { id ->
                val engine = direct.getOrPut(id) { PhoneEqEngine { create(id) } }
                engine.check(request, now, retry) == EqCheck.VERIFIED
            }
            if (count > 0) {
                val label = when {
                    count < sessions.size -> "Player EQ · $count of ${sessions.size} sessions accepted the curve."
                    count == 1 -> "Player EQ · One session accepted the curve."
                    else -> "Player EQ · $count sessions accepted the curve."
                }
                val bands = if (compat) direct.values.mapNotNull { it.mappedBands }.distinct().singleOrNull() else null
                return EqRoute(EqCheck.VERIFIED, count, label + mapping(bands, direct.values.any { it.uniformMapping }))
            }
        }
        val result = shared.check(request, now, retry)
        val message = when {
            result != EqCheck.VERIFIED -> result.message
            sessions.isEmpty() -> "Shared EQ · Android accepted the curve. Some players bypass this effect."
            else -> "Shared EQ · Player effects unavailable. Some players bypass this effect."
        }
        return EqRoute(result, 0, if (result == EqCheck.VERIFIED) message + mapping(shared.mappedBands, shared.uniformMapping) else message)
    }
}
