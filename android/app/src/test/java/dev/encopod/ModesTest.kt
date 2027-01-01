package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class ModesTest {
    private val before = BudsState(noise = 0, eq = 2, game = false)
    private val gaming = ListeningMode.defaults[2]
    private val after = before.copy(noise = 1, eq = 1, game = true)

    @Test fun localSettingsRoundTripEvenWithDelimiterInTitle() {
        val mode = ListeningMode("Solo | Bus", noise = 1, game = 0, minutes = 15)
        assertEquals(mode, ListeningMode.decode(mode.encode(), gaming))
        listOf(null, "", "1|1|9|1|Bad", "1|1|0|45|Bad", "-1|-1|-1|0|None", "1|2|1|0| ").forEach {
            assertEquals(gaming, ListeningMode.decode(it, gaming))
        }
    }

    @Test fun missingAndUnchangedReadingsNeverGenerateWrites() {
        assertFalse(gaming.supported(BudsState()))
        assertEquals(emptyList<ModeChange>(), gaming.changes(BudsState()))
        assertTrue(gaming.changes(after).isEmpty())
        assertEquals(listOf(ModeChange("game", 0, 1)), gaming.changes(BudsState(game = false)))
        assertEquals(listOf(ModeChange("noise", 0, 2)),
            ListeningMode("Chat", noise = 2, minutes = 1).changes(before))
    }

    @Test fun customEqualizerSurvivesSceneChanges() {
        val preset = CustomEq(4, "My sound", listOf(62), listOf(-1), selected = true)
        for (state in listOf(before.copy(eq = 4), before.copy(custom = listOf(preset)))) {
            assertFalse(gaming.changes(state).any { it.key == "eq" })
        }
    }

    @Test fun restoreOnlyConfirmedChangesStillInEffect() {
        val guard = ModeRestore()
        val changes = gaming.changes(before)
        changes.filterNot { it.key == "game" }.forEach(guard::confirmed)
        assertEquals(listOf(ModeChange("eq", 1, 2), ModeChange("noise", 1, 0)), guard.pending(after))
        assertEquals(listOf(ModeChange("eq", 1, 2)), guard.pending(after.copy(noise = 2)))
        assertTrue(guard.pending(BudsState()).isEmpty())
    }

    @Test fun observedOrManualOverridesAreSticky() {
        val guard = ModeRestore()
        gaming.changes(before).forEach(guard::confirmed)
        guard.observe(after.copy(noise = 2))
        guard.observe(after)
        guard.manual("custom")
        assertEquals(listOf(ModeChange("game", 1, 0)), guard.pending(after))
        guard.manual("game")
        assertTrue(guard.pending(after).isEmpty())
    }

    @Test fun manualOverrideDuringApplyWinsBeforeLaterSteps() {
        val guard = ModeRestore()
        guard.manual("game")
        guard.manual("refresh")
        val remaining = gaming.changes(before).filter { guard.allowed(it, before) }
        assertEquals(listOf("noise", "eq"), remaining.map { it.key })
        assertFalse(guard.allowed(remaining.first(), before.copy(noise = 2)))
    }
}
