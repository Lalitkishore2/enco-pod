package dev.encopod

import java.io.ByteArrayOutputStream

data class Cell(val level: Int, val charging: Boolean)

data class Touch(
    val index: Int,
    val label: String,
    val function: Int,
    val options: Map<Int, String>
)

data class CustomEq(
    val id: Int,
    val name: String,
    val frequencies: List<Int>,
    val gains: List<Int>,
    val min: Int = -6,
    val max: Int = 6,
    val selected: Boolean = false
)

/** Unknown and unsupported controls stay null until this connection supplies their values. */
data class BudsState(
    val left: Cell? = null,
    val right: Cell? = null,
    val case: Cell? = null,
    val noise: Int? = null,
    val game: Boolean? = null,
    val dual: Boolean? = null,
    val eq: Int? = null,
    val canFind: Boolean = false,
    val firmware: String? = null,
    val product: String? = null,
    val touches: List<Touch> = emptyList(),
    val devices: List<String> = emptyList(),
    val custom: List<CustomEq>? = null
)

/**
 * One instance per secure RFCOMM link to a paired OPPO Enco Buds3 Pro+.
 * The transport serializes the returned frames. All device values come from replies or pushes.
 * See protocol/README.md for the model-specific mapping and verification boundary.
 */
class Protocol {
    companion object {
        const val UUID = "0000079a-d102-11e1-9b23-00025b00a5a5"
        internal const val PRODUCT_ID = "06A010"
        // Firmware 110.110.100 reported IDs 7, 8 and 9 together. Other firmware
        // uses lower IDs. Only a freshly listed slot can be written.
        val customIds = 3..9
        val eqNames = mapOf(0 to "Original Sound", 1 to "Bass Boost", 2 to "Clear Vocals")
        val newEq = CustomEq(0, "My EQ", listOf(62, 250, 1000, 4000, 8000, 16000), List(6) { 0 })

        // This model puts ANC in bit 0 and Off in bit 1. Other Enco models differ.
        private val noiseMasks = listOf(2, 1, 4)
        private val functions = mapOf(
            0 to "Off", 1 to "Play / pause", 3 to "Voice assistant", 5 to "Previous track",
            6 to "Next track", 11 to "Volume up", 12 to "Volume down", 17 to "Game mode"
        )
        private val gestures = mapOf(
            1 to ("Single tap" to listOf(0, 1)),
            2 to ("Double tap" to listOf(0, 1, 3, 5, 6, 17)),
            3 to ("Triple tap" to listOf(0, 3, 5, 6, 17)),
            6 to ("Long hold" to listOf(0, 11, 12))
        )
        private const val HOLD = 100
        private val cycles = mapOf(
            5 to "ANC / Transparency", 3 to "ANC / Off", 6 to "Off / Transparency",
            7 to "All three modes", 1 to "ANC only", 2 to "Off only", 4 to "Transparency only"
        )
    }

    @Volatile var state = BudsState()
        private set
    @Volatile var frames = 0
        private set
    @Volatile var error: String? = null
        private set

    private val stream = FrameStream()
    private var sequence = 0
    private var capabilities = emptyList<Int>()
    private var events = emptyList<Int>()
    private var subscribed = false
    private var profileConflict = false
    // The Pro+ can send battery and host events before answering any query.
    // A notification alone does not prove this socket accepts commands.
    internal val ready get() = capabilities.isNotEmpty() || profileConflict
    internal var lastReply = 0
        private set
    private var batterySnapshot = 0
    private var table = emptyList<Int>()
    private var awaitingTable = false
    private var cycle: Int? = null
    private var customSequence: Int? = null
    private var assignedSlot: Int? = null
    private val sent = mutableMapOf<Int, Int>()
    private val readings = mutableMapOf<String, Int>()
    private val replies = mutableMapOf<String, Int>()
    /** The frame that supplied each setting. A battery push cannot confirm an EQ or ANC edit. */
    @Synchronized fun readingFrames(): Map<String,Int> = readings.toMap()

    private fun has(bit: Int) = ((capabilities.getOrNull(bit / 8) ?: 0) and (1 shl (bit % 8))) != 0

    // No public "send opcode" route. Requests for this model are small, single-frame messages.
    private fun packet(cmd: Int, vararg body: Int): ByteArray {
        require(body.size <= 120)
        sequence = sequence % 191 + 1
        replies.entries.removeAll { it.value == sequence }
        sent[sequence] = cmd
        return byteArrayOf(
            0xAA.toByte(), (7 + body.size).toByte(), 0, 0, cmd.toByte(), (cmd shr 8).toByte(),
            sequence.toByte(), body.size.toByte(), 0
        ) + ByteArray(body.size) { body[it].toByte() }
    }

