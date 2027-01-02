package dev.encopod

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceLayoutTest {
    @get:Rule val ui=createComposeRule()
    private val id="03:00:00:00:00:01"

    @Test fun eachProductIllustrationRendersWithTheSameSpacing() {
        val art=listOf(DeviceArt.BUDS,DeviceArt.HEADPHONES,DeviceArt.NECKBAND,DeviceArt.SPEAKER)
        ui.setContent { EncoTheme { Surface(color=Ice) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                for (item in art) Portrait(item)
            }
        } } }
        val sizes=art.map {
            ui.onNodeWithContentDescription(it.label).performScrollTo().assertIsDisplayed()
                .fetchSemanticsNode().size
        }
        assertEquals(1,sizes.distinct().size)
        assertTrue(sizes.first().width>0)
    }

    @Test fun sharedBatteryAlignmentAndModelControlsSurviveThemeAndFontChanges() {
        val pair=PairedOutput(id,"OnePlus Nord Buds 4",true)
        val levels=mapOf("Left" to 100,"Right" to 9,"Case" to 43)
        val status=Status(audio=true,deviceName=pair.title,batteryAddress=id)
            .withCells(id,levels,setOf("Left"))
        val settings=HardwareResult(BudReply(listOf(
            BudControl(GAME,offOn,1),
            BudControl(ONBOARD_EQ,listOf("Balanced","Serenade","Bass Mode"),1),
            BudControl(NOISE,listOf("Off","ANC","Transparency"),2))))
        var large by mutableStateOf(false)
        ui.setContent {
            val density=LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density,if (large) 1.45f else 1f)) {
                EncoTheme(dark=!large) {
                    Surface(color=Ice) {
                        Column(Modifier.width(if (large) 300.dp else 390.dp).padding(horizontal=16.dp)
                            .verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            Panel { BatteryStrip(status.batteryParts()) }
                            HardwareControls(pair,true,settings,false)
                        }
                    }
                }
            }
        }
        repeat(2) {
            val row=listOf("100%","9%","43%").map { text ->
                ui.onNodeWithText(text,useUnmergedTree=true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            }
            assertTrue(row.zipWithNext().all { (a,b) -> a.right < b.left && a.top==b.top })
            ui.onNodeWithContentDescription("Charging",useUnmergedTree=true).assertExists()
            ui.onNodeWithText("Transparency").performScrollTo().assertIsSelected()
            ui.onNodeWithText("Game mode").performScrollTo().assertIsOn()
            ui.onNodeWithText("Serenade").performScrollTo().performClick()
            ui.onNodeWithText("Bass Mode").assertIsDisplayed()
            ui.onNodeWithText("Cancel").performClick()
            ui.onNodeWithText("Touch controls").assertDoesNotExist()
            ui.onNodeWithText("Left",useUnmergedTree=true).performScrollTo()
            ui.runOnIdle { large=true }
        }
    }

    @Test fun settingsStayVisibleButDisabledWhileReadingBack() {
        val pair=PairedOutput(id,"OnePlus Nord Buds 4",true)
        val initial=HardwareResult(BudReply(listOf(
            BudControl(NOISE,listOf("Off","ANC","Transparency"),1),
            BudControl(GAME,offOn,1),
            BudControl(ONBOARD_EQ,listOf("Balanced","Serenade","Bass Mode"),1))))
        var busy by mutableStateOf(false)
        ui.setContent { EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            HardwareControls(pair,true,initial,busy)
        } } }
        val top=ui.onNodeWithText(GAME).assertIsOn().assertIsEnabled().fetchSemanticsNode().boundsInRoot.top
        ui.runOnIdle { busy=true }
        val pending=ui.onNodeWithText(GAME).assertIsOn().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot.top
        assertEquals(top,pending,0.1f)
        ui.onNodeWithText("ANC").assertIsNotEnabled().assertIsSelected()
        ui.onNodeWithText("Serenade").assertIsNotEnabled()
        ui.onNodeWithText("Checking OnePlus Nord Buds 4…").assertExists()
        ui.runOnIdle { busy=false }
        ui.onNodeWithText(GAME).assertIsOn().assertIsEnabled()
    }

    @Test fun modelSpecificNoiseIndicesAndExtraModesStayIntact() {
        var selected by mutableIntStateOf(0)
        var options by mutableStateOf(listOf("Off","Ambient","ANC"))
        ui.setContent { EncoTheme { Panel { HardwareSetting(BudControl(NOISE,options,selected)) { selected=it } } } }
        ui.onNodeWithText("ANC").performClick().assertIsSelected()
        ui.runOnIdle { assertEquals(2,selected);options=listOf("Off","ANC 1","ANC 2","Ambient","Wind") }
        ui.onNodeWithText("ANC 2").performClick()
        ui.onNodeWithText("Wind").performClick()
        ui.runOnIdle { assertEquals(4,selected) }
    }
}
