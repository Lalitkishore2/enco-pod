package dev.encopod

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Offline compatibility fixtures. No earbud writes are performed by these tests. */
class ProtocolTest {
    private val p = Protocol()

    private fun hex(s: String): ByteArray = s.filterNot(Char::isWhitespace)
        .chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun frame(cmd: Int, payload: ByteArray, seq: Int = 1): ByteArray {
        val n = payload.size + 7
        val len = if (n < 128) byteArrayOf(n.toByte()) else byteArrayOf(
            (n or 128).toByte(), (n shr 7).toByte()
        )
        return byteArrayOf(0xAA.toByte()) + len + byteArrayOf(
            0, 0, cmd.toByte(), (cmd shr 8).toByte(), seq.toByte(),
            payload.size.toByte(), (payload.size shr 8).toByte()
        ) + payload
    }

    private fun receive(cmd: Int, payload: String, seq: Int = 1) = p.feed(frame(cmd, hex(payload), seq))
    private fun setup() = receive(0x8100, "00 FF 77 5A EA 67 0E 20 07")
    private fun ByteArray.cmd() = (this[4].toInt() and 255) + 256 * (this[5].toInt() and 255)
    private fun ByteArray.seq() = this[6].toInt() and 255
    private fun ByteArray.body() = copyOfRange(9, size)

    @Test fun proPlusReportedProfileAndControlsOnFirmware110110100() {
        // Payloads from this pair. Host names, addresses and serial data are omitted.
        p.start()
        val reads = receive(0x8100, "00 FF 25 52 EA 45 14", 1)
        receive(0x8103, "00 10 A0 06", 2)
        receive(0x8106, "00 03 01 32 02 32 03 01", 3)
        val subscription = receive(0x8200, "00 02 02 01", 4).single()
        assertTrue(p.ready)
        assertEquals("06A010", p.state.product)
        assertEquals(Cell(50, false), p.state.left)
        assertEquals(Cell(50, false), p.state.right)
        assertEquals(Cell(1, false), p.state.case)
        assertEquals(0x0205, subscription.cmd())
        assertArrayEquals(hex("01 01"), subscription.body())
        assertEquals(listOf(0x010C, 0x010D, 0x010F, 0x0108, 0x010C, 0x0105, 0x0112, 0x0122), reads.map { it.cmd() })
        receive(0x810C, "00 01 01 01", 5)
        receive(0x810D, "00 05 0B 00 11 01 06 00 1B 00 00 00", 6)
        receive(0x810F, "00 00", 7)
        receive(0x8108, "00 0A 02010101 02010206 02010311 02010408 0201060B " +
            "01010101 01010205 01010303 01010408 0101060C", 8)
        receive(0x810C, "00 02 01 03", 9)
        receive(0x8122, "00 00", 12)
        assertEquals(1, p.state.noise)
        assertEquals(false, p.state.game)
        assertEquals(true, p.state.dual)
        assertEquals(0, p.state.eq)
        assertEquals(emptyList<CustomEq>(), p.state.custom)
        // Both opaque hold commands (04 08) stay intact in the table. A separate
        // shared hold setting controls the two buds' ANC / Off cycle.
        assertEquals(listOf(0,1,2,4,5,6,7,9,100), p.state.touches.map { it.index })
        assertEquals(3, p.state.touches.last().function)
        assertEquals(listOf(0x010C, 0x010D, 0x010F), p.pollControls().map { it.cmd() })
    }

