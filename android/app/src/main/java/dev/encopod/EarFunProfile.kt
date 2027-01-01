package dev.encopod

import java.io.IOException

// PairFree 67877f47, docs/earfun/PROTOCOL.md and data/earfun/{devices,commands}.json.
// TW600 needs no GAIA opening. Other Qualcomm models have a different startup sequence.
private enum class EarFunModel(val advertisedName: String, val headphones: Boolean = false) {
    PRO_4("earfun air pro 4"),
    PRO_4I("earfun air pro 4i"),
    AIR_2_NC("earfun air 2 nc"),
    AIR_LIFE("earfun air life"),
    OPEN_JUMP("earfun openjump"),
    CLIP("earfun clip"),
    CLIP_2("earfun clip 2"),
    WAVE_LIFE("earfun wave life", true),
    TUNE_PRO("earfun tune pro", true),
    WAVE_PRO_2("earfun wave pro 2", true)
}

internal fun earFunProfile(name: String): HardwareProfile? {
    val model = EarFunModel.entries.singleOrNull { it.advertisedName == name } ?: return null
    return HardwareProfile("EarFun", serialPort) { EarFunLink(this, model).exchange() }
}

private class EarFunLink(private val wire: BudWire, private val model: EarFunModel) {
    private val gaia = model == EarFunModel.PRO_4
    private var sent = false

    fun exchange() {
        // The serial service is shared by many products. Before changing anything require
        // both a live battery response of the right shape and the exact setting we last saw.
        if ((wire.readBattery || !wire.reading) && !battery()) return
        if (wire.batteryOnly) return
        if (gaia) airPro4() else earFunSettings()
    }

    private fun battery(): Boolean {
        if (model.headphones) {
            val level = value(0x1014) ?: return false
            if (wire.readBattery) wire.cell("Device", level)
            return level in 1..100
        }
        val left: Int
        val right: Int
        if (gaia) {
            left = value(0x06) ?: return false
            right = value(0x07) ?: return false
        } else {
            val pair = query(0x1014) ?: return false
            if (pair.size != 2) return false
            left = pair.u(0)
            right = pair.u(1)
        }
        if (left !in 1..100 && right !in 1..100) return false
        if (!wire.reading && (left > 100 || right > 100)) return false
        if (wire.readBattery) {
            wire.cell("Left", left.takeIf { it > 0 })
            wire.cell("Right", right.takeIf { it > 0 })
            if (model != EarFunModel.AIR_LIFE)
                wire.cell("Case", value(if (gaia) 0x17 else 0x1018))
        }
        return true
    }

    private fun airPro4() {
        setting(NOISE, 0x15, 0x14, listOf("Off", "ANC", "Ambient"), 0, 1, 2)
        setting(WEAR, 0x4a, 0x49, offOn, 1, 0)
        // Environment adaptive (04) requires a firmware check we cannot make here.
        setting("ANC mode", 0x3b, 0x3a, listOf("Strong", "Balanced", "Ear adaptive", "Wind"), 2, 3, 0, 1)
        setting("Ambient mode", 0x3d, 0x3c, listOf("Default", "Natural"), 0, 1)
        setting("Touch controls", 0x35, 0x34, listOf("Both earbuds", "Left only", "Right only", "Off"), 0, 3, 2, 1)
        setting("Voice prompt volume", 0x39, 0x38, promptLevels, 4, 3, 2, 1, 0)
        // Only the documented stable / aptX combinations exclude the conflicting LDAC mode.
        if (wire.wants(GAME) && value(0x2f) in listOf(0, 1, 3, 0x13))
            setting(GAME, 0x13, 0x12, offOn, 0, 1)
        setting("Auto power-off", 0x48, 0x47, timerOptions, 1, 2, 3, 4, 5, 0xff)
    }

