package dev.encopod

import android.media.AudioAttributes
import android.os.Build
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The low end of our API range must launch with neither Nearby devices nor a vendor settings app. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28])
class Android9CompatibilityTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun dashboardAndBackgroundSettingsUseAndroid9Paths() {
        assertEquals(28, Build.VERSION.SDK_INT)
        assertTrue(ui.activity.hasBluetooth())
        ui.onNodeWithText("My earbuds").assertIsDisplayed()
        ui.onNodeWithText("Allow nearby devices").assertDoesNotExist()
        ui.onNodeWithText("Setup").performClick()
        ui.onNodeWithText("App routines").performScrollTo().performClick()
        ui.onNodeWithText("Foreground app access").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Background access").performScrollTo().performClick()
        ui.onNodeWithText("Enco Pod app info").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Open autostart settings").assertDoesNotExist()
    }

    @Test fun mediaAttributesCanBeConstructedBeforePlaybackCaptureExisted() {
        assertEquals(AudioAttributes.USAGE_MEDIA, mediaSpeech.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, mediaSpeech.contentType)
        val sounds = privateMedia(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        assertEquals(AudioAttributes.USAGE_MEDIA, sounds.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, sounds.contentType)
        assertNull(ui.activity.mediaManager.budsOutput(null))
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [28])
class Android9PlayerPanelTest {
    @get:Rule val ui = createAndroidComposeRule<PlayerPanelActivity>()

    @Test fun standalonePanelWorksBeforeNavigationBarContrastApi() {
        ui.onNodeWithText("Player equalizer").assertIsDisplayed()
        ui.onNodeWithText("10-band equalizer").performScrollTo().assertIsOff()
        ui.onNodeWithText("Use with this player").assertDoesNotExist()
    }
}