    @Synchronized
    fun start() = listOf(packet(0x0100), packet(0x0103), packet(0x0106), packet(0x0200))

    private fun features() = packet(0x010D, 5, 5, 11, 17, 6, 27)

    private fun controls(brief: Boolean = false) = buildList {
        if (profileConflict) return@buildList
        if (has(8)) add(packet(0x010C, 1, 1))
        if (has(7)) add(features())
        if (has(10)) add(packet(0x010F))
        if (brief) {
            if (!state.custom.isNullOrEmpty()) add(packet(0x0122))
            return@buildList
        }
        if (has(3)) add(packet(0x0108))
        if (has(8)) add(packet(0x010C, 2, 1))
        if (has(0)) add(packet(0x0105))
        if (has(29)) add(packet(0x0112))
        if (has(34)) add(packet(0x0122))
    }

    @Synchronized
    fun refresh(manual: Boolean = true): List<ByteArray> {
        if (profileConflict) return listOf(packet(0x0106))
        if (manual) error = null
        return if (capabilities.isEmpty()) start() else listOf(packet(0x0106)) + controls()
    }

    @Synchronized
    internal fun pollControls() = controls(brief = true)

    @Synchronized
    fun readback(action: String): List<ByteArray> = buildList {
        replies.remove(action)
        if (profileConflict) return@buildList
        when (action.substringBefore(':')) {
            "noise" -> if (has(8)) add(packet(0x010C, 1, 1))
            "game", "dual" -> {
                if (has(7)) add(features())
                if (action == "dual" && has(29)) add(packet(0x0112))
            }
            "touch" -> if (action == "touch:$HOLD") {
                if (has(8)) add(packet(0x010C, 2, 1))
            } else if (has(3)) add(packet(0x0108))
            "eq", "custom" -> {
                replies.remove("eq")
                replies.remove("custom")
                if (has(10)) add(packet(0x010F))
                if (has(34)) add(packet(0x0122))
            }
        }
    }

    /** A push or an earlier refresh can update the UI, but cannot confirm a later edit. */
    @Synchronized
    internal fun receivedReadback(action: String, requests: List<ByteArray>): Boolean {
        fun fresh(key: String, query: Int? = null) = requests.any {
            (it[6].toInt() and 255) == replies[key] && (query == null ||
                ((it[4].toInt() and 255) or ((it[5].toInt() and 255) shl 8)) == query)
        }
        return if (action == "custom") fresh("custom",0x0122) && fresh("eq",0x010F)
            else fresh(action)
    }

    @Synchronized
    fun write(action: String, value: Int): ByteArray? {
        if (profileConflict) return null
        error = null
        return when {
            action == "noise" && state.noise != null && value in noiseMasks.indices ->
                packet(0x0404, 1, 1, noiseMasks[value])
            action == "game" && state.game != null && value in 0..1 -> packet(0x0403, 6, value)
            action == "dual" && state.dual != null && value in 0..1 -> packet(0x0403, 17, value)
            action == "eq" && state.eq != null && value in eqNames -> packet(0x0406, value)
            action == "find" && state.canFind && value in 0..1 -> packet(0x0400, value)
            action.startsWith("touch:") -> {
                val index = action.substringAfter(':').toIntOrNull() ?: return null
                val row = state.touches.find { it.index == index } ?: return null
                if (value !in row.options) return null
                if (index == HOLD) return packet(0x0404, 2, 1, value)
                // The entire table must round-trip, including opaque call assignments.
                // A second edit before the readback could undo the first.
                if (awaitingTable) return null
                val body = table.toIntArray()
                body[1 + 4 * index + 3] = value
                awaitingTable = true
                packet(0x0401, *body)
            }
            else -> null
        }
    }

    @Synchronized
    fun saveEq(preset: CustomEq): ByteArray? {
        if (profileConflict) return null
        error = null
        val existing = state.custom ?: return null
        val template = if (preset.id == 0) {
            if (existing.size >= 3) return null
            newEq
        } else existing.singleOrNull { it.id == preset.id } ?: return null
        val name = (if (preset.id!=0 && preset.name==template.name) preset.name else preset.name.trim()).encodeToByteArray()
        if (EqShape.invalidName(preset.name,existing,preset.id) != null) return null
        if (preset.min != template.min || preset.max != template.max ||
            preset.frequencies != template.frequencies || preset.gains.size != template.frequencies.size ||
            preset.gains.any { it !in template.min..template.max }) return null
        val body = mutableListOf(if (preset.id == 0) 1 else 2, template.min, template.max, preset.id, name.size)
        name.forEach { body.add(it.toInt()) }
        body.add(template.frequencies.size)
        template.frequencies.forEachIndexed { i, hz -> body.addAll(listOf(hz, hz shr 8, preset.gains[i])) }
        assignedSlot = null
        return packet(0x0418, *body.toIntArray()).also { customSequence = sequence }
    }

