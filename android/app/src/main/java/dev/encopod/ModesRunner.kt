package dev.encopod

import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

internal data class ModeProgress(val label: String = "", val running: Boolean = false, val timed: Boolean = false, val quick: Boolean = false)

/** Runs in the connected-device service. Rotation and leaving the dashboard do not cancel a timer. */
internal object ModeRunner {
    val progress = MutableStateFlow(ModeProgress())
    private var active: ModeRestore? = null
    private var returnNow = false
    private var keep = false

    fun manual(key: String) { active?.manual(key) }
    private fun notice(service: BudsService, text: String) {
        val message = ModeProgress(text)
        progress.value = message
        service.runMode {
            try { delay(5000) } finally {
                if (progress.value === message) progress.value = ModeProgress()
            }
        }
    }
    fun finish(restore: Boolean) {
        if (!progress.value.timed) return
        returnNow = restore
        keep = !restore
    }

    fun conversation() = start(ListeningMode("Conversation", noise = 2, minutes = 1), quick = true)
    fun start(scene: ListeningMode) = start(scene, quick = false)

    private fun start(scene: ListeningMode, quick: Boolean) {
        val service = BudsLink.service ?: return
        val start = BudsLink.status.value
        if (active != null || start.awaiting || !start.ready() || start.ringing) return
        val changes = scene.changes(start.buds)
        if (changes.isEmpty()) {
            notice(service, "Available settings already match " + scene.name + ".")
            return
        }
        val guard = ModeRestore()
        active = guard
        keep = false
        returnNow = false
        progress.value = ModeProgress("Applying " + scene.name + "…", running = true)
        service.runMode {
            val result = runScene(service, scene, changes, guard, quick)
            notice(service, result)
        }.invokeOnCompletion {
            if (active === guard) {
                active = null
                if (progress.value.running) progress.value = ModeProgress()
            }
        }
    }

    private fun Status.ready() = audio && !connecting && frames > 0

    private suspend fun apply(service: BudsService, change: ModeChange, guard: ModeRestore): Boolean {
        val start = BudsLink.status.value
        if (!start.ready() || start.ringing || start.awaiting || !guard.allowed(change, start.buds)) return false
        val cmd = Command(change.key, change.after)
        service.command(cmd)
        // Never enqueue the next setting until the service has checked this write.
        val end = withTimeoutOrNull(7000) {
            val sent = BudsLink.status.first {
                !it.ready() || it.awaiting || it.issue != start.issue ||
                    (it.frames > start.frames && cmd.matches(it.buds))
            }
            if (sent.awaiting) BudsLink.status.first { !it.awaiting || !it.ready() } else sent
        }
        return end != null && end.ready() && end.issue == null &&
            end.frames > start.frames && cmd.matches(end.buds)
    }

    private suspend fun runScene(
        service: BudsService, scene: ListeningMode, changes: List<ModeChange>, guard: ModeRestore, quick: Boolean
    ): String = coroutineScope {
        val owner = currentCoroutineContext().job
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            BudsLink.status.collect {
                if (!it.ready() || BudsLink.service !== service) owner.cancel()
                else guard.observe(it.buds)
            }
        }
        try {
            var count = 0
            for (change in changes) {
                if (apply(service, change, guard)) {
                    guard.confirmed(change)
                    count++
                }
            }
            val outcome = if (count == changes.size) scene.name + " applied."
                else "Confirmed $count of ${changes.size} changes. Check the readings."
            if (scene.minutes == 0 || count == 0) return@coroutineScope outcome
            val deadline = SystemClock.elapsedRealtime() + 60_000L * scene.minutes
            while (!returnNow && !keep) {
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining <= 0) break
                if (guard.pending(BudsLink.status.value.buds).isEmpty()) return@coroutineScope "Timer ended. Your changes take priority."
                val seconds = (remaining + 999L) / 1000L
                val time = (seconds / 60).toString() + ":" + (seconds % 60).toString().padStart(2, '0')
                progress.value = ModeProgress("${scene.name} · $time left" +
                    if (count == changes.size) "" else " · $count of ${changes.size} changes confirmed", true, true, quick)
                delay(minOf(remaining, 500L))
            }
            if (keep) return@coroutineScope "Timer cancelled. Current settings kept."
            progress.value = ModeProgress("Returning to previous settings…", running = true)
            // Earbud gestures and a second controller do not always generate pushes.
            // Refresh before comparing with the exact values confirmed for this timer.
            val priorFrames = BudsLink.status.value.frames
            service.command(Command("refresh", 0, automatic = true))
            delay(2100)
            if (BudsLink.status.value.frames <= priorFrames)
                return@coroutineScope "No fresh reading. Settings were left unchanged."
            val fresh = BudsLink.status.value
            val pending = guard.pending(fresh.buds).filter { (fresh.readings[it.key] ?: 0) > priorFrames }
            var restored = 0
            for (change in pending) if (apply(service, change, guard)) restored++
            if (restored == count) "Previous settings restored."
            else "Restored $restored of $count settings. Check your current modes."
        } finally {
            watcher.cancel()
        }
    }
}