    @Test fun pushBeforeHandshakeDoesNotMakeAnUnresponsiveLinkReady() {
        p.start()
        receive(0x0204, "01 03 01 32 02 32 03 01", 34)
        receive(0x8200, "00 02 02 01", 4)
        receive(0x8100, "01", 1)
        assertEquals(0, p.lastReply)
        assertFalse(p.ready)
        assertTrue(p.pollControls().isEmpty())
        receive(0x8100, "00 FF 25 52 EA 45 14", 1)
        assertTrue(p.ready)
        val handshake = p.lastReply
        receive(0x0204, "01 01 02 28")
        receive(0x8106, "00 02 01 32", 3)
        receive(0x810C, "00 01 01 7F", 5)
        assertEquals(handshake, p.lastReply)
        assertEquals(Cell(40, false), p.state.right)
        val battery = p.refresh().first()
        receive(0x8106, "00 03 01 32 02 32 03 01", battery.seq())
        assertTrue(p.lastReply > handshake)
        val batteryFrame = p.lastReply
        val req = p.pollControls().first()
        receive(0x810C, "00 01 01 01", req.seq())
        assertTrue(p.lastReply > batteryFrame)
    }

    @Test fun acknowledgementPushAndPreviousPollCannotConfirmANewWrite() {
        p.start()
        receive(0x8100, "00 FF 25 52 EA 45 14")
        receive(0x810C, "00 01 01 01", 5)
        val poll = p.pollControls().first()
        val write = p.write("noise", 0)!!
        receive(0x8404, "00", write.seq())
        val check = p.readback("noise")
        receive(0x0204, "03 01 01 02")
        receive(0x810C, "00 01 01 02", poll.seq())
        assertEquals(0, p.state.noise)
        assertFalse(p.receivedReadback("noise", check))
        receive(0x810C, "00 01 01 02", check.single().seq())
        assertTrue(p.receivedReadback("noise", check))
        assertFalse(p.receivedReadback("noise", p.readback("noise")))
    }

    @Test fun pollNeverClearsARefusalOrRequestsUnsupportedControls() {
        receive(0x8100, "00 80")
        val request = p.pollControls().single()
        assertEquals(0x010D, request.cmd())
        receive(0x810D, "00 01 06 00", request.seq())
        val write = p.write("game", 1)!!
        receive(0x8403, "0E", write.seq())
        p.pollControls()
        p.refresh(manual = false)
        assertNotNull(p.error)
        p.refresh()
        assertNull(p.error)
        receive(0x8103, "00 50 A8 06")
        assertTrue(p.pollControls().isEmpty())
        assertTrue(p.readback("game").isEmpty())
    }

    @Test fun onlyMatchingReadingsCountAsFresh() {
        setup()
        receive(0x810C, "00 01 01 01")
        val before = p.frames
        val write = p.write("noise", 2)!!
        receive(0x8404, "00",write.seq())
        receive(0x8106, "00 01 01 50")
        receive(0x810C, "00 01 01 7F")
        assertEquals(before,p.readingFrames()["noise"])
        receive(0x810C, "00 01 01 04")
        assertEquals(p.frames,p.readingFrames()["noise"])
        assertEquals(2,p.state.noise)
    }

    @Test fun handshakeAndOnlySupportedReads() {
        val first = p.start()
        assertArrayEquals(hex("AA 07 00 00 00 01 01 00 00"), first.first())
        assertEquals(listOf(0x0100, 0x0103, 0x0106, 0x0200), first.map { it.cmd() })
        val reads = receive(0x8100, "00 80 01")
        assertEquals(listOf(0x010C, 0x010D, 0x010C), reads.map { it.cmd() })
        assertArrayEquals(hex("05 05 0B 11 06 1B"), reads[1].body())
        assertFalse(p.state.canFind)
        assertNull(p.write("find", 1))
        assertTrue(p.refresh().all { it.cmd() in 0x100..0x1FF })
    }

    @Test fun frameSplitAcrossEveryPossibleBoundaryAndCoalescedWithPush() {
        val packet = hex("AA 0F 00 00 06 81 F0 08 00 00 03 01 E4 02 46 03 32")
        val push = hex("AA 0B 00 00 04 02 00 04 00 01 01 02 3C")
        for (split in 0..packet.size) {
            val link = Protocol()
            link.feed(packet, split)
            link.feed(packet.copyOfRange(split, packet.size) + push)
            assertEquals(2, link.frames)
            assertEquals(Cell(100, true), link.state.left)
            assertEquals(Cell(60, false), link.state.right)
            assertEquals(Cell(50, false), link.state.case)
        }
    }

