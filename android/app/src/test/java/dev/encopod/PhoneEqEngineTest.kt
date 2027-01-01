package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class PhoneEqEngineTest {
    private val request = EqProgram(listOf(4,3,1,0,0,-1,-2,1,1,2), -9f to -4f)
    private val port = FakeEffect()
    private val engine = PhoneEqEngine { port }

    @Test fun compatibilitySamplesActualMilliHertzAndNeverBoostsTheOutput() {
        val gains = listOf(4,3,2,1,0,-1,-2,-3,-4,-5)
        val centres = listOf(20000, 63000, 353553, 2000000, 20000000)
        val levels = compatLevels(gains, centres, shortArrayOf(-700, 900))
        assertEquals(listOf(0, -100, -350, -600, -700), levels)
        assertEquals(List(5) { 0 }, compatLevels(List(10) { 0 }, centres, shortArrayOf(-700, 900)))
        assertEquals(List(5) { -200 }, compatLevels(List(10) { -2 }, centres, shortArrayOf(-700, 900)))
    }

    @Test fun missingBassBandDoesNotPushEveryAvailableLevelToTheDriverFloor() {
        // A three-band driver skips the 31 Hz peak and has only 3 dB of cut available.
        val gains = listOf(6,0,1,0,0,-1,0,0,-2,0)
        val centres = listOf(125_000, 1_000_000, 8_000_000)
        val range = shortArrayOf(-300, 300)
        assertEquals(listOf(0, -200, -300), compatLevels(gains, centres, range))
        assertEquals(listOf(0, 0, 0), compatLevels(listOf(6) + List(9) { 0 }, centres, range))
        // All-negative curves keep the intended absolute cuts.
        assertEquals(listOf(-200, -200, -200), compatLevels(List(10) { -2 }, centres, range))
    }

    @Test fun compatibilityPresetsStayInRangeOnSparseAndDenseDrivers() {
        val layouts = listOf(
            listOf(100_000, 10_000_000),
            listOf(80_000, 1_000_000, 12_000_000),
            listOf(60_000, 230_000, 910_000, 3_600_000, 14_000_000),
            PhoneCurve.frequencies.map { it * 1000 },
            List(32) { 20_000 + 600_000 * it }
        )
        for (centres in layouts) for (floor in listOf(-100, -300, -750, -1500)) {
            val range = shortArrayOf(floor.toShort(), 1500)
            for ((name, gains) in ListeningPolicy.presets) {
                val levels = requireNotNull(compatLevels(gains, centres, range))
                assertEquals(centres.size, levels.size)
                assertTrue("$name on ${centres.size} bands", levels.all { it in floor..0 })
                if (name == "Flat") assertTrue(levels.all { it == 0 })
            }
        }
    }

    @Test fun compatibilityRejectsMalformedDriverLayoutsAndUnsafeRequests() {
        val centres = listOf(60000, 230000, 910000, 3600000, 14000000)
        val range = shortArrayOf(-1500, 1500)
        assertNotNull(compatLevels(request.gains, centres, range))
        for (invalid in listOf(listOf(1), centres.reversed(), centres + centres.last(),
            centres + 100000000, List(33) { 100000 + it }, listOf(0, 60000))) {
            assertNull(compatLevels(request.gains, invalid, range))
        }
        for (invalid in listOf(shortArrayOf(), shortArrayOf(0, 400), shortArrayOf(-900, -200))) {
            assertNull(compatLevels(request.gains, centres, invalid))
        }
        assertNull(compatLevels(listOf(6), centres, range))
        assertNull(compatLevels(List(10) { 9 }, centres, range))
    }

    @Test fun changingCompatibilityReleasesOldDriverBeforeOpeningAnother() {
        val opened = mutableListOf<Pair<String, Int>>()
        val effects = mutableListOf<FakeEffect>()
        fun open(mode: String, id: Int): FakeEffect {
            assertTrue(effects.all { it.closed })
            opened += mode to id
            return FakeEffect().also { effects += it }
        }
        val routes = PlayerEq({ open("standard", it) }) { open("full", it) }
        routes.check(request, 0, true, setOf(17))
        val limited = routes.check(request, 1, true, setOf(17), compat = true)
        assertEquals(listOf("full" to 17, "standard" to 17), opened)
        assertTrue(limited.message.contains("balance", ignoreCase = true))
        val shared = routes.check(request, 2, true, emptySet(), compat = true)
        assertEquals("standard" to 0, opened.last())
        assertTrue(shared.message.contains("Shared"))
        routes.check(request, 3, true, emptySet(), compat = false)
        assertEquals("full" to 0, opened.last())
        routes.close()
        assertTrue(effects.all { it.closed })
    }

    @Test fun playerSessionsReplaceGlobalEqAndFollowABChangesUntilTheLastClose() {
        val active = mutableMapOf<Int, FakeEffect>()
        val routes = PlayerEq { id ->
            assertTrue("Never stack global and per-player EQ", active.none { (key, effect) ->
                effect.enabled && (key == 0 || id == 0)
            })
            FakeEffect().also { active[id] = it }
        }
        routes.check(request, 0, false, emptySet())
        assertTrue(active.getValue(0).enabled)
        val direct = routes.check(request, 1, false, setOf(17, 21))
        assertEquals(2, direct.players)
        assertTrue(active.getValue(0).closed)
        assertEquals(request.gains, active.getValue(17).levels)
        val preview = EqProgram(List(10) { -6 }, 0f to 0f)
        routes.check(preview, 2, true, setOf(21))
        assertTrue(active.getValue(17).closed)
        assertEquals(preview.gains, active.getValue(21).levels)
        val shared = routes.check(preview, 3, false, emptySet())
        assertEquals(0, shared.players)
        assertTrue(active.getValue(21).closed)
        assertTrue(active.getValue(0).enabled)
        routes.close()
        assertTrue(active.values.all { it.closed && !it.enabled })
    }

    @Test fun rejectedPlayerTargetFallsBackAndCanRecoverWithoutEffectStacking() {
        val attempts = mutableListOf<Int>()
        val shared = FakeEffect()
        val routes = PlayerEq { id ->
            attempts.add(id)
            if (id == 0) shared else {
                if (attempts.count { it == id } == 1) error("Unsupported player")
                assertFalse(shared.enabled)
                FakeEffect()
            }
        }
        val first = routes.check(request, 0, false, setOf(17))
        assertEquals(listOf(17, 0), attempts)
        assertEquals(EqCheck.VERIFIED, first.check)
        assertEquals(0, first.players)
        assertTrue(first.message.contains("Shared"))
        routes.check(request, 1500, false, setOf(17))
        assertEquals(listOf(17, 0), attempts)
        assertEquals(1, routes.check(request, 30000, false, setOf(17)).players)
        assertTrue(shared.closed)
        routes.close()
    }

    @Test fun failedPlayerCannotAddGlobalEqOverAWorkingSession() {
        val attempts = mutableListOf<Int>()
        val routes = PlayerEq { id ->
            attempts += id
            FakeEffect().also { it.allow = id == 45 }
        }
        val mixed = routes.check(request, 0, false, setOf(34, 45))
        assertEquals(1, mixed.players)
        assertTrue(mixed.message.contains("1 of 2"))
        assertFalse(attempts.contains(0))
        routes.close()
    }

    @Test fun mixedPlayersReportWhenAnAvailableDriverCannotReproduceTheCurve() {
        val short = FakeEffect().apply { mappedBands = 3; uniformMapping = true }
        val wide = FakeEffect().apply { mappedBands = 10 }
        val shared = FakeEffect().apply { mappedBands = 5; uniformMapping = true }
        val routes = PlayerEq({ id -> when (id) {
            11 -> short
            22 -> wide
            0 -> shared
            else -> error("Unexpected session")
        } }) { error("Expected compatibility mode") }
        val mixed = routes.check(request, 0, false, setOf(11, 22), compat = true)
        assertEquals(2, mixed.players)
        assertTrue(mixed.message.contains("same level"))
        assertFalse(shared.enabled)
        val capable = routes.check(request, 1, false, setOf(22), compat = true)
        assertTrue(short.closed)
        assertTrue(capable.message.contains("10 bands"))
        assertFalse(capable.message.contains("same level"))
        val fallback = routes.check(request, 2, false, emptySet(), compat = true)
        assertTrue(wide.closed)
        assertTrue(fallback.message.contains("same level"))
        val flat = routes.check(EqProgram(List(10) { 0 }, 0f to 0f), 3, false, emptySet(), compat = true)
        assertFalse(flat.message.contains("same level"))
        routes.close()
        assertTrue(shared.closed)
    }

    @Test fun onlyPositiveAnnouncedSessionsCanBeClosedByTheirOwner() {
        val sessions = PlayerSessions()
        assertFalse(sessions.change("org.player", 0, true))
        assertFalse(sessions.change("", 1, true))
        assertFalse(sessions.change("org.player", -1, true))
        assertTrue(sessions.change("org.player", 7, true))
        assertFalse(sessions.change("org.player", 7, true))
        assertFalse(sessions.change("org.other", 7, true))
        assertFalse(sessions.change("org.other", 7, false))
        assertEquals(setOf(7), sessions.ids)
        assertTrue(sessions.change("org.player", 7, false))
        assertEquals(emptySet<Int>(), sessions.ids)
    }

    @Test fun enabledAloneCannotConfirmStereoOrAnyUnappliedBand() {
        for (fault in listOf("gain", "cutoff", "band", "stage", "trim", "count", "invalid")) {
            port.fault = fault
            assertEquals(fault, EqCheck.MISMATCH, engine.check(request, 0L, force=true))
            assertFalse(port.enabled)
            assertTrue(port.closed)
        }
    }

    @Test fun refusesBypassedBusyAndMonoEnginesWithoutWritingToAnotherOwner() {
        port.control = false
        assertEquals(EqCheck.CONTROL, engine.check(request, 0L))
        assertEquals(0, port.writes)
        port.control = true
        port.channels = 1
        assertEquals(EqCheck.STEREO, engine.check(request, 10L, force=true))
        assertEquals(0, port.writes)
        port.channels = 2
        port.allow = false
        assertEquals(EqCheck.BYPASSED, engine.check(request, 20L, force=true))
    }

    @Test fun aRefusalWaitsForAnExplicitRetryOrAReconnection() {
        var attempts = 0
        val unreliable = PhoneEqEngine { attempts++; if (attempts <= 2) error("Unavailable") else port }
        assertEquals(EqCheck.UNAVAILABLE, unreliable.check(request, 0L))
        assertEquals(EqCheck.UNAVAILABLE, unreliable.check(request, 5000L))
        assertEquals(1, attempts)
        assertEquals(EqCheck.UNAVAILABLE, unreliable.check(request, 6000L, force=true))
        unreliable.close()
        assertEquals(EqCheck.VERIFIED, unreliable.check(request, 7000L))
        assertEquals(3, attempts)
    }

    @Test fun pollsOwnershipButLimitsExpensiveReadsAndWrites() {
        assertEquals(EqCheck.VERIFIED, engine.check(request, 0L))
        assertEquals(2, port.reads)
        assertEquals(10, port.writes)
        assertEquals(EqCheck.VERIFIED, engine.check(request, 1500L))
        assertEquals(2, port.reads)
        assertEquals(EqCheck.VERIFIED, engine.check(request, 3000L, force=true))
        assertEquals(4, port.reads)
        assertEquals(10, port.writes)
        port.fault = "gain"
        assertEquals(EqCheck.MISMATCH, engine.check(request, 34000L))
    }

    @Test fun repairsBandsResetDuringPlaybackAndVerifiesBeforeReportingSuccess() {
        assertEquals(EqCheck.VERIFIED, engine.check(request, 0L))
        port.levels.fill(0)
        assertEquals(EqCheck.VERIFIED, engine.check(request, 30000L))
        assertEquals(request.gains, port.levels)
        assertEquals(20, port.writes)
        port.levels.fill(0)
        port.control = false
        assertEquals(EqCheck.CONTROL, engine.check(request, 60000L))
        assertEquals(20, port.writes)
    }

    @Test fun changingOneBandRetainsIndependentHeadroomAndRechecksBothChannels() {
        assertEquals(EqCheck.VERIFIED, engine.check(request, 0L))
        val change = request.copy(gains=request.gains.toMutableList().apply { this[0] = 6 }, trim=-11f to -6f)
        port.trimLog.clear()
        assertEquals(EqCheck.VERIFIED, engine.check(change, 200L))
        assertEquals(11, port.writes)
        assertEquals(4, port.reads)
        assertTrue(port.trimLog.all { it.first <= -9f && it.second <= -4f })
        engine.close()
        assertTrue(port.closed)
        assertFalse(port.enabled)
    }

    @Test fun controlLossNeverDisablesAnotherOwnerAndOffIsDetected() {
        assertEquals(EqCheck.VERIFIED, engine.check(request, 0L))
        port.enabled = false
        assertEquals(EqCheck.BYPASSED, engine.check(request, 500L))
        assertEquals(EqCheck.VERIFIED, engine.check(request, 1000L, force=true))
        port.control = false
        assertEquals(EqCheck.CONTROL, engine.check(request, 1500L))
        assertTrue(port.enabled)
        assertTrue(port.closed)
    }

    private class FakeEffect : PhoneEffect {
        override var mappedBands: Int? = null
        override var uniformMapping = false
        override var control = true
        override var channels = 2
        override var enabled = false
        var closed = false
        var allow = true
        var fault = ""
        var writes = 0
        var reads = 0
        val trimLog = mutableListOf<Pair<Float,Float>>()
        val levels = MutableList(10) { 0 }
        var trims = 0f to 0f

        override fun trim(value: Pair<Float,Float>) { trimLog += value; trims = value }
        override fun band(index: Int, gain: Int) { levels[index] = gain; writes++ }
        override fun enable(on: Boolean): Boolean { enabled = on && allow; return enabled == on }
        override fun close() { closed = true }
        override fun read(channel: Int): EqChannel {
            reads++
            val error = if (channel == 1) fault else ""
            val bands = levels.mapIndexed { index, db ->
                val bad = if (index == 8) error else ""
                EqReading(bad != "band", ListeningPolicy.edges[index].toFloat() + if (bad == "cutoff") 400 else 0,
                    when (bad) { "gain" -> db + 1f; "invalid" -> Float.NaN; else -> db.toFloat() })
            }
            return EqChannel(error != "stage", if (error == "count") bands.dropLast(1) else bands,
                if (channel == 0) trims.first else if (error == "trim") 0f else trims.second)
        }
    }
}
