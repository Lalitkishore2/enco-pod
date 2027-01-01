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
class CurveLibraryTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()

    @Test fun saveRecallUndoAndRemoveOfflinePreserveExactGains() {
        val context = object: ContextWrapper(ui.activity) {
            override fun getSharedPreferences(name:String,mode:Int)=super.getSharedPreferences("curves-test.$name",mode)
        }
        context.prefs.edit { clear() }
        fun copies() = CurveCopies.read(context.prefs.getStringSet(CurveCopies.KEY,null))
        ui.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { CurveEditor(Status(),null){} } }
            }
        }
        fun tap(title:String) = ui.onNodeWithText(title).performScrollTo().performClick()
        tap("Cinema")
        tap("My curves")
        ui.onNode(hasSetTextAction()).performTextReplacement("Film")
        ui.onNodeWithText("Save a copy").performClick()
        ui.runOnIdle { assertEquals(EqShape.ideas["Cinema"],copies().single().gains) }
        tap("Warm")
        tap("My curves · 1")
        ui.onNodeWithText("Film").performClick()
        ui.onNodeWithText("Cinema").assertIsSelected()
        tap("Undo")
        ui.onNodeWithText("Warm").assertIsSelected()
        tap("My curves · 1")
        ui.onNodeWithContentDescription("Remove Film").performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.runOnIdle { assertEquals(1,copies().size) }
        ui.onNodeWithContentDescription("Remove Film").performClick()
        ui.onNodeWithText("Remove copy").performClick()
        ui.onNodeWithText("Close").performClick()
        ui.runOnIdle { assertTrue(copies().isEmpty()) }
        ui.onNodeWithText("Warm").assertIsSelected()
        ui.onNodeWithText("Save to buds").assertIsNotEnabled()
    }
}