    @Test fun batterySnapshotRemovesAbsentPartsAndIgnoresBrokenLists() {
        receive(0x8106, "00 03 01 64 02 50 03 A1")
        val valid = p.state
        receive(0x8106, "00 00")
        receive(0x8106, "00 02 01 55")
        receive(0x8106, "00 02 01 55 01 44")
        receive(0x8106, "01 01 01 50")
        assertEquals(valid, p.state)
        receive(0x8106, "00 01 02 33")
        assertNull(p.state.case)
        assertNull(p.state.left)
        assertEquals(Cell(51, false), p.state.right)
        receive(0x0204, "01 03 01 00 02 FF 03 7F")
        assertEquals(BudsState(), p.state)
    }

    @Test fun readsAreRequiredBeforeHardwareWrites() {
        for (action in listOf("noise", "game", "dual", "eq", "touch:0", "find", "ota")) {
            assertNull(p.write(action, 1))
        }
        setup()
        assertFalse(p.state.canFind)
        assertNull(p.write("find", 1))
        receive(0x8103, "00 10 A0 06")
        assertTrue(p.state.canFind)
        assertArrayEquals(hex("01"), p.write("find", 1)!!.body())
        assertArrayEquals(hex("00"), p.write("find", 0)!!.body())
        assertNull(p.write("find", 2))
        assertNull(p.saveEq(Protocol.newEq))
        assertNull(p.write("noise", 1))
        assertNull(p.write("game", 1))
        assertNull(p.write("dual", 1))
        assertNull(p.write("eq", 1))
        assertNull(p.write("touch:0", 1))
    }

    @Test fun productIdentityAndChimeCapabilityAreBothRequiredInEitherOrder() {
        receive(0x8103, "00 10 A0 06")
        assertFalse(p.state.canFind)
        assertNull(p.write("find", 1))
        setup()
        assertTrue(p.state.canFind)
        assertArrayEquals(hex("01"), p.write("find", 1)!!.body())
    }

    @Test fun proPlusNoiseMasksAreNotGenericBudsMasks() {
        setup()
        receive(0x810C, "00 01 01 02 00")
        assertEquals(0, p.state.noise)
        val anc = p.write("noise", 1)!!
        assertEquals(0x0404, anc.cmd())
        assertArrayEquals(hex("01 01 01"), anc.body())
        assertArrayEquals(hex("01 01 02"), p.write("noise", 0)!!.body())
        assertArrayEquals(hex("01 01 04"), p.write("noise", 2)!!.body())
        assertNull(p.write("noise", 3))
        receive(0x8404, "00", anc.seq())
        assertEquals(0, p.state.noise)
        receive(0x0204, "03 01 01 01", 255)
        assertEquals(1, p.state.noise)
        receive(0x0204, "03 02 01 05")
        assertEquals(1, p.state.noise)
        val hold = p.state.touches.single()
        assertEquals(5, hold.function)
        assertArrayEquals(hex("02 01 07"), p.write("touch:${hold.index}", 7)!!.body())
        assertNull(p.write("touch:${hold.index}", 0))
        receive(0x810C, "00 01 01 04")
        assertEquals(2, p.state.noise)
        receive(0x810C, "00 01 01 08")
        assertEquals(2, p.state.noise)
    }

    @Test fun refusalAcknowledgementsAreMatchedToSequenceAndCommand() {
        setup()
        receive(0x810C, "00 01 01 04")
        val seq = p.write("noise", 1)!!.seq()
        receive(0x8406, "02", seq)
        receive(0x8404, "0E", seq + 1)
        assertNull(p.error)
        receive(0x8404, "0E", seq)
        assertNotNull(p.error)
        assertEquals(2, p.state.noise)
        p.refresh()
        assertNull(p.error)
    }