    private fun earFunSettings() {
        when (model) {
            EarFunModel.AIR_2_NC ->
                setting(NOISE, 0x2080, 0x2085, listOf("Off", "ANC", "Ambient", "Wind", "Adaptive"), 1, 4, 2, 3, 5)
            EarFunModel.PRO_4I -> {
                setting(NOISE, 0x2080, 0x2085, listOf("Off", "ANC", "Ambient"), 1, 3, 2)
                setting("ANC mode", 0x2310, 0x2315, listOf("Standard", "Balanced", "Wind", "Adaptive"), 1, 2, 3, 4)
                setting("Ambient mode", 0x2300, 0x2305, listOf("Default", "Natural"), 1, 2)
            }
            EarFunModel.WAVE_LIFE ->
                setting(NOISE, 0x2080, 0x2085, listOf("Off", "ANC 2", "Ambient", "Wind"), 1, 4, 2, 3)
            EarFunModel.TUNE_PRO, EarFunModel.WAVE_PRO_2 ->
                setting(NOISE, 0x2080, 0x2085, listOf("Off", "ANC 1", "ANC 2", "Ambient", "Wind"), 1, 5, 4, 2, 3)
            EarFunModel.CLIP, EarFunModel.CLIP_2 ->
                setting("Bass enhancement", 0x2340, 0x2345, offOn, 1, 2)
            else -> Unit
        }
        val checkLdac = model == EarFunModel.CLIP_2 || model == EarFunModel.PRO_4I
        if (wire.wants(GAME) && (!checkLdac || value(0x2100) == 0))
            setting(GAME, 0x2030, 0x2035, offOn, 1, 2)
        if (model in listOf(EarFunModel.AIR_2_NC, EarFunModel.OPEN_JUMP, EarFunModel.TUNE_PRO, EarFunModel.WAVE_PRO_2))
            setting("Spatial audio", 0x2190, 0x2195, offOn, 1, 2)
        if (model == EarFunModel.AIR_2_NC)
            setting("Voice prompt volume", 0x2120, 0x2125, promptLevels.drop(2), 3, 4, 5)
        else if (model != EarFunModel.AIR_LIFE)
            setting("Voice prompt volume", 0x2120, 0x2125, promptLevels, 1, 2, 3, 4, 5)
        if (model in listOf(EarFunModel.AIR_2_NC, EarFunModel.AIR_LIFE, EarFunModel.OPEN_JUMP))
            setting("Auto power-off", 0x2130, 0x2135,
                listOf("5 min", "10 min", "30 min", "60 min", "90 min", "120 min", "Never"), 1, 2, 3, 4, 5, 6, 0xff)
        else setting("Auto power-off", 0x2130, 0x2135, timerOptions, 1, 2, 3, 4, 6, 0xff)
    }

    private fun setting(title: String, read: Int, write: Int, labels: List<String>, vararg codes: Int) {
        if (!wire.wants(title)) return
        fun observe(): Int? {
            val current = value(read) ?: return null
            return wire.offer(title, labels, codes.indexOf(current))
        }
        val target = observe() ?: return
        send(write, codes[target])
        wire.pause?.invoke(3000)
        observe()
    }

    private fun send(command: Int, vararg data: Int) {
        if (sent) wire.pause?.invoke(50)
        sent = true
        // There are no transaction IDs. A status already waiting on a live socket
        // cannot answer the next query, even if it carries the same command.
        if (wire.pause != null) {
            var pending = 0
            while (wire.input.available() > 0) {
                if (data.isNotEmpty() || ++pending > 8) throw IOException("Unexpected EarFun traffic")
                receive(-1)
            }
        }
        val packet = if (gaia) bytes(0xff, 4, 0, data.size, 0, 10, 3, command, *data)
            else bytes(0xef, command shr 8, command, data.size, *data, data.size + data.sum(), 0xfe)
        wire.send(packet)
    }

    private fun value(command: Int) = query(command)?.takeIf { it.size == 1 }?.u(0)

    private fun query(command: Int): ByteArray? {
        send(command)
        val deadline = System.nanoTime() + 1_000_000_000L
        val input = wire.input
        repeat(8) {
            while (input.available() == 0) {
                val pause = wire.pause ?: return null
                if (System.nanoTime() >= deadline) return null
                pause(15)
            }
            receive(command)?.let { return it }
        }
        return null
    }

    // null means an unrelated frame. A failed matching query ends immediately with no value.
    private fun receive(command: Int): ByteArray? {
        val input = wire.input
        if (gaia) {
            val header = input.takeBytes(8)
            if (header.u(0) != 0xff || header.u(1) !in 3..4 || header.u(2) != 0 ||
                header.u(4) != 0 || header.u(5) != 10) throw IOException("Unexpected EarFun GAIA header")
            val body = input.takeBytes(header.u(3))
            // A 03 notification or a SET acknowledgement cannot confirm a GET.
            if (header.u(6) != 0x83 || header.u(7) != command) return null
            if (body.size != 2 || body.u(0) != 0) return byteArrayOf()
            return body.copyOfRange(1, 2)
        }
        if (input.readUnsignedByte() != 0xef) throw IOException("Unexpected EarFun header")
        val id = input.readUnsignedShort()
        val body = input.takeBytes(input.readUnsignedByte())
        if (input.readByte() != (body.size + body.sum()).toByte() || input.readUnsignedByte() != 0xfe)
            throw IOException("Invalid EarFun frame")
        return body.takeIf { id == command }
    }
}

private val promptLevels = listOf("0%", "25%", "50%", "75%", "100%")
private val timerOptions = listOf("5 min", "10 min", "30 min", "60 min", "120 min", "Never")