    @Synchronized internal fun assignedSlotMatches(request: CustomEq): Boolean {
        val assigned = assignedSlot ?: return true // Some versions acknowledge with status only.
        return state.custom.orEmpty().any {
            it.id == assigned && EqShape.confirmed(request,it)
        }
    }

    /** Supply arbitrary RFCOMM chunks. Queue any returned setup frames on the same link. */
    @Synchronized
    fun feed(data: ByteArray, size: Int = data.size): List<ByteArray> = buildList {
        require(size in 0..data.size)
        stream.consume(data, size) { cmd, seq, body ->
            if (body.isEmpty()) return@consume
            if (profileConflict && cmd != 0x8106 && cmd != 0x8105) return@consume
            if (cmd !in 0x8100..0x81FF && cmd !in 0x8400..0x84FF &&
                cmd !in listOf(0x0204, 0x0503, 0x0504, 0x0506, 0x8200, 0x8201, 0x8205)) return@consume
            frames++
            val args = body.drop(1)
            val head = body.first()
            when {
                cmd == 0x0204 -> when (head) {
                    1 -> battery(args, false)
                    3 -> noise(args)
                    5 -> if (args.size == 1 && state.game != null && args.first() in 0..1) {
                        readings["game"] = frames
                        state = state.copy(game = args.first() == 1)
                    }
                    6 -> devices(args)
                }
                cmd == 0x0503 -> switches(body, true)
                cmd == 0x0504 && state.eq != null -> equalizer(body)
                cmd == 0x0506 && state.custom != null -> custom(body)
                cmd in 0x8400..0x84FF -> {
                    if (sent[seq] == (cmd and 0x7FFF)) {
                        sent.remove(seq)
                        if (cmd == 0x8418 && seq == customSequence && head == 0 && args.isNotEmpty()) {
                            assignedSlot = args.singleOrNull()?.takeIf { it in customIds } ?: -1
                        }
                        if (head != 0) error = when (head) {
                            14 -> "Put an earbud in your ear and try again."
                            1 -> "The earbuds may not support this setting. Checking again."
                            else -> "The earbuds declined the change (code $head)."
                        }
                    }
                }
                head == 0 -> when (cmd) {
                    0x8100 -> if (capabilities.isEmpty() && args.size in 1..32) {
                        capabilities = args
                        // A loud chime requires both a known product and the capability.
                        state = state.copy(canFind = has(5) && state.product == PRODUCT_ID)
                        addAll(subscription())
                        addAll(controls())
                    }
                    0x8103 -> if (args.size >= 3) {
                        val id = args.take(3).reversed().joinToString("") { it.toString(16).padStart(2, '0') }.uppercase()
                        // Some Enco models skip this response, so the transport also checks
                        // the exact paired model name. Never override an explicit mismatch.
                        if (id != PRODUCT_ID) {
                            profileConflict = true
                            error = "Product $id is outside the Enco Buds3 Pro+ profile. Battery only."
                            state = BudsState(state.left, state.right, state.case, product = id, firmware = state.firmware)
                        } else state = state.copy(product = id, canFind = has(5))
                    }
                    0x8200 -> if (args.size >= 2 && args[0] == args.size - 1) {
                        events = args.drop(1).filter { it in listOf(1, 3, 5, 6) }.distinct()
                        addAll(subscription())
                    }
                    0x8105 -> firmware(args)
                    0x8106 -> battery(args, true)
                    0x8108 -> gestures(args)
                    0x810C -> noise(args)
                    0x810D -> switches(args, false)
                    0x810F -> equalizer(args)
                    0x8112 -> devices(args)
                    0x8122 -> custom(args)
                }
            }
            // When a newer push supplies the current value, it must not inherit
            // the sequence number of a reply carrying a different value.
            readings.forEach { (key, frame) -> if (frame == frames) replies.remove(key) }
            if (head == 0 && cmd in 0x8100..0x81FF && sent[seq] == (cmd and 0x7FFF)) {
                sent.remove(seq)
                if ((cmd == 0x8100 && ready) || batterySnapshot == frames) lastReply = frames
                readings.forEach { (key, frame) ->
                    if (frame == frames) {
                        replies[key] = seq
                        lastReply = frames
                    }
                }
            }
        }
    }