    @Test fun featureSwitchesOnlyDisplayReportedBooleanValues() {
        setup()
        receive(0x810D, "00 03 06 FF 11 02 1B 01")
        assertNull(p.state.game)
        assertNull(p.state.dual)
        receive(0x810D, "00 03 05 00 06 00 11 01")
        assertEquals(false, p.state.game)
        assertEquals(true, p.state.dual)
        assertArrayEquals(hex("06 01"), p.write("game", 1)!!.body())
        assertArrayEquals(hex("11 00"), p.write("dual", 0)!!.body())
        assertEquals(false, p.state.game)
        receive(0x0204, "05 01")
        assertEquals(true, p.state.game)
        receive(0x0503, "02 06 00 11 00 FF")
        assertEquals(false, p.state.game)
        assertEquals(false, p.state.dual)
        assertEquals(listOf(0x010D, 0x0112), p.readback("dual").map { it.cmd() })
    }

    @Test fun subscribeOnceAndOnlyToRelevantOfferedEvents() {
        setup()
        val batch = receive(0x8200, "00 05 01 02 03 05 06").single()
        assertEquals(0x0205, batch.cmd())
        assertArrayEquals(hex("04 01 03 05 06"), batch.body())
        assertTrue(receive(0x8200, "00 01 01").isEmpty())
        val legacy = Protocol()
        legacy.feed(frame(0x8200, hex("00 03 02 01 03")))
        val commands = legacy.feed(frame(0x8100, hex("00 02")))
        assertEquals(listOf(0x0201, 0x0201), commands.map { it.cmd() })
    }

    @Test fun touchWritePreservesUneditedRowsAndRejectsUnlistedFunctions() {
        setup()
        val rows = "03 01 01 01 00 01 06 06 1C 02 01 03 05"
        receive(0x8108, "00 $rows")
        assertEquals(listOf(0, 2), p.state.touches.map { it.index })
        assertNull(p.write("touch:0", 3))
        assertNull(p.write("touch:1", 0))
        assertNull(p.write("touch:2", 1))
        val write = p.write("touch:2", 6)!!
        assertEquals(0x0401, write.cmd())
        assertArrayEquals(hex(rows.dropLast(2) + "06"), write.body())
        assertEquals(5, p.state.touches.last().function)
        assertNull(p.write("touch:0", 1))
        receive(0x8108, "00 01 01")
        assertEquals(2, p.state.touches.size)
        assertNull(p.write("touch:0", 1))
        receive(0x8108, "00 " + rows.dropLast(2) + "06")
        assertArrayEquals(hex("03 01 01 01 01 01 06 06 1C 02 01 03 06"), p.write("touch:0", 1)!!.body())
    }

    @Test fun equalizerReadWriteAndOptionalCustomBands() {
        setup()
        receive(0x810F, "00 00")
        assertArrayEquals(hex("01"), p.write("eq", 1)!!.body())
        assertNull(p.write("eq", 3))
        receive(0x0504, "02")
        assertEquals(2, p.state.eq)
        receive(0x8122, "00 00")
        assertEquals(emptyList<CustomEq>(), p.state.custom)
        assertNull(p.saveEq(Protocol.newEq.copy(gains = List(6) { 7 })))
        assertNull(p.saveEq(Protocol.newEq.copy(name = "🐚".repeat(6))))
        val create = p.saveEq(Protocol.newEq.copy(name = "A"))!!
        assertEquals(0x0418, create.cmd())
        assertArrayEquals(hex("01 FA 06 00 01 41 06 3E0000 FA0000 E80300 A00F00 401F00 803E00"), create.body())
        receive(0x8122, "00 01 01 FB 05 04 01 42 02 3E00FF FA0002")
        val preset = p.state.custom!!.single()
        assertEquals(CustomEq(4, "B", listOf(62, 250), listOf(-1, 2), -5, 5, true), preset)
        assertArrayEquals(hex("02 FB 05 04 01 42 02 3E00FF FA0002"), p.saveEq(preset)!!.body())
        assertNull(p.saveEq(preset.copy(frequencies = listOf(125, 250))))
        assertNull(p.saveEq(preset.copy(gains = listOf(0, -6), min = -6)))
        assertNull(p.saveEq(preset.copy(id = 5)))
        receive(0x8122, "00 01 01 FB 05 04 01 42 02 3E00FF")
        assertEquals(preset, p.state.custom!!.single())
    }

