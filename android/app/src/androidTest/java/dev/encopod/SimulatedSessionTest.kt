package dev.encopod

import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
class SimulatedSessionTest {
    @get:Rule val ui = createComposeRule()
    private lateinit var editorContext: ContextWrapper

    // A previous run may already have backed up the slot. Use a clean test-only
    // library so the confirmation and duplicate handling stay reproducible.
    private fun showEditor(content: @Composable () -> Unit) {
        val app = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val context = object : ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("simulated-session.$name", mode)
        }
        context.prefs.edit().clear().apply()
        context.listeningPrefs.edit().clear().apply()
        editorContext=context
        ui.setContent { CompositionLocalProvider(LocalContext provides context, content = content) }
    }

    // One complete short frame per write. Only a subsequent read returns the changed value.
    private class Firmware(val customEnabled:Boolean=false, val filled:Boolean=false) : OutputStream() {
        private val replies = LinkedBlockingQueue<ByteArray>()
        val input = object : InputStream() {
            override fun read(): Int = error("Expected buffered input")
            override fun read(dst: ByteArray, off: Int, len: Int): Int {
                val packet = replies.take()
                if (packet.isEmpty()) return -1
                check(packet.size <= len)
                packet.copyInto(dst, off)
                return packet.size
            }
        }
        override fun close() { replies.offer(byteArrayOf()) }
        val chimes = CopyOnWriteArrayList<Int>()
        val saves = CopyOnWriteArrayList<List<Int>>()
        // These three slot records use this model’s actual frequencies and duplicate names.
        private val records = mutableMapOf(
            7 to "fa0607054d79204551063e00fafa00fae803faa00ffa401ffa803efa",
            8 to "fa0608054d79204551063e0004fa0002e80300a00fff401f00803e01",
            9 to "fa0609054d79204551063e00fffa0000e80300a00f02401f03803e02"
        ).mapValues { (_,hex) -> hex.chunked(2).map { it.toInt(16) } }.toMutableMap()
        private fun slots(active:Int) = listOf(3) + records.flatMap { (id,record) ->
            listOf(if (active == id) 1 else 0) + record
        }
        private var stored = if(filled) slots(9) else listOf(0)
        private var noise = 1
        private var eq = if(filled) 9 else 0
        private var game = 0
        private var dual = 1
        private var table = listOf(1, 1, 1, 2, 5)

        override fun write(b: Int): Unit = error("Expected complete packet")
        override fun write(packet: ByteArray) {
            val bytes = packet.map { it.toInt() and 255 }
            val cmd = bytes[4] or (bytes[5] shl 8)
            val data = bytes.drop(9)
            var ack=0
            val result = when (cmd) {
                0x100 -> if(customEnabled) listOf(0xa8,5,0,0,4) else listOf(0xa8, 5) // Gestures, chime, switches, ANC and built-in EQ.
                0x103 -> listOf(0x10, 0xa0, 6)
                0x106 -> listOf(3, 1, 71, 2, 62, 3, 95)
                0x200 -> listOf(0)
                0x10c -> if (data.first() == 1) listOf(1, 1, noise) else listOf(2, 1, 3)
                0x10d -> listOf(2, 6, game, 17, dual)
                0x10f -> listOf(eq)
                0x108 -> table
                0x122 -> stored
                0x418 -> {
                    saves.add(data)
                    if(filled) {
                        check(data[0]==2 && data[3] in records.keys)
                        eq=data[3]
                        records[eq]=data.drop(1)
                        stored=slots(eq)
                    } else if(saves.size==1) ack=1 else {
                        eq=4
                        stored=listOf(1,1,data[1],data[2],4)+data.drop(4)
                    }
                    listOf(if(filled) eq else 4)
                }
                else -> {
                    when (cmd) {
                        0x404 -> { check(data.take(2) == listOf(1, 1)); noise = data[2] }
                        0x406 -> eq = data.single()
                        0x403 -> when (data[0]) {
                            6 -> game = data[1]
                            17 -> dual = data[1]
                            else -> error("Unexpected switch")
                        }
                        0x401 -> table = data
                        0x400 -> chimes.add(data.single())
                        else -> error("Unexpected request $cmd")
                    }
                    emptyList()
                }
            }
            val header = listOf(0xaa, 8 + result.size, 0, 0, bytes[4], bytes[5] or 128,
                bytes[6], 1 + result.size, 0, ack)
            replies.offer((header + result).map { it.toByte() }.toByteArray())
        }
    }

    private fun show(label: String) = ui.onNodeWithText(label).performScrollTo().assertIsDisplayed()

    @Test fun controlsUpdateFromReadbackAndChimeRequiresConfirmation() {
        val wire = Firmware()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val original = BudsLink.status.value
        check(BudsLink.service == null)
        val session = scope.async {
            val service = BudsService()
            BudsLink.service = service
            BudsLink.status.value = Status(audio = true, connecting = true)
            service.session(wire, wire.input, wire)
        }
        fun confirmed(matches: (BudsState) -> Boolean) {
            ui.waitUntil(12_000) {
                val state = BudsLink.status.value
                session.isCompleted || (!state.awaiting && matches(state.buds))
            }
            if (session.isCompleted) runBlocking { session.await() }
            assertNull(BudsLink.status.value.issue)
        }
        try {
            ui.setContent {
                val state = BudsLink.status.collectAsState().value
                val buds = state.buds
                EncoTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        buds.noise?.let { NoisePanel(it) { value -> BudsLink.send("noise", value) } }
                        DeviceEq(buds)
                        buds.game?.let { Toggle("Game mode", it) { on -> BudsLink.send("game", if (on) 1 else 0) } }
                        DualPage(buds)
                        TouchPage(buds.touches)
                        FindTab(state, null, 0) {}
                    }
                }
            }
            confirmed { it.touches.size == 2 && it.left?.level == 71 }
            ui.onNodeWithText("Create preset").assertDoesNotExist()
            show("ANC").assertIsSelected()
            val context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val switch=context.notification(BudsLink.status.value).actions.first()
            assertEquals("Transparency",switch.title.toString())
            switch.actionIntent.send()
            confirmed { it.noise == 2 }
            show("ANC").performClick()
            confirmed { it.noise == 1 }
            show("Transparency").performClick()
            confirmed { it.noise == 2 }
            show("Transparency").assertIsSelected()
            show("Bass Boost").performClick()
            confirmed { it.eq == 1 }
            show("Bass Boost").assertIsSelected()
            show("Game mode").assertIsOff().performClick()
            confirmed { it.game == true }
            show("Game mode").assertIsOn()
            show("Connect two devices").assertIsOn().performClick()
            confirmed { it.dual == false }
            show("Connect two devices").assertIsOff()
            show("Double tap").performClick()
            ui.onNodeWithText("Next track").performClick()
            confirmed { it.touches.first().function == 6 }
            show("Next track")
            show("Ring both earbuds").performClick()
            ui.onNodeWithText("Take both earbuds out").assertIsDisplayed()
            assertTrue(wire.chimes.isEmpty())
            ui.onNodeWithText("Ring both").performClick()
            ui.waitUntil(4_000) { wire.chimes.size == 1 }
            show("Stop sound").performClick()
            ui.waitUntil(4_000) { wire.chimes.size == 2 }
            assertEquals(listOf(1, 0), wire.chimes.toList())
            show("Ring both earbuds")
        } finally {
            scope.cancel()
            wire.close()
            try {
                runBlocking { withTimeout(5_000) { session.join() } }
            } finally {
                BudsLink.service = null
                BudsLink.status.value = original
            }
        }
    }

    @Test fun filledSlotsRequireConfirmationAndDetailCanBeReselectedWithoutRenaming() {
        val fake=Firmware(customEnabled=true,filled=true)
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val prev=BudsLink.status.value
        val session=scope.async {
            val service=BudsService()
            BudsLink.service=service
            BudsLink.status.value=Status(audio=true,connecting=true)
            service.session(fake,fake.input,fake)
        }
        try {
            val editor=androidx.compose.runtime.mutableStateOf(true)
            showEditor {
                val state=BudsLink.status.collectAsState().value
                EncoTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (editor.value) CurveEditor(state,null){ editor.value=false }
                        else DeviceEq(state.buds,openEditor={})
                    }
                }
            }
            ui.waitUntil(10_000) { BudsLink.status.value.buds.custom?.size==3 }
            val original = BudsLink.status.value.buds.custom!!
            assertTrue(original[2].selected)
            show("Cinema").performClick()
            show("Choose slot").performClick()
            ui.onNodeWithText("Slot #8 · Bass").performScrollTo().performClick()
            show("Save to buds").performClick()
            ui.onNodeWithText("Replace preset?").assertExists()
            ui.onNodeWithText("Keep old curve on phone").assertIsOn()
            ui.onNodeWithText("Also use Phone EQ").assertIsOn()
            ui.onNodeWithText("Cancel").performClick()
            assertTrue(fake.saves.isEmpty())
            ui.onNodeWithText("My curves").assertExists()
            show("Save to buds").performClick()
            ui.onNode(hasSetTextAction()).assertTextContains("Cinema")
            ui.onNodeWithText("Save").assertIsEnabled().performClick()
            ui.waitUntil(10_000) { ui.onAllNodesWithText("Saved “Cinema” in slot #8.",substring=true).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("My curves · 1").assertExists()
            val prefs=editorContext.listeningPrefs
            assertTrue(prefs.getBoolean("eq",false))
            fun checkPhone(preset:CustomEq) {
                assertEquals(PhoneCurve.fromBands("Test",preset.frequencies,preset.gains)!!.gains,
                    ListeningPolicy.parseBands(prefs.getString("bands",null)))
            }
            checkPhone(BudsLink.status.value.buds.custom!![1])
            show("Done").performClick()
            ui.onNodeWithContentDescription("Use slot #9").performScrollTo().performClick()
            ui.waitUntil(10_000) {
                val status=BudsLink.status.value
                !status.awaiting && status.buds.custom?.last()?.selected==true
            }
            val final=BudsLink.status.value.buds.custom!!
            assertEquals(original[0],final[0])
            assertEquals("Cinema",final[1].name)
            assertEquals(EqShape.ideas.getValue("Cinema"),final[1].gains)
            assertEquals(original[2],final[2])
            ui.onNodeWithContentDescription("Use slot #9 on phone").performScrollTo().performClick()
            checkPhone(original[2])
            assertEquals(listOf(8,9),fake.saves.map { it[3] })
            assertNull(BudsLink.status.value.issue)
        } finally {
            scope.cancel()
            fake.close()
            runBlocking { withTimeout(5000) { session.join() } }
            BudsLink.status.value=prev
            BudsLink.service=null
        }
    }

    @Test fun failedCustomSaveCanRetryAndOnlyReadbackConfirmsIt() {
        val fake=Firmware(true)
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val prev=BudsLink.status.value
        val session=scope.async {
            val service=BudsService()
            BudsLink.service=service
            BudsLink.status.value=Status(audio=true,connecting=true)
            service.session(fake,fake.input,fake)
        }
        try {
            showEditor {
                val state=BudsLink.status.collectAsState().value
                EncoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { CurveEditor(state,null){} } }
            }
            ui.waitUntil(6000) { BudsLink.status.value.buds.custom!=null }
            show("Cinema").performClick()
            show("Save to buds").performClick()
            ui.onNode(hasSetTextAction()).performTextReplacement("Room")
            ui.onNodeWithText("Save").performClick()
            ui.waitUntil(8000) { ui.onAllNodesWithText("Save unconfirmed",substring=true).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(1,fake.saves.size)
            assertFalse(editorContext.listeningPrefs.getBoolean("eq",false))
            show("Save to buds").performClick()
            ui.onNodeWithText("Room").assertExists()
            ui.onNodeWithText("Also use Phone EQ").performScrollTo().performClick().assertIsOff()
            ui.onNodeWithText("Save").performClick()
            ui.waitUntil(8000) { ui.onAllNodesWithText("Saved “Room”",substring=true).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(2,fake.saves.size)
            assertFalse(editorContext.listeningPrefs.getBoolean("eq",false))
            assertFalse(editorContext.prefs.getBoolean("alsoUsePhone",true))
            assertEquals(EqShape.ideas.getValue("Cinema"),BudsLink.status.value.buds.custom!!.single().gains)
        } finally {
            scope.cancel()
            fake.close()
            runBlocking { withTimeout(5000) { session.join() } }
            BudsLink.status.value=prev
            BudsLink.service=null
        }
    }
}