    private fun subscription(): List<ByteArray> {
        if (subscribed || capabilities.isEmpty() || events.isEmpty()) return emptyList()
        subscribed = true
        return if (has(22)) listOf(packet(0x0205, events.size, *events.toIntArray()))
            else events.map { packet(0x0201, it) }
    }

    private fun battery(body: List<Int>, snapshot: Boolean) {
        val count = body.firstOrNull() ?: return
        if (count !in 1..3 || body.size != 1 + count * 2) return
        val updates = mutableMapOf<Int, Cell?>()
        for (i in 0 until count) {
            val part = body[1 + 2 * i]
            val raw = body[2 + 2 * i]
            if (part !in 1..3 || part in updates) return
            val level = raw and 127
            updates[part] = if (level in 1..100) Cell(level, raw >= 128) else null
        }
        fun cell(part: Int, old: Cell?) = if (snapshot || part in updates) updates[part] else old
        if (snapshot) batterySnapshot = frames
        state = state.copy(left = cell(1, state.left), right = cell(2, state.right), case = cell(3, state.case))
    }

    private fun switches(data: List<Int>, push: Boolean) {
        val count = data.firstOrNull() ?: return
        if (!has(7) || count !in 1..64 || data.size < 1 + count * 2) return
        for (i in 0 until count) {
            val value = data[2 + 2 * i]
            if (value !in 0..1) continue
            when (data[1 + 2 * i]) {
                6 -> if (!push || state.game != null) {
                    readings["game"] = frames
                    state = state.copy(game = value == 1)
                }
                17 -> if (!push || state.dual != null) {
                    readings["dual"] = frames
                    state = state.copy(dual = value == 1)
                }
            }
        }
    }

    private fun noise(data: List<Int>) {
        if (!has(8) || data.size !in 3..6 || data[1] != 1 || data.drop(3).any { it != 0 }) return
        val mask = data[2]
        when (data[0]) {
            1 -> if (mask in noiseMasks) {
                readings["noise"] = frames
                state = state.copy(noise = noiseMasks.indexOf(mask))
            }
            2 -> if (mask in cycles) {
                cycle = mask
                readings["touch:" + HOLD] = frames
                rebuildTouches()
            }
        }
    }

    private fun gestures(data: List<Int>) {
        val count = data.firstOrNull() ?: return
        if (!has(3) || count !in 1..29 || data.size != 1 + 4 * count) return
        val rows = data.drop(1).chunked(4)
        if (rows.map { it.take(3) }.distinct().size != count) return
        table = data
        rows.indices.forEach { readings["touch:" + it] = frames }
        awaitingTable = false
        rebuildTouches()
    }

    private fun rebuildTouches() {
        val editable = table.drop(1).chunked(4).mapIndexedNotNull { index, row ->
            val (side, button, act, fn) = row
            val (gesture, ids) = Companion.gestures[act] ?: return@mapIndexedNotNull null
            if (button != 1 || side !in 1..2 || fn !in ids) return@mapIndexedNotNull null
            val ear = if (side == 1) "Left" else "Right"
            Touch(index, "$ear · $gesture", fn, ids.associateWith { functions.getValue(it) })
        }
        val hold = cycle?.let { Touch(HOLD, "Both · Hold to cycle", it, cycles) }
        state = state.copy(touches = if (hold == null) editable else editable + hold)
    }

    private fun firmware(data: List<Int>) {
        if (data.size !in 2..512) return
        val fields = data.drop(1).text().split(',')
        if (fields.size != 3 * data[0]) return
        val versions = fields.chunked(3).filter { it[0] in listOf("1", "2", "3") && it[1] == "2" }
            .map { it[2] }.filter { it.length in 1..18 && it.all { c -> c.isLetterOrDigit() || c in ".-_" } }
        if (versions.isNotEmpty()) state = state.copy(firmware = versions.joinToString("."))
    }

    private fun devices(data: List<Int>) {
        val count = data.firstOrNull() ?: return
        if (!has(29) || count > 32) return
        var pos = 1
        val list = mutableListOf<String>()
        repeat(count) {
            // Skip MAC addresses entirely. Names are only exposed for connected devices.
            if (pos + 10 > data.size) return
            val len = data[pos + 6]
            val end = pos + 7 + len
            if (end > data.size || len != 3 + data[pos + 9]) return
            if (data[pos + 7] == 2) {
                val name = data.subList(pos + 10, end).text().filterNot(Char::isISOControl).trim()
                list.add(name.take(64).ifEmpty { "Connected device" })
            }
            pos = end
        }
        if (pos == data.size) state = state.copy(devices = list)
    }

