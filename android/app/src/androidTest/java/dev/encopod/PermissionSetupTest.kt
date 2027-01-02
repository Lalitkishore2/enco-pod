package dev.encopod

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.core.content.edit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class PermissionSetupTest {
    @get:Rule val ui=createComposeRule()

    @Test fun skipIsRememberedAndReviewReturnsToSetup() {
        val prefs=InstrumentationRegistry.getInstrumentation().targetContext.prefs
        val saved=prefs.all[SETUP_DONE] as? Boolean
        prefs.edit { remove(SETUP_DONE) }
        val restart=mutableIntStateOf(0)
        try {
            ui.setContent { EncoTheme { key(restart.intValue) { EncoHome() } } }
            ui.onNodeWithText("Set up Enco Pod").assertIsDisplayed()
            ui.onNodeWithText("Battery notifications").performScrollTo().assertIsDisplayed()
            ui.onNodeWithText("Continue").assertIsDisplayed().performClick()
            ui.onNodeWithText("Buds").assertIsDisplayed()
            ui.runOnIdle { assertTrue(prefs.getBoolean(SETUP_DONE,false)); restart.intValue++ }
            ui.onNodeWithText("Set up Enco Pod").assertDoesNotExist()
            ui.onNodeWithText("Setup").performClick()
            ui.onNodeWithText("Permissions").performClick()
            ui.onNodeWithText("Done").performClick()
            ui.onNodeWithText("Connection").performScrollTo().assertIsDisplayed()
        } finally { prefs.edit { if (saved==null) remove(SETUP_DONE) else putBoolean(SETUP_DONE,saved) } }
    }

    @Test fun setupScrollsWithoutHidingContinueAndOfflineVariantHasNoUpdater() {
        val scale=mutableFloatStateOf(1.45f)
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,scale.floatValue)) {
                EncoTheme(dark=false) {
                    Box(Modifier.requiredSize(300.dp,390.dp)) {
                        PermissionSetup(null,false) { scale.floatValue=1.0f }
                    }
                }
            }
        }
        ui.onNodeWithText("Check automatically").assertDoesNotExist()
        ui.onNodeWithText("Battery notifications").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Continue").assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(1.0f,scale.floatValue) }
    }
}