    @Test fun presentOnlyConnectedHostNamesAndNoMacAddresses() {
        setup()
        receive(0x8112, "00 02 001122334455 05 02 03 02 5043 5566778899aa 06 00 00 03 4F6C64")
        assertEquals(listOf("PC"), p.state.devices)
        receive(0x8112, "00 01 001122334455 05 02 03 02")
        assertEquals(listOf("PC"), p.state.devices)
        receive(0x0204, "06 00")
        assertTrue(p.state.devices.isEmpty())
    }

    @Test fun firmwareAndProductAreAssembledFromReportedParts() {
        receive(0x8103, "00 10 A0 06")
        assertEquals("06A010", p.state.product)
        p.feed(frame(0x8105, hex("00 04") + "1,2,138,2,2,138,3,1,01,3,2,105".encodeToByteArray()))
        assertEquals("138.138.105", p.state.firmware)
    }

    @Test fun wrongProductOnAPairedSocketLocksHardwareUntilReconnected() {
        setup()
        receive(0x810C, "00 01 01 04")
        receive(0x8103, "00 50 A8 06")
        receive(0x810C, "00 01 01 02")
        receive(0x8106, "00 01 01 4B")
        assertEquals("06A850", p.state.product)
        assertEquals(Cell(75, false), p.state.left)
        assertNull(p.state.noise)
        assertNull(p.write("noise", 1))
        assertNull(p.write("find", 1))
        assertEquals(0x0106, p.refresh().single().cmd())
        assertNotNull(p.error)
    }

    @Test fun slicedFrameRequiresACorrectSliceSequence() {
        val first = hex("AA 06 01 00 00 06 81 F0")
        val end = hex("AA 09 03 00 01 04 00 00 01 02 5A")
        p.feed(first + end.copyOf().apply { this[4] = 2 })
        assertEquals(0, p.frames)
        p.feed(first)
        p.feed(end)
        assertEquals(Cell(90, false), p.state.right)
    }

    @Test fun longFramesAndRecoveryFromInvalidLengths() {
        setup()
        val names = hex("00 01 001122334455 7B 02 00 78") + ByteArray(120) { 65 }
        val valid = frame(0x8112, names)
        val data = hex("DE AD AA 00 AA FF FF FF 00 00 AA 07 00 00 06 81 F0 04 00") + valid
        data.forEach { p.feed(byteArrayOf(it)) }
        assertEquals("A".repeat(64), p.state.devices.single())
    }

    @Test fun invalidPayloadsAreBoundedAndCannotTriggerSettingsWrites() {
        val r = Random(4)
        val codes = listOf(0x8103, 0x8105, 0x8106, 0x8108, 0x810C, 0x810D, 0x810F, 0x8112,
            0x8122, 0x0204, 0x0503, 0x0504, 0x0506, 0x8200)
        setup()
        repeat(3000) {
            val payload = byteArrayOf(0, r.nextInt(0, 8).toByte()) + r.nextBytes(r.nextInt(128))
            val output = p.feed(frame(codes.random(r), payload))
            assertTrue(output.all { it.cmd() == 0x0205 })
        }
    }

    @Test fun wrappedSequenceCannotSubstituteForFreshActivation() {
        setup()
        val first = p.readback("custom")
        receive(0x810F,"00 04",first.single { it.cmd()==0x010F }.seq())
        repeat(189) { p.readback("noise") }
        val later = p.readback("custom")
        assertEquals(first.first().seq(),later.first().seq())
        receive(0x8122,"00 01 01 FA 06 04 01 42 02 3E00FF FA0002",later.last().seq())
        assertFalse(p.receivedReadback("custom",later))
        receive(0x810F,"00 04",later.first().seq())
        assertTrue(p.receivedReadback("custom",later))
    }

