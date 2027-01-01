package dev.encopod

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class UiTest {
    @get:Rule val ui = createComposeRule()

    @Test fun assistAndBackgroundControlsStayLocalWhenDisconnected() {
        ui.setContent { EncoTheme { Dashboard() } }
        ui.onNodeWithText("Sound").performClick()
        ui.onNodeWithText("Assist").performClick()
        ui.onNodeWithText("Live Listen").assertIsNotEnabled()
        ui.onNodeWithText("Adaptive noise control").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithText("Ambience").assertIsDisplayed().performClick()
        ui.onNode(hasText("Rain") and hasClickAction()).performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("15 min").performScrollTo().performClick()
        ui.onNodeWithText("Play rain").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithText("Setup").performClick()
        ui.onNodeWithText("Battery & reminders").performScrollTo().performClick()
        ui.onNodeWithText("Keep battery history").performScrollTo().performClick()
        ui.onNodeWithText("Waiting for a battery reading.").assertExists()
        ui.onNodeWithText("Keep battery history").performClick()
        ui.onNodeWithText("Waiting for a battery reading.").assertDoesNotExist()
    }

    @Test fun sceneEditorIsAvailableBeforeApplyingAChange() {
        val state = Status(audio=true,frames=2,buds=BudsState(noise=1,game=false,eq=0))
        ui.setContent { EncoTheme { ListeningModes(state) } }
        ui.onNodeWithText("Edit").performClick()
        ui.onAllNodesWithText("Focus").onLast().performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Edit").assertIsDisplayed()
    }

    @Test fun disconnectedNavigationAndExplanation() {
        ui.setContent { EncoTheme { Dashboard() } }
        ui.onNodeWithText("My earbuds").assertIsDisplayed()
        ui.onNodeWithText("ANC").assertDoesNotExist()
        ui.onNodeWithText("Sound").performClick()
        ui.onNodeWithText("10-band equalizer").assertIsDisplayed()
        ui.onNodeWithText("Find").performClick()
        ui.onNodeWithText("Last known place").assertIsDisplayed()
        ui.onNodeWithText("Ring both earbuds").assertDoesNotExist()
        ui.onNodeWithText("Setup").performClick()
        ui.onNodeWithText("Connection").assertIsDisplayed().performClick()
        ui.onNodeWithText("Connect automatically").assertIsDisplayed()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Diagnostics").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Buds").performClick()
        ui.onNodeWithText("My earbuds").assertIsDisplayed()
    }

    @Test fun eachSetupGroupHasAReturnPathAndTheSoundTabsStayVisible() {
        ui.setContent { EncoTheme { Dashboard() } }
        ui.onNodeWithText("Setup").performClick()
        SetupGroup.entries.forEach { group ->
            ui.onNodeWithText(group.title).performScrollTo().performClick()
            ui.onNodeWithContentDescription("Back").assertIsDisplayed().performClick()
            ui.onNodeWithText("Earbuds").assertExists()
        }
        ui.onNodeWithText("Sound").performClick()
        ui.onNodeWithText("Media volume ceiling").performScrollTo()
        ui.onNodeWithText("Timers").assertIsDisplayed().performClick()
        ui.onNodeWithText("Assist").assertIsDisplayed().performClick()
        ui.onNodeWithText("Live Listen").assertExists()
        ui.onNodeWithText("Tuning").assertIsDisplayed().performClick()
        ui.onNodeWithText("Media volume ceiling").assertIsDisplayed()
    }

    @Test fun narrowModeSwitchWithLargerText() {
        var selection by mutableIntStateOf(0)
        ui.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density,1.25f)) {
                EncoTheme {
                    Column(Modifier.width(320.dp).padding(horizontal=16.dp)) {
                        NoisePanel(selection) { selection = it }
                    }
                }
            }
        }
        ui.onNodeWithText("Off").assertIsSelected()
        ui.onNodeWithText("ANC").performClick().assertIsSelected()
        ui.onNodeWithText("Transparency").performClick().assertIsSelected()
        ui.runOnIdle { assertEquals(2,selection) }
        ui.onNodeWithText("Off").performClick().assertIsSelected()
    }

    @Test fun batteryPartialStateAndFindConfirmation() {
        val state = Status(true,buds=BudsState(left=Cell(82,false),right=Cell(50,true),canFind=true,product=Protocol.PRODUCT_ID))
        ui.setContent { EncoTheme { Column { Hero(state); FindTab(state,null,0) {} } } }
        ui.onNodeWithText("82%",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("50%",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("—",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("Ring both earbuds").performClick()
        ui.onNodeWithText("Take both earbuds out").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Take both earbuds out").assertDoesNotExist()
    }
}