    private fun equalizer(data: List<Int>) {
        val id = data.singleOrNull() ?: return
        if (has(10) && (id in eqNames || id in customIds)) {
            readings["eq"] = frames
            state = state.copy(eq = id)
        }
    }

    private fun custom(data: List<Int>) {
        val count = data.firstOrNull() ?: return
        if (!has(34) || count > 3) return
        val presets = mutableListOf<CustomEq>()
        var pos = 1
        repeat(count) {
            if (pos + 6 > data.size) return
            val selected = data[pos++]
            val min = data[pos++].toByte().toInt()
            val max = data[pos++]
            val id = data[pos++]
            val nameLen = data[pos++]
            if (selected !in 0..1 || min !in -6..-1 || max !in 1..6 || id !in customIds ||
                presets.any { it.id == id } || nameLen !in 1..20 || pos + nameLen >= data.size) return
            val name = data.subList(pos, pos + nameLen).text()
            if (name.any(Char::isISOControl) || name.isBlank() || '\uFFFD' in name) return
            pos += nameLen
            val bands = data[pos++]
            if (bands !in 1..10 || pos + 3 * bands > data.size) return
            val frequencies = mutableListOf<Int>()
            val gains = mutableListOf<Int>()
            repeat(bands) {
                val hz = data[pos++] + 256 * data[pos++]
                val gain = data[pos++].toByte().toInt()
                if (hz !in 1..24000 || hz <= (frequencies.lastOrNull() ?: 0) || gain !in min..max) return
                frequencies.add(hz)
                gains.add(gain)
            }
            presets.add(CustomEq(id, name, frequencies, gains, min, max, selected == 1))
        }
        if (pos == data.size && presets.count { it.selected } <= 1) {
            readings["custom"] = frames
            state = state.copy(custom = presets)
        }
    }
}

private fun List<Int>.text() = ByteArray(size) { this[it].toByte() }.decodeToString()

/** Length-delimited stream reader. A transport read can split any field or contain multiple frames. */
internal class FrameStream {
    private val frame = ByteArray(4096)
    private val slices = ByteArrayOutputStream()
    private var expectedSlice = 0
    private var shift = -1
    private var length = 0
    private var received = 0

    fun consume(bytes: ByteArray, count: Int, onFrame: (Int, Int, List<Int>) -> Unit) {
        for (i in 0 until count) {
            val next = bytes[i].toInt() and 255
            when {
                shift < 0 -> if (next == 0xAA) {
                    length = 0
                    received = 0
                    shift = 0
                }
                shift < 21 -> {
                    length = length or ((next and 127) shl shift)
                    shift = when {
                        length > frame.size -> -1
                        next >= 128 && shift == 14 -> -1
                        next >= 128 -> shift + 7
                        length < 4 -> -1
                        else -> 21
                    }
                }
                else -> {
                    frame[received++] = bytes[i]
                    if (received == length) {
                        shift = -1
                        complete(onFrame)
                    }
                }
            }
        }
    }

    private fun complete(onFrame: (Int, Int, List<Int>) -> Unit) {
        if (frame[1].toInt() != 0) return
        when (val kind = frame[0].toInt() and 0xF7) {
            0 -> parse(frame, 2, length, onFrame)
            1, 2, 3 -> {
                if (kind == 1) reset()
                val slice = frame[2].toInt() and 255
                if (slice != expectedSlice || (kind != 1 && expectedSlice == 0) ||
                    slices.size() + length - 3 > frame.size) {
                    reset()
                    return
                }
                slices.write(frame, 3, length - 3)
                expectedSlice++
                if (kind == 3) {
                    parse(slices.toByteArray(), 0, slices.size(), onFrame)
                    reset()
                }
            }
        }
    }

    private fun reset() {
        expectedSlice = 0
        slices.reset()
    }

    private fun parse(bytes: ByteArray, offset: Int, end: Int, onFrame: (Int, Int, List<Int>) -> Unit) {
        if (end < offset + 5) return
        fun byte(i: Int) = bytes[offset + i].toInt() and 255
        val cmd = byte(0) or (byte(1) shl 8)
        val size = byte(3) or (byte(4) shl 8)
        if (size > end - offset - 5) return
        onFrame(cmd, byte(2), List(size) { byte(5 + it) })
    }
}
