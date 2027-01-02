package dev.encopod

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class UniversalUiTest {
    @get:Rule val ui = createComposeRule()

    @Test fun updatesDefaultOnAndOptOutRemovesTheCachedOfferAcrossRestarts() {
        val app=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val phone=object:android.content.ContextWrapper(app) {
            override fun getSharedPreferences(name:String,mode:Int) =
                super.getSharedPreferences("updates-test.$name",mode)
        }
        val record="a".repeat(64)+"  Enco-Pod-0.1.6-beta-999.apk"
        phone.prefs.edit().clear().putString("availableUpdate",record).apply()
        val generation=androidx.compose.runtime.mutableIntStateOf(0)
        ui.setContent {
            val scope=androidx.compose.runtime.rememberCoroutineScope()
            val updates=androidx.compose.runtime.remember(generation.intValue) { AppUpdates(phone,scope) }
            EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { updates.Settings(phone) } }
        }
        ui.onNodeWithText("Update to build 999").assertIsEnabled()
        ui.onNodeWithText("Auto-update").assertIsOff()
        ui.onNodeWithText("Check automatically").assertIsOn().performClick()
        ui.runOnIdle {
            assertFalse(phone.prefs.contains("availableUpdate"))
            generation.intValue++
        }
        ui.onNodeWithText("Check automatically").assertIsOff()
        ui.onNodeWithText("Update to build 999").assertDoesNotExist()
        ui.onNodeWithText("Auto-update").assertDoesNotExist()
        ui.onNodeWithText("Check now").assertIsEnabled()
    }

    @Test fun hardwareEqShowsTheCurrentChoiceAndOnlyReturnsAnExplicitSelection() {
        var result = -1
        ui.setContent {
            EncoTheme {
                HardwareSetting(BudControl("Earbud EQ",listOf("Normal","Bass","Soft","Dynamic","Clear"),3)) {
                    result = it
                }
            }
        }
        ui.onNodeWithText("Dynamic").performClick()
        ui.onNodeWithText("Clear").assertExists()
        ui.onNodeWithText("Cancel").performClick()
        ui.runOnIdle { assertEquals(-1,result) }
        ui.onNodeWithText("Dynamic").performClick()
        ui.onNodeWithText("Bass").performClick()
        ui.runOnIdle { assertEquals(1,result) }
        ui.onNodeWithText("Dynamic").assertExists()
    }

    @Test fun unknownModelsNeverShowHardwareChanges() {
        ui.setContent { EncoTheme {
            HardwareControls(PairedOutput("03:00:00:00:00:00","Unknown Buds",true),true,null,false)
        } }
        ui.onNodeWithText("Read earbud settings").assertDoesNotExist()
        ui.onNodeWithText("Noise control").assertDoesNotExist()
    }

    @Test fun wideWindowsKeepNavigationBesideContentWhenHeightIsScarce() {
        var chosen = -1
        ui.setContent {
            EncoTheme {
                Box(Modifier.requiredSize(640.dp, 280.dp)) {
                    NavigationFrame(1, {chosen=it}) { Text("Panel") }
                }
            }
        }
        // A required size can extend beyond the test phone, so use the semantics action.
        val sound = ui.onNodeWithContentDescription("Sound").assertIsSelected()
        val setup = ui.onNodeWithContentDescription("Setup")
        assertTrue(sound.getUnclippedBoundsInRoot().top < setup.getUnclippedBoundsInRoot().top)
        assertTrue(sound.getUnclippedBoundsInRoot().right <= ui.onNodeWithText("Panel").getUnclippedBoundsInRoot().left)
        setup.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ui.runOnIdle { assertEquals(3,chosen) }
    }
    @Test fun androidCanOfferThePanelToPlayersThatSupportExternalEq() {
        val context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val intent=android.content.Intent(android.media.audiofx.AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
            .setPackage(context.packageName)
        assertEquals(PlayerPanelActivity::class.java.name,intent.resolveActivity(context.packageManager)?.className)
    }

    private val standard=Status(audio=true,deviceName="TWS",stage="Audio connected",standardBattery=64)

    @Test fun findSoundNeedsExplicitConfirmationAndStopsOfferingItOnDisconnect() {
        val current = androidx.compose.runtime.mutableStateOf(standard.copy(deviceName="Portable Speaker"))
        ui.setContent { EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            FindTab(current.value,"03:00:00:00:00:00",0) {}
        } } }
        ui.onNodeWithText("Play find sound").performClick()
        ui.onNodeWithText("Play sound on Portable Speaker?").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Stop sound").assertDoesNotExist()
        ui.onNodeWithText("Play find sound").performClick()
        ui.runOnIdle { current.value = Status() }
        ui.onNodeWithText("Play sound").assertDoesNotExist()
        ui.onNodeWithText("Play find sound").assertDoesNotExist()
        ui.onNodeWithText("Ring both earbuds").assertDoesNotExist()
    }

    @Test fun unknownBrandHasWorkingControlsEvenBeforeItIsTheMediaRoute() {
        val app = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val phone = object : android.content.ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("test-only.universal.$name",mode)
        }
        val pair = PairedOutput("03:00:00:00:00:00",null,true)
        phone.listeningPrefs.edit().clear().apply()
        ui.setContent { androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalContext provides phone
        ) { EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            StandardControls(Status(),pair.address,{},{},pair)
        } } } }
        ui.onNodeWithText("Phone EQ").assertIsOff()
        ui.onNodeWithText("Voices").performScrollTo().performClick()
        ui.onNodeWithText("Phone EQ").assertIsOn()
        ui.onNodeWithText("Adjust balance").performScrollTo().performClick()
        ui.onNodeWithText("Centered").assertExists()
        ui.onNodeWithText("Pause on disconnect").performScrollTo().performClick()
        ui.onNodeWithText("Media volume ceiling").performScrollTo().performClick()
        ui.onNodeWithText("Read earbud settings").assertDoesNotExist()
        ui.onNodeWithText("Play / pause").assertDoesNotExist()
        ui.runOnIdle {
            assertEquals(ListeningPolicy.presets["Voices"], ListeningPolicy.parseBands(phone.listeningPrefs.getString("bands",null)))
            assertTrue(phone.listeningPrefs.getBoolean(PAUSE_ON_DROP,false))
            assertTrue(phone.listeningPrefs.getBoolean("limit",false))
        }
    }

    @Test fun automaticControlsShowOnlyValuesTheDeviceReturned() {
        val pair = PairedOutput("03:00:00:00:00:00","OnePlus Nord Buds 4",true)
        val initial = HardwareResult(BudReply(listOf(BudControl(ONBOARD_EQ,listOf("Balanced","Serenade","Bass Mode"),1))))
        ui.setContent { EncoTheme { HardwareControls(pair,true,initial,false) } }
        ui.onNodeWithText("Serenade").assertExists()
        ui.onNodeWithText("Refresh earbud settings").assertExists()
        ui.onNodeWithText("ANC").assertDoesNotExist()
        ui.onNodeWithText("Read earbud settings").assertDoesNotExist()
    }

    @Test fun deviceReportsAndCompanionAppsStayWithTheirModels() {
        val model=androidx.compose.runtime.mutableStateOf("soundcore Space A40")
        ui.setContent { EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            val pair=PairedOutput("03:00:00:00:00:00",model.value,true)
            val info=if (model.value=="soundcore Space A40") BudReply(
                listOf(BudControl(GAME,offOn,1)),detail="Model A3936 · Firmware 06.43") else BudReply()
            androidx.compose.runtime.key(pair.title) { HardwareControls(pair,true,HardwareResult(info),false) }
            MoreDeviceSettings(pair)
        } } }
        ui.onNodeWithText("Model A3936 · Firmware 06.43").assertExists()
        ui.onNodeWithText("Game mode").assertExists()
        ui.runOnIdle { model.value="realme Buds T310" }
        ui.onNodeWithText("Model A3936 · Firmware 06.43").assertDoesNotExist()
        ui.onNodeWithText("Game mode").assertDoesNotExist()
        ui.onNodeWithText("Open HeyMelody").assertDoesNotExist()
        ui.onNodeWithText("realme settings · Beta").assertExists()
        ui.runOnIdle { model.value="boAt Airdopes 141 Elite ANC" }
        ui.onNodeWithText("Read earbud settings").assertDoesNotExist()
        ui.onNodeWithText("Signature or Balanced",substring=true).assertExists()
    }

    @Test fun seshDoesNotOfferHardwareWritesWhenMusicIsUnavailable() {
        val pair = PairedOutput("03:00:00:00:00:00","Sesh ANC",true)
        ui.setContent { EncoTheme { HardwareControls(pair,false,null,false) } }
        ui.onNodeWithText("hold either",substring=true).assertExists()
        ui.onNodeWithText("Read earbud settings").assertDoesNotExist()
        ui.onNodeWithText("Game mode").assertDoesNotExist()
        ui.onNodeWithText("ANC").assertDoesNotExist()
    }

    @Test fun sameNamesCanBeChosenBySuffixAndUnnamedDevicesRemainAvailable() {
        val choices = listOf(PairedOutput("A1:23:45:67:89:10","TWS",true),
            PairedOutput("A1:23:45:67:89:11","TWS",true),
            PairedOutput("A1:23:45:67:89:12",null,false),
            PairedOutput("A1:23:45:67:89:13",MODEL,true))
        var chosen: String? = null
        ui.setContent { EncoTheme { OutputPicker(choices, choices.first().address,{}) { chosen=it } } }
        ui.onAllNodesWithText("TWS").assertCountEquals(2)
        ui.onNodeWithText("Bluetooth device").assertExists()
        ui.onNodeWithText("Enco controls",substring=true).assertExists()
        ui.onNodeWithText("89:11",substring=true).performClick()
        ui.runOnIdle { assertEquals(choices[1].address,chosen) }
    }

    @Test fun otherBrandsCanEditTheirSoundWithoutOpportunitiesToWriteTheDevice() {
        var edit=false
        ui.setContent { EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            StandardControls(standard,null,{edit=true},{})
            CurveEditor(standard,null) {}
        } } }
        ui.onNodeWithText("Device",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("64%",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("Refresh battery").assertIsNotEnabled()
        ui.onNodeWithText("Custom EQ").performClick()
        ui.runOnIdle { assertTrue(edit) }
        ui.onNodeWithText("Use phone EQ").performScrollTo().assertIsEnabled()
        ui.onNodeWithText("Save to buds").assertDoesNotExist()
        ui.onNodeWithText("ANC").assertDoesNotExist()
        ui.onNodeWithText("Choose slot").assertDoesNotExist()
    }

    @Test fun staleCustomFlagDoesNotLabelAPresetActive() {
        val saved = Protocol.newEq.copy(id=8,selected=true,name="Cinema")
        ui.setContent { EncoTheme { Column { DeviceEq(BudsState(eq=1,custom=listOf(saved)),openEditor={}) } } }
        ui.onNodeWithText("Active").assertDoesNotExist()
        ui.onNodeWithContentDescription("Use slot #8").assertExists()
    }
}
