package dev.encopod

import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.edit
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class ExtraUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    // Exercise the app's preference readers without changing a saved pair or personal settings.
    private val context by lazy {
        object : ContextWrapper(ui.activity) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("extra-ui.$name", mode)
        }
    }

    @Before fun startWithEmptySettings() {
        listOf(context.prefs, context.listeningPrefs, context.batteryPrefs).forEach {
            it.edit { clear() }
        }
    }

    private fun screen(content: @Composable () -> Unit) {
        ui.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                EncoTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) { content() }
                }
            }
        }
    }

    private fun show(text: String) = ui.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    @Test fun soundLinksToBuiltInControlsOnlyForTheReportingDevice() {
        val id="03:20:AB:10:42:01"
        val state=Status(audio=true,deviceName="OnePlus Nord Buds 3r",batteryAddress=id,
            hardwareSettings=listOf(ONBOARD_EQ,GAME))
        val selected=androidx.compose.runtime.mutableStateOf(id)
        var tapped=false
        screen { SoundTools(selected.value,state,section=0) { tapped=true } }
        show("Earbud EQ · Game mode").performClick()
        ui.runOnIdle { assertTrue(tapped);selected.value="03:20:AB:10:42:02" }
        ui.onNodeWithText("Built-in settings").assertDoesNotExist()
    }

    @Test fun connectionPreviewUsesTheSelectedNameAndOnlyTheReportedCells() {
        val pair=PairedOutput("03:20:AB:10:42:01","OnePlus Nord Buds 3r",true)
        val linked=Status(audio=true,deviceName=pair.title,batteryAddress=pair.address,stage="Audio connected")
        fun labels(view:android.view.View):List<String> = when (view) {
            is android.widget.TextView -> if (view.visibility==android.view.View.VISIBLE) listOf(view.text.toString()) else emptyList()
            is android.view.ViewGroup -> (0 until view.childCount).flatMap { labels(view.getChildAt(it)) }
            else -> emptyList()
        }
        ui.runOnIdle {
            val card=ConnectCard(context,DeviceArt.BUDS,Status().displayName(pair))
            val view=card.preview(Status()) {}
            assertTrue(labels(view).containsAll(listOf(pair.title,"Disconnected")))
            assertFalse(labels(view).contains(MODEL))
            card.update(linked.withCells(pair.address,mapOf("Right" to 46),setOf("Right")))
            assertTrue(labels(view).containsAll(listOf("Left","—","Right","46% ↑")))
            assertFalse(labels(view).contains("Case"))
            card.update(linked.withSystemLevel(pair.address,78))
            assertTrue(labels(view).containsAll(listOf("Device","78%")))
            assertFalse(labels(view).contains("Right"))
        }
    }

    @Test fun setupPersistsAutoConnectAndCancelsTheGamePicker() {
        val group=androidx.compose.runtime.mutableStateOf<SetupGroup?>(null)
        screen { SetupTab(Status(), null, 0, {},group.value,{group.value=it},{}) }
        show("Connection").performClick()
        show("Connect automatically").assertIsOff().performClick().assertIsOn()
        assertTrue(context.prefs.getBoolean("auto", false))
        show("Connect automatically").performClick().assertIsOff()
        assertFalse(context.prefs.getBoolean("auto", true))
        show("Preview connection card").performClick()
        ui.onNode(isDialog()).assertIsDisplayed()
        // The new Android window can be visible before it receives Back events.
        ui.waitUntil(5000) { !ui.activity.hasWindowFocus() }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        ui.waitUntil(5000) { ui.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        ui.onNode(isDialog()).assertDoesNotExist()
        ui.runOnIdle {group.value=null}
        show("App routines").performClick()
        show("Choose games").performClick()
        ui.onNodeWithText("Search apps").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Search apps").assertDoesNotExist()
        assertFalse(context.prefs.contains("games"))
        ui.runOnIdle {group.value=null}
        show("Background access").performClick()
        show("Enco Pod app info")
        show("Battery optimization")
        if (context.autostartSettings() == null)
            ui.onNodeWithText("Open autostart settings").assertDoesNotExist()
        else show("Open autostart settings")
        ui.runOnIdle {group.value=null}
        show("Diagnostics").performClick()
        ui.onNodeWithText("No hardware readings yet", substring = true).assertExists()
        ui.onNodeWithText("End current session").assertDoesNotExist()
    }

    @Test fun privacyWorksOfflineWithoutConnectingOrGrantingAccess() {
        val group=androidx.compose.runtime.mutableStateOf<SetupGroup?>(null)
        screen { SetupTab(Status(), null, 0, {},group.value,{group.value=it},{}) }
        show("Privacy policy").performClick()
        show("Phone microphone")
        show("Keeping and deleting data")
        show("Privacy questions")
        show("Open app info")
        assertFalse(context.prefs.getBoolean("auto", false))
        assertFalse(context.prefs.getBoolean("savePlace", false))
    }

    @Test fun assigningACurveCopiesItToTheAppRuleWithoutChangingTheRegularEq() {
        val copy=EqShape.start(Protocol.newEq,"Cinema").copy(name="Movie mix")
        context.prefs.edit { putStringSet(CurveCopies.KEY,setOf(EqShape.encode(copy))) }
        screen { SetupTab(Status(),null,0,{},SetupGroup.APPS,{},{}) }
        show("Assign a sound").performClick()
        ui.onNodeWithText("Movie mix").performScrollTo().performClick()
        ui.onNodeWithText("Apps for Movie mix · Custom").assertExists()
        val choices=ui.onAllNodes(isToggleable() and hasAnyAncestor(isDialog()))
        ui.waitUntil(6000) { choices.fetchSemanticsNodes().isNotEmpty() }
        choices.onFirst().performScrollTo().performClick()
        ui.onNodeWithText("Save").performClick()
        show("Movie mix · Custom")
        val keys=soundRules(context.prefs.getStringSet(APP_RULES,null))
        assertEquals(1,keys.size)
        val rule=routineCurve(keys.values.single())
        assertEquals(PhoneCurve.fromBands("Movie mix",copy.frequencies,copy.gains),rule)
        assertFalse(context.listeningPrefs.getBoolean("eq",false))
        show("Remove").performClick()
        assertTrue(soundRules(context.prefs.getStringSet(APP_RULES,null)).isEmpty())
        assertEquals(1,CurveCopies.read(context.prefs.getStringSet(CurveCopies.KEY,null)).size)
    }

    @Test fun findClearsTheSavedPointAndDoesNotOfferUnpairedSearch() {
        context.prefs.edit {
            putString("point", "0.00000,0.00000")
            putLong("pointTime", 1000L)
            putBoolean("savePlace", true)
        }
        screen { FindTab(Status(), null, 0) {} }
        show("Open in maps")
        show("Clear location and turn off").performClick()
        ui.onNodeWithText("Open in maps").assertDoesNotExist()
        ui.onNodeWithText("Save on this phone").assertIsOff()
        assertFalse(context.prefs.contains("point"))
        assertFalse(context.prefs.contains("pointTime"))
        assertFalse(context.prefs.getBoolean("savePlace", true))
        show("Select a paired device first.")
        ui.onNodeWithText("Search nearby").assertDoesNotExist()
        ui.onNodeWithText("Ring both earbuds").assertDoesNotExist()
    }

    @Test fun notificationActionsDescribeNextStateAndVanishWhenBusy() {
        val connected=Status(audio=true,frames=6,buds=BudsState(noise=1,game=false))
        fun actions(status:Status)=context.notification(status).actions.map { it.title.toString() }
        assertEquals(listOf("Transparency","Game on","End session"),actions(connected))
        assertEquals(listOf("Noise off","Game off","End session"),
            actions(connected.copy(buds=BudsState(noise=2,game=true))))
        assertEquals(listOf("End session"),actions(connected.copy(awaiting=true)))
        assertEquals(listOf("End session"),actions(connected.copy(ringing=true)))
        assertEquals(listOf("End session"),actions(Status()))
    }

    @Test fun tipSizesCanDifferAndClearTogether() {
        screen { SoundTools(null,Status()) }
        show("Assist").performClick()
        ui.onNodeWithContentDescription("Left ear tip S").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithContentDescription("Right ear tip M").performScrollTo().performClick().assertIsSelected()
        show("Tuning").performClick()
        show("Assist").performClick()
        ui.onNodeWithContentDescription("Left ear tip S").assertIsSelected()
        ui.onNodeWithContentDescription("Right ear tip M").assertIsSelected()
        show("Clear sizes").performClick()
        assertFalse(context.listeningPrefs.contains("tip.left"))
        assertFalse(context.listeningPrefs.contains("tip.right"))
    }

    @Test fun directInstallHasNoListenerOrStalePermissionPrompts() {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SERVICES)
        assertFalse(info.services.orEmpty().any { it.permission == android.Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE })
        context.listeningPrefs.edit { putBoolean("say", true) }
        screen { SoundTools(null, Status()) }
        show("Assist").performClick()
        show("Conversation dip").assertIsNotEnabled()
        show("Also use transparency").assertIsNotEnabled()
        ui.onNodeWithText("Announce app names").assertDoesNotExist()
        ui.onNodeWithText("Open notification access").assertDoesNotExist()
        assertTrue(context.listeningPrefs.getBoolean("say", false))
    }

    @Test fun cancelledAnnouncementChoicesAreNotSaved() {
        screen { AnnouncementsPanel() }
        show("Announce app names").assertIsOff().performClick()
        show("Choose apps").performClick()
        ui.onNodeWithText("Search apps").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Search apps").assertDoesNotExist()
        assertFalse(context.listeningPrefs.contains("apps"))
        show("Announce app names").assertIsOn().performClick()
        ui.onNodeWithText("Choose apps").assertDoesNotExist()
        assertFalse(context.listeningPrefs.getBoolean("say", true))
    }

    @Test fun ambienceRestoresSceneTimerAndDuckingWithoutAnAudioRoute() {
        screen { SoundTools(null, Status()) }
        show("Ambience").performClick()
        show("Waves").performClick()
        show("Quieter during media").assertIsOn().performClick()
        show("60 min").performClick()
        show("Play waves").assertIsNotEnabled()
        show("Tuning").performClick()
        show("Ambience").performClick()
        show("Quieter during media").assertIsOff()
        show("60 min").assertIsSelected()
        show("Play waves").assertIsNotEnabled()
        val saved = BackgroundSoundService.settings(context)
        assertEquals(SoundScene.WAVES, saved.scene)
        assertEquals(60, saved.minutes)
        assertFalse(saved.duck)
    }

    @Test fun tuningRetainsThePhonePresetAndCeilingWhenSwitchingTabs() {
        screen { SoundTools(null, Status()) }
        show("10-band equalizer").assertIsOff().performClick()
        show("Voices").performClick()
        show("Fine tune").performClick()
        ui.onNodeWithContentDescription("2k Hz").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithContentDescription("2k Hz gain in decibels").assertExists()
        show("Media volume ceiling").performClick()
        show("Assist").performClick()
        show("Tuning").performClick()
        show("10-band equalizer").assertIsOn()
        show("Voices").assertIsSelected()
        show("Media volume ceiling").assertIsOn()
        ui.onNodeWithContentDescription("Maximum media volume").assertExists()
        val bands = ListeningPolicy.parseBands(context.listeningPrefs.getString("bands", null))
        assertEquals(ListeningPolicy.presets.getValue("Voices"), bands)
    }

    @Test fun modeEditorRejectsBlankNamesAndSavesATimerWithoutApplyingIt() {
        val state = Status(audio = true, awaiting = true, buds = BudsState(noise = 1, eq = 0, game = false))
        screen { ListeningModes(state) }
        show("Transit").assertIsNotEnabled()
        show("Transparency for 1 minute").assertIsNotEnabled()
        show("Edit").performClick()
        ui.onAllNodesWithText("Transit").onLast().performClick()
        ui.onNode(hasSetTextAction()).performTextClearance()
        ui.onNodeWithText("Save").assertIsNotEnabled()
        ui.onNode(hasSetTextAction()).performTextReplacement("Commute")
        show("Return").performClick()
        ui.onNodeWithText("After 15 min").performClick()
        ui.onNodeWithText("Save").assertIsEnabled().performClick()
        show("Commute").assertIsNotEnabled()
        ui.onNodeWithText("15 min").assertExists()
        val original = ListeningMode.defaults[1]
        assertEquals(original.copy(name = "Commute", minutes = 15),
            ListeningMode.decode(context.prefs.getString("scene.1", null), original))
    }
}
