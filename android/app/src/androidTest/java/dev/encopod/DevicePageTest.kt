package dev.encopod

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class DevicePageTest {
    @get:Rule val ui = createComposeRule()

    @Test fun touchAssignmentsSwitchSidesAndRetainSharedHold() {
        val touches = listOf(
            Touch(5, "Left · Double tap", 5, mapOf(5 to "Previous track")),
            Touch(1, "Right · Double tap", 6, mapOf(6 to "Next track")),
            Touch(100, "Both · Hold to cycle", 3, mapOf(3 to "ANC / Off"))
        )
        ui.setContent { EncoTheme { Column { TouchPage(touches) } } }
        ui.onNodeWithText("Left").assertIsSelected()
        ui.onNodeWithText("Previous track").assertIsDisplayed()
        ui.onNodeWithText("Right").performClick().assertIsSelected()
        ui.onNodeWithText("Next track").assertIsDisplayed()
        ui.onNodeWithText("Previous track").assertDoesNotExist()
        ui.onNodeWithText("ANC / Off").assertIsDisplayed()
    }

    @Test fun customEqCanBeCancelledWithoutAWrite() {
        ui.setContent { EncoTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val buds = BudsState(eq=0,custom=emptyList())
                DeviceEq(buds)
                CurveEditor(Status(audio=true,buds=buds),null) {}
            }
        } }
        ui.onNodeWithText("Original Sound").assertIsSelected()
        ui.onNodeWithText("Bass Boost").assertIsNotSelected()
        ui.onNodeWithText("Save to buds").performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performTextClearance()
        ui.onNodeWithText("Save").assertIsNotEnabled()
        ui.onNodeWithText("Enter a preset name.").assertExists()
        ui.onNodeWithText("Cancel").assertIsDisplayed().performClick()
        ui.onNodeWithText("Save").assertDoesNotExist()
        ui.onNodeWithText("Save to buds").performScrollTo().performClick()
        ui.onNodeWithText("Save").assertIsEnabled()
        ui.onNodeWithText("Enter a preset name.").assertDoesNotExist()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Undo").performScrollTo()
        ui.onNodeWithContentDescription("16000 Hz").assertExists()
        ui.onNodeWithText("Original Sound").assertIsSelected()
    }

    @Test fun dualConnectionShowsOnlyReportedPeers() {
        ui.setContent { EncoTheme { Column {
            DualPage(BudsState(dual=true, devices=listOf("Phone","Laptop")))
        } } }
        ui.onNodeWithText("Connect two devices").assertIsOn()
        listOf("Phone","Laptop").forEach { ui.onNodeWithText(it).assertIsDisplayed().assertHasNoClickAction() }
    }
}
