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
        ui.onNodeWithText("Battery · 64%").assertIsDisplayed()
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
