package dev.encopod

import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream

internal val PairedOutput.skullModel get() = title.lowercase().removePrefix("skullcandy ")
internal val PairedOutput.skullControls get() = audio && !speaker && when (skullModel) {
    "sesh anc", "sesh anc active", "push anc active" -> true
    else -> false
}

// Airoha RACE module reads and transient controls only. See VERIFICATION.md for sources.
internal enum class SkullMode(val module: Int, val label: String) {
    OFF(5,"Off"), ANC(5,"ANC"), AWARE(5,"Stay-Aware"),
    GAME_OFF(6,"Off"), GAME_ON(6,"On")
}

internal class SkullLink(
    private val input: DataInputStream,
    private val output: OutputStream,
    private val ready: () -> Boolean
) {
    private fun send(command: Int, vararg body: Int) {
        check(ready())
        val bytes = ByteArray(6 + body.size)
        bytes[0] = 5
        bytes[1] = 0x5a
        bytes[2] = (2 + body.size).toByte()
        bytes[4] = command.toByte()
        bytes[5] = (command shr 8).toByte()
        body.forEachIndexed { i, value -> bytes[6+i] = value.toByte() }
        output.write(bytes)
        output.flush()
    }

    private fun word() = input.readUnsignedByte() or (input.readUnsignedByte() shl 8)

    fun read(module: Int): SkullMode? {
        require(module == 5 || module == 6)
        send(0x0901, module, 0)
        // Ignore unrelated notifications and command acknowledgements. Cap time in the caller.
        repeat(12) {
            if (input.readUnsignedByte() != 5) throw IOException("Invalid RACE header")
            val type = input.readUnsignedByte()
            val count = word()
            if (count !in 2..512) throw IOException("Invalid RACE length")
            val command = word()
            val data = ByteArray(count - 2)
            input.readFully(data)
            if (type != 0x5b || command != 0x0901 || data.size < 3 ||
                data[0].toInt() != module || data[1].toInt() != 0) return@repeat
            if (data[2].toInt() != 0 || data.size < 4) return null
            val value = data[3].toInt()
            return if (module == 5) when (value) {
                0 -> SkullMode.OFF
                in 1..4 -> SkullMode.ANC
                in 9..11 -> SkullMode.AWARE
                else -> null
            } else when (value) {
                0 -> SkullMode.GAME_OFF
                1 -> SkullMode.GAME_ON
                else -> null
            }
        }
        return null
    }

    fun change(previous: SkullMode, next: SkullMode): SkullMode? {
        require(previous.module == next.module)
        val current = read(previous.module)
        if (current != previous || current == next) return current
        when (next) {
            SkullMode.OFF -> send(0x0e06,0,11,1)
            SkullMode.ANC -> send(0x0e06,0,10,3,0,1)
            SkullMode.AWARE -> send(0x0e06,0,10,4,4,1)
            SkullMode.GAME_ON -> send(0x1101,0xa4,0)
            SkullMode.GAME_OFF -> send(0x1101,0xa5,0)
        }
        return read(next.module)
    }
}
