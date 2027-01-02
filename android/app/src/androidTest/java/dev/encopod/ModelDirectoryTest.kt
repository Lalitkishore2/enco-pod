package dev.encopod

import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class ModelDirectoryTest {
    @get:Rule val ui=createComposeRule()
    private val app get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val catalog by lazy { app.assets.open("models.tsv").bufferedReader().use(::readCatalog) }

    @Test fun everyDirectoryEntryHasACategoryPortraitAndTheDeviceOverridesConflictingNames() {
        for (model in catalog.models) {
            assertTrue(model.name,model.art.image!=0)
            assertEquals(model.kind,model.art.label)
        }
        val id="03:20:AB:10:42:01"
        val disguised=PairedOutput(id,"OnePlus Nord Buds 4",true,leSpeaker=true)
        assertEquals(DeviceArt.SPEAKER,deviceArt(disguised,catalog.match(disguised.title)))
        val unknown=PairedOutput(id,"Unknown Bluetooth device",true)
        assertEquals(DeviceArt.OTHER,deviceArt(unknown,catalog.match(unknown.title)))
        val enco=PairedOutput(id,"OPPO Enco Buds3 Pro+",true)
        assertEquals(DeviceArt.ENCO,deviceArt(enco,catalog.match(enco.title)))
        assertEquals(unknown.title,Status().displayName(unknown))
        assertEquals("My earbuds",Status().displayName(null))
    }

    @Test fun thePackagedDirectoryOnlyOpensRealPairedAddresses() {
        val pairs=listOf(PairedOutput("03:20:AB:10:42:01","Rockerz 518",true),
            PairedOutput("03:20:AB:10:42:02","Rockerz 518",true))
        var selected:String?=null
        ui.setContent { EncoTheme { ModelDirectory(catalog,pairs,"",{},{selected=it}) } }
        ui.onNodeWithText("636 names",substring=true).assertExists()
        ui.onNodeWithText("All types").performClick()
        ui.onNodeWithText("Headphones").performClick()
        ui.onNodeWithText("300 names",substring=true).assertExists()
        ui.onNodeWithText("Brand or model").performTextReplacement("boat 518")
        ui.onNodeWithText("boAt Rockerz 518").assertExists()
        ui.onNodeWithContentDescription("Headphones").assertExists()
        ui.onNodeWithText("Open controls · 42:02").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(pairs[1].address,selected) }
        ui.onNodeWithText("Brand or model").performTextReplacement("AirPods Max 2")
        ui.onNodeWithText("Bluetooth settings").performScrollTo().assertExists()
        ui.onNodeWithText("Open controls",substring=true).assertDoesNotExist()
        ui.onNodeWithText("All features").assertIsDisplayed().performClick()
        ui.onNodeWithText("Device settings").performClick()
        ui.onNodeWithText("No matches",substring=true).assertExists()
        ui.onNodeWithText("Clear").performClick()
        ui.onNodeWithText("636 names",substring=true).assertExists()
    }

    @Test fun distinctBluetoothNamesWithTheSameSuffixRemainIdentifiable() {
        val pairs=listOf(PairedOutput("04:00:00:00:00:00","WH-CH520",true),
            PairedOutput("05:00:00:00:00:00","Sony WH-CH520",true))
        var selected:String?=null
        ui.setContent { EncoTheme { ModelDirectory(catalog,pairs,"CH520",{},{selected=it}) } }
        for (pair in pairs) {
            ui.onNodeWithText("Open ${pair.title} · 00:00").performScrollTo().performClick()
            ui.runOnIdle { assertEquals(pair.address,selected) }
        }
    }

    @Test fun controlsAndSavedProfilesFollowThePairInsteadOfItsModelName() {
        val phone=object:ContextWrapper(app) {
            override fun getSharedPreferences(name:String,mode:Int)=super.getSharedPreferences("model-test.$name",mode)
        }
        phone.listeningPrefs.edit().clear().apply()
        val first=PairedOutput("03:20:AB:10:42:01","boAt Rockerz 518",true)
        val second=first.copy(address="03:20:AB:10:42:02")
        val third=first.copy(address="03:20:AB:10:42:03",name="AirPods Max 2")
        val active=mutableStateOf(first)
        fun switch(next:PairedOutput)=ui.runOnIdle {
            phone.switchHistory(active.value.address,next.address)
            active.value=next
        }
        ui.setContent { CompositionLocalProvider(LocalContext provides phone) {
            EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
                val pair=active.value
                key(pair.address) {
                    StandardControls(Status(deviceName=pair.title),pair.address,{},{},pair,listed=catalog.match(pair.title))
                }
            } }
        } }
        ui.onNodeWithText("Voices").performScrollTo().performClick()
        ui.onNodeWithText("Phone EQ").assertIsOn()
        ui.onNodeWithText("Pause on disconnect").performScrollTo().performClick()
        ui.onNodeWithText("Media volume ceiling").performScrollTo().performClick()
        switch(second)
        ui.onNodeWithText("Phone EQ").assertIsOff()
        ui.onNodeWithText("Pause on disconnect").assertIsOff()
        ui.onNodeWithText("Deep bass").performScrollTo().performClick()
        switch(third)
        ui.onNodeWithText("Phone EQ").assertIsOff()
        ui.onNodeWithText("Open the case",substring=true).assertDoesNotExist()
        switch(first)
        ui.onNodeWithText("Phone EQ").assertIsOn()
        ui.onNodeWithText("Media volume ceiling").assertIsOn()
        ui.onNodeWithText("Pause on disconnect").assertIsOn()
        ui.runOnIdle {
            assertEquals(ListeningPolicy.presets["Voices"],ListeningPolicy.parseBands(phone.listeningPrefs.getString("bands",null)))
        }
    }
}
