package dev.encopod

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class SoundMatchUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun disconnectedPreviewIsUnavailableAndCancelPreservesPhoneSettings() {
        val prefs = ui.activity.listeningPrefs
        val before = prefs.all
        val status = BudsLink.status.value
        try {
            BudsLink.status.value = Status()
            ui.setContent {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 1.25f)) {
                    EncoTheme(dark = true) {
                        Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                            SoundMatchPanel()
                        }
                    }
                }
            }
            ui.onNodeWithText("Mono audio & balance").assertExists()
            ui.onNodeWithText("Sound Match").performScrollTo().performClick()
            ui.onNodeWithText("Mix 1 of 3").assertExists()
            ui.onNodeWithText("Preview A").assertIsNotEnabled()
            ui.onNodeWithText("Preview B").assertIsNotEnabled()
            ui.onNodeWithText("Choose mix").assertIsNotEnabled()
            ui.onNodeWithText("Cancel").performClick()
            ui.onNodeWithText("Preview A").assertDoesNotExist()
            ui.runOnIdle {
                assertNull(SoundMatchPreview.gains)
                assertEquals(before, prefs.all)
            }
        } finally {
            BudsLink.status.value = status
        }
    }

    @Test fun aLostRouteOrAnOldDialogCannotLeaveOrOverwriteAnotherPreview() {
        val old = Any()
        val next = Any()
        val prefs = ui.activity.listeningPrefs
        val before = prefs.all
        val a = SoundMatchRound(1).sample(0)
        val b = SoundMatchRound(1).sample(1)
        ui.runOnIdle {
            try {
                assertTrue(SoundMatchPreview.start(old, a))
                assertFalse(SoundMatchPreview.start(next, b))
                assertEquals(a, SoundMatchPreview.gains)
                SoundMatchPreview.clear()
                assertNull(SoundMatchPreview.gains)
                assertTrue(SoundMatchPreview.start(next, b))
                assertFalse(SoundMatchPreview.release(old))
                assertEquals(b, SoundMatchPreview.gains)
                assertTrue(SoundMatchPreview.release(next))
                assertNull(SoundMatchPreview.gains)
                assertEquals(before, prefs.all)
            } finally {
                SoundMatchPreview.clear()
            }
        }
    }

    @Test fun threeBlindComparisonsNeedMatchingReadbacksAndAnExplicitFinalSave() {
        val status = BudsLink.status.value
        val verified = ListeningSession.verifiedGains
        val previous = verified.value
        val opened = mutableStateOf(true)
        val saved = mutableListOf<List<Int>>()
        var accept = false
        fun tap(text: String) = ui.onNodeWithText(text).assertIsEnabled().performClick()
        try {
            BudsLink.status.value = Status(audio = true)
            verified.value = null
            ui.setContent {
                EncoTheme {
                    if (opened.value) SoundMatchDialog(
                        canCompare = { true },
                        syncPreview = { verified.value = SoundMatchPreview.gains.takeIf { accept } },
                        useMix = { saved.add(it) },
                        close = { opened.value = false }
                    )
                }
            }
            ui.runOnIdle { assertNull(SoundMatchPreview.gains) }
            tap("Preview A")
            ui.onNodeWithText("Choose mix").assertIsNotEnabled()
            ui.runOnIdle {
                assertNotNull(SoundMatchPreview.gains)
                opened.value = false
            }
            ui.runOnIdle {
                assertNull(SoundMatchPreview.gains)
                assertTrue(saved.isEmpty())
                accept = true
                opened.value = true
            }
            repeat(3) { index ->
                ui.onNodeWithText("Mix ${index + 1} of 3").assertExists()
                tap("Preview B")
                ui.onNodeWithText("Choose mix").assertIsNotEnabled()
                tap("Preview A")
                tap("Choose A")
                ui.runOnIdle {
                    assertTrue(saved.isEmpty())
                    assertNull(SoundMatchPreview.gains)
                }
            }
            ui.onNodeWithText("Use my mix").assertIsNotEnabled()
            tap("Preview my mix")
            val finalMix = ui.runOnIdle { requireNotNull(SoundMatchPreview.gains) }
            tap("Use my mix")
            ui.runOnIdle {
                assertFalse(opened.value)
                assertEquals(listOf(finalMix), saved)
                assertNull(SoundMatchPreview.gains)
            }
        } finally {
            ui.runOnIdle {
                SoundMatchPreview.clear()
                BudsLink.status.value = status
                verified.value = previous
            }
        }
    }
}
