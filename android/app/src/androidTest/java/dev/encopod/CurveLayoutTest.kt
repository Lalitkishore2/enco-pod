package dev.encopod

import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.*
import androidx.core.content.edit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class CurveLayoutTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun offlineDarkEditorRetainsDraftAndRespondsToLargeTypeAndFineAdjustment() {
        val phone = object: ContextWrapper(ui.activity) {
            override fun getSharedPreferences(name:String, mode:Int) = super.getSharedPreferences("testeditor.$name",mode)
        }
        phone.prefs.edit { clear() }
        phone.listeningPrefs.edit { clear() }
        var revision by mutableIntStateOf(0)
        var status by mutableStateOf(Status())
        ui.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalContext provides phone,LocalDensity provides Density(density,1.25f)) {
                EncoTheme(dark=true) {
                    key(revision) {
                        Column(Modifier.width(320.dp).verticalScroll(rememberScrollState()).padding(horizontal=16.dp)) {
                            CurveEditor(status,null){}
                        }
                    }
                }
            }
        }
        fun show(text:String) = ui.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        show("Save to buds").assertIsNotEnabled()
        show("Warm").performClick()
        show("Fine tune").performClick()
        show("+1 dB").performClick()
        show("Undo").performClick()
        ui.runOnIdle { revision++ }
        show("Warm").assertIsSelected()
        show("Use phone EQ").performClick()
        ui.runOnIdle {
            assertTrue(phone.listeningPrefs.getBoolean("eq",false))
            status=Status(audio=true,connecting=true)
        }
        show("Reading presets from your earbuds…")
        ui.runOnIdle { status=Status(audio=true,buds=BudsState(custom=emptyList())) }
        show("Save to buds").assertIsEnabled()
        ui.runOnIdle { status=status.copy(awaiting=true) }
        show("Save to buds").assertIsNotEnabled()
        ui.runOnIdle {
            status=Status(audio=true,buds=BudsState(custom=(3..5).map { Protocol.newEq.copy(id=it) }))
        }
        show("Choose slot").assertIsEnabled().performClick()
        ui.onNodeWithText("Choose earbud slot").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("All three slots",substring=true).assertExists()
        show("Reset").performClick()
        show("Balanced").assertIsSelected()
    }

    @Test fun curveSupportsTouchDragAndKeyboardFocus() {
        lateinit var manager:InputModeManager
        ui.setContent {
            manager=LocalInputModeManager.current
            EncoTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { CurveEditor(Status(),null){} }
            }
        }
        ui.onNodeWithText("Balanced").performScrollTo().performClick()
        ui.runOnIdle { manager.requestInputMode(InputMode.Keyboard) }
        val bass = ui.onNodeWithContentDescription("62 Hz").performSemanticsAction(SemanticsActions.RequestFocus)
        bass.assertIsFocused().performTouchInput { swipe(center,center.copy(y=center.y-38.dp.toPx()),420) }
        ui.onNodeWithText("Fine tune").assertIsSelected()
        ui.onNodeWithText("Custom").assertExists()
        ui.onNodeWithText("Undo").performScrollTo().performClick()
        ui.onNodeWithText("Balanced").assertIsSelected()
    }
}
