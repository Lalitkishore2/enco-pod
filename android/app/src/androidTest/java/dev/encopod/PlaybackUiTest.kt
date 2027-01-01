package dev.encopod

import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.edit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class PlaybackUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun offlineCanSetDurationAndOptInWithoutStartingPlayback() {
        val context = object : ContextWrapper(ui.activity) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("timer-ui.$name", mode)
        }
        val prefs = context.listeningPrefs
        prefs.edit { clear() }
        ui.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                EncoTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) { PlaybackTools() }
                }
            }
        }
        ui.onNodeWithText("Start sleep timer").assertIsNotEnabled()
        ui.onNodeWithText("15 min").performScrollTo().performClick()
        assertEquals(15, prefs.getInt("sleepDuration", 0))
        ui.onNodeWithText("Pause on disconnect").performScrollTo().assertIsOff().performClick()
        assertTrue(prefs.getBoolean(PAUSE_ON_DROP, false))
        ui.onNodeWithText("Listening breaks").performScrollTo().assertIsOff().performClick()
        assertEquals(60, prefs.getInt(BREAK_MINUTES, 0))
        ui.onNodeWithText("90 min").performScrollTo().performClick()
        assertEquals(90, prefs.getInt(BREAK_MINUTES, 0))
        ui.onNodeWithText("Listening breaks").performScrollTo().performClick().assertIsOff()
        assertEquals(0, prefs.getInt(BREAK_MINUTES, -1))
        ui.onNodeWithText("Start sleep timer").assertIsNotEnabled()
        prefs.edit { clear() }
    }
}
