package dev.encopod

import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.edit
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class PhoneEqualizerTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    private val phone by lazy {
        object : ContextWrapper(ui.activity) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("test-only.phone.$name", mode)
        }
    }

    @Before fun open() {
        phone.listeningPrefs.edit { clear() }
        ui.setContent {
            CompositionLocalProvider(LocalContext provides phone) {
                EncoTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) { PhoneEqualizer() }
                }
            }
        }
    }

    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()
    private fun bands() = ListeningPolicy.parseBands(phone.listeningPrefs.getString("bands", null))

    @Test fun qrImportNeedsConfirmationPreservesProfilesAndCanBeUndone() {
        tap("Share or import EQ")
        ui.onNodeWithText("EP1-6666666666-5").assertExists()
        ui.waitUntil(5_000) {
            ui.onAllNodesWithContentDescription("QR code for Flat").fetchSemanticsNodes().isNotEmpty()
        }
        tap("Import")
        val field = ui.onNode(hasSetTextAction())
        field.performScrollTo().performTextReplacement("EP1-9987657878-4")
        ui.onNodeWithText("Apply to A").assertIsNotEnabled()
        field.performTextReplacement("EP1-9987657878-5.Q2luZW1h")
        ui.onNodeWithText("Cinema").assertExists()
        assertFalse(phone.listeningPrefs.getBoolean("eq", false))
        ui.onNodeWithText("Apply to A").performClick()
        ui.onNodeWithText("A · Cinema").assertExists()
        assertEquals(ListeningPolicy.presets.getValue("Cinema"), bands())
        tap("Undo")
        assertEquals(PhoneCurve.flat.gains, bands())
        assertFalse(phone.listeningPrefs.contains("phone.library"))
    }

    @Test fun localImportCanBeComparedResetUndoneAndBypassed() {
        ui.runOnIdle {
            assertFalse(phone.applyPhoneCurve("Bad", listOf(0), listOf(2)))
            assertTrue(phone.applyPhoneCurve("Movie", listOf(250, 1000, 4000), listOf(4, 0, -4)))
        }
        ui.onNodeWithText("10-band equalizer").assertIsOn()
        ui.onNodeWithText("A · Movie").assertExists()
        val original = bands()
        tap("B")
        tap("Deep bass")
        assertEquals(ListeningPolicy.presets.getValue("Deep bass"), bands())
        tap("A")
        assertEquals(original, bands())
        tap("Reset")
        assertEquals(PhoneCurve.flat.gains, bands())
        tap("Undo")
        assertEquals(original, bands())
        tap("10-band equalizer")
        ui.onNodeWithText("10-band equalizer").assertIsOff()
        assertEquals(original, bands())
    }

    @Test fun easyToneAdjustmentAndNamedProfileRestoreTheSameGains() {
        tap("10-band equalizer")
        ui.onNodeWithContentDescription("Bass gain in decibels").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        ui.waitForIdle()
        val custom = List(10) { if (it <= 3) 3 else 0 }
        assertEquals(custom, bands())
        tap("My profiles")
        ui.onNodeWithText("Save profile").assertIsNotEnabled()
        ui.onNode(hasSetTextAction()).performTextInput("Podcast")
        ui.onNodeWithText("Save profile").performClick()
        ui.onNodeWithText("A · Podcast").assertExists()
        tap("Flat")
        tap("My profiles")
        ui.onNodeWithText("Podcast").performClick()
        ui.onNodeWithText("A · Podcast").assertExists()
        assertEquals(custom, bands())
    }

    @Test fun compatibilityKeepsCurvesButDisablesUnavailableBalance() {
        tap("10-band equalizer")
        tap("Cinema")
        val before=bands()
        tap("Playback options")
        tap("Compatibility EQ")
        ui.onNodeWithText("Left / right balance").assertDoesNotExist()
        assertTrue(phone.listeningPrefs.getBoolean("compatEq",false))
        tap("Prefer player sessions")
        assertFalse(phone.listeningPrefs.getBoolean("playerEq",true))
        tap("Compatibility EQ")
        ui.onNodeWithText("Left / right balance").assertExists()
        assertEquals(before,bands())
    }

    @Test fun eachDeviceRestoresItsOwnMixAndPlaybackSettings() {
        val settings = phone.listeningPrefs
        val preset = PhoneCurve("Voices", ListeningPolicy.presets.getValue("Voices"))
        settings.edit {
            putBoolean("eq", true)
            putString("phone.versionB", preset.encode())
            putBoolean("phone.b", true)
            putString("bands", preset.gains.joinToString(","))
            putInt("balance", -3)
            putBoolean("limit", true)
            putInt("percent", 55)
            putBoolean(PAUSE_ON_DROP, true)
            putStringSet("phone.library", setOf(preset.encode()))
        }
        phone.switchHistory(null, "A")
        assertTrue(settings.getBoolean("eq",false))
        phone.switchHistory("A","B")
        assertFalse(settings.getBoolean("eq",false))
        assertFalse(settings.contains("phone.versionB"))
        assertFalse(settings.contains("balance"))
        assertFalse(settings.contains("percent"))
        assertFalse(settings.contains(PAUSE_ON_DROP))
        assertTrue(settings.contains("phone.library"))
        settings.edit { putInt("percent", 80) }
        phone.switchHistory("B","A")
        assertTrue(settings.getBoolean("phone.b",false))
        assertEquals(preset,PhoneCurve.decode(settings.getString("phone.versionB",null)))
        assertEquals(preset.gains,ListeningPolicy.parseBands(settings.getString("bands",null)))
        assertEquals(-3,settings.getInt("balance",0))
        assertEquals(55,settings.getInt("percent",0))
        assertTrue(settings.getBoolean(PAUSE_ON_DROP,false))
        phone.switchHistory("A",null)
        phone.switchHistory(null,"B")
        assertEquals(80,settings.getInt("percent",0))
        phone.switchHistory("B","A")
        assertFalse(settings.contains("phone.b"))
        assertFalse(settings.contains("limit"))
    }

    @Test fun switchingPairsPreservesButNeverSharesPersonalReadings() {
        phone.prefs.edit { clear();putString("point","first");putBoolean("savePlace",true) }
        phone.listeningPrefs.edit { putString("Morning","one") }
        phone.batteryPrefs.edit { clear();putString("samples","history") }
        phone.switchHistory("A","B")
        assertFalse(phone.prefs.contains("point"))
        assertFalse(phone.prefs.contains("savePlace"))
        assertFalse(phone.listeningPrefs.contains("Morning"))
        assertFalse(phone.batteryPrefs.contains("samples"))
        phone.prefs.edit { putString("point","second") }
        phone.switchHistory("B","A")
        assertEquals("first",phone.prefs.getString("point",null))
        assertTrue(phone.prefs.getBoolean("savePlace",false))
        assertEquals("one",phone.listeningPrefs.getString("Morning",null))
        assertEquals("history",phone.batteryPrefs.getString("samples",null))
        phone.switchHistory("A",null)
        phone.switchHistory(null,"B")
        assertEquals("second",phone.prefs.getString("point",null))
        phone.switchHistory("B","A")
        assertFalse(phone.prefs.contains("point"))
    }
}