    @Test fun selectingAnExistingSlotPreservesItsExactFirmwareName() {
        setup()
        receive(0x8122,"00 01 01 FA 06 04 03 204220 02 3E00FF FA0002")
        val slot = requireNotNull(p.state.custom).single()
        assertArrayEquals(hex("02 FA 06 04 03 204220 02 3E00FF FA0002"),p.saveEq(slot)!!.body())
        assertTrue(EqShape.confirmed(slot,slot))
    }

    @Test fun customConfirmationCannotBorrowAnEarlierListOrLaterPush() {
        setup()
        receive(0x8122,"00 00")
        val row="01 01 FA 06 04 01 42 02 3E00FF FA0002"
        val first=p.readback("custom")
        receive(0x0506,row)
        receive(0x8122,"00",first.single {it.cmd()==0x0122}.seq())
        assertFalse(p.receivedReadback("custom",first))
        val check=p.readback("custom")
        receive(0x810F,"00 00",check.single {it.cmd()==0x010F}.seq())
        receive(0x8122,"00 00",check.single {it.cmd()==0x0122}.seq())
        assertTrue(p.receivedReadback("custom",check))
        receive(0x0506,row)
        assertFalse(p.receivedReadback("custom",check))
        val last=p.readback("custom")
        receive(0x810F,"00 04",last.single {it.cmd()==0x010F}.seq())
        receive(0x8122,"00 $row",last.single {it.cmd()==0x0122}.seq())
        assertTrue(p.receivedReadback("custom",last))
    }

    @Test fun savedNamesAreUniqueAndInvalidSlotDataDoesNotReplaceTheList() {
        setup()
        receive(0x8122,"00 01 01 FA 06 04 01 42 02 3E00FF FA0002")
        assertNull(p.saveEq(Protocol.newEq.copy(name=" b ")))
        val before=p.state.custom
        receive(0x8122,"00 02 01 FA 06 04 01 42 01 3E00FF 01 FA 06 05 01 43 01 3E00FF")
        assertEquals(before,p.state.custom)
    }

    @Test fun idFromWriteAndReportedLimitsMustAgreeWithTheReadback() {
        setup()
        receive(0x8122,"00 00")
        val preset=Protocol.newEq.copy(name="A")
        val sent=p.saveEq(preset)!!
        receive(0x8418,"00 05",sent.seq())
        val row="01 FA 06 04 01 41 06 3E0000 FA0000 E80300 A00F00 401F00 803E00"
        receive(0x8122,"00 01 $row")
        assertFalse(p.assignedSlotMatches(preset))
        receive(0x8122,"00 01 "+row.replace("06 04","06 05"))
        assertTrue(p.assignedSlotMatches(preset))
        assertFalse(Command("custom",0,preset.copy(max=4)).matches(p.state))
    }

    @Test fun freshLinkReturnsTheSavedCinemaAndRestoredDetail() {
        setup()
        receive(0x810F,"00 09")
        receive(0x8122,"000300fa0607054d79204551063e00fafa00fae803faa00ffa401ffa803efa00fa06080643696e656d61063e0003fa0001e803ffa00f02401f01803e0201fa0609054d79204551063e00fffa0000e80300a00f02401f03803e02")
        val saved=requireNotNull(p.state.custom)
        assertEquals(listOf(7,8,9),saved.map { it.id })
        assertEquals("Flat -6 dB · #7",saved[0].shortTitle())
        assertEquals("Cinema · #8",saved[1].shortTitle())
        assertEquals("Detail · #9",saved.single { it.selected }.shortTitle())
        assertEquals(EqShape.ideas.getValue("Cinema"),saved[1].gains)
        assertEquals(EqShape.ideas.getValue("Detail"),saved[2].gains)
        assertEquals(saved[2].id,p.state.eq)
    }

    @Test fun cinemaCreateMatchesTheHardwareCheck() {
        setup()
        receive(0x8122,"00 00")
        val preset=EqShape.start(Protocol.newEq,"Cinema").copy(name="Cinema")
        val cmd=p.saveEq(preset)!!
        assertEquals(0x0418,cmd.cmd())
        assertArrayEquals(hex("01 FA 06 00 06 43696E656D61 06 3E0003 FA0001 E803FF A00F02 401F01 803E02"),cmd.body())
    }

    @Test fun actualProPlusSavesUseSlotsSevenThroughNineAndMayShareTheDefaultName() {
        setup()
        receive(0x810F,"00 09")
        receive(0x8122,"000300fa0607054d79204551063e00fafa00fae803faa00ffa401ffa803efa00fa0608054d79204551063e0004fa0002e80300a00fff401f00803e0101fa0609054d79204551063e00fffa0000e80300a00f02401f03803e02")
        assertEquals(9,p.state.eq)
        val slots=requireNotNull(p.state.custom)
        assertEquals(listOf(7,8,9),slots.map { it.id })
        assertEquals(listOf(-6,-6,-6,-6,-6,-6),slots[0].gains)
        assertEquals(EqShape.ideas.getValue("Bass"),slots[1].gains)
        assertEquals(EqShape.ideas.getValue("Detail"),slots.single { it.selected }.gains)
        assertEquals(listOf("My EQ","My EQ","My EQ"),slots.map { it.name })
        assertNull(p.saveEq(Protocol.newEq.copy(name="Fourth")))
        for (eq in slots) {
            assertEquals(eq.copy(selected=false),EqShape.decode(EqShape.encode(eq)))
            assertNull(EqShape.invalidName("My EQ",slots,eq.id))
            val use=p.saveEq(eq)!!
            assertEquals(2,use.body()[0].toInt())
            assertEquals(eq.id,use.body()[3].toInt())
            receive(0x8418,"00 0"+eq.id,use.seq())
            assertTrue(p.assignedSlotMatches(eq))
            assertNull(p.write("eq",eq.id))
        }
        val cinema=slots[1].copy(name="Cinema",gains=EqShape.ideas.getValue("Cinema"))
        assertArrayEquals(hex("02 FA 06 08 06 43696E656D61 06 3E0003 FA0001 E803FF A00F02 401F01 803E02"),p.saveEq(cinema)!!.body())
        receive(0x810F,"00 0A")
        assertEquals(9,p.state.eq)
    }

    @Test fun listFlagCannotProveActivationIfTheCurrentEqDisagrees() {
        val slot = Protocol.newEq.copy(id=8,name="Cinema",selected=true)
        val select = Command("custom",0,slot,original=slot)
        assertFalse(select.matches(BudsState(eq=1,custom=listOf(slot))))
        assertFalse(select.matches(BudsState(eq=null,custom=listOf(slot))))
        assertTrue(select.matches(BudsState(eq=8,custom=listOf(slot))))
    }

    @Test fun writingNewBandsDoesNotProveTheyBecameActive() {
        val requested = Protocol.newEq.copy(name="Cinema")
        val slot = requested.copy(id=8,selected=false)
        assertFalse(Command("custom",0,requested).matches(BudsState(eq=8,custom=listOf(slot))))
    }

    @Test fun matchingListAloneCannotConfirmTheCurrentEq() {
        setup()
        receive(0x810F,"00 08")
        val requests = p.readback("custom")
        receive(0x8122,"00 01 01 FA 06 08 01 42 02 3E00FF FA0002",requests.single { it.cmd()==0x0122 }.seq())
        assertFalse(p.receivedReadback("custom",requests))
        receive(0x810F,"00 08",requests.single { it.cmd()==0x010F }.seq())
        assertTrue(p.receivedReadback("custom",requests))
        receive(0x0504,"08")
        assertFalse(p.receivedReadback("custom",requests))
    }
}
