package dev.encopod

import java.io.DataInputStream
import java.io.IOException
import java.util.UUID

internal const val NOISE = "Noise control"
internal const val GAME = "Game mode"
internal const val ONBOARD_EQ = "Earbud EQ"
internal const val WEAR = "In-ear detection"
internal val offOn = listOf("Off","On")
internal val serialPort = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
internal data class BudControl(val title: String, val options: List<String>, val selected: Int) {
    val current get() = options[selected]
}
internal data class BudChange(val before: BudControl, val index: Int)
internal data class BudReply(
    val controls: List<BudControl> = emptyList(),
    val battery: Map<String,Int> = emptyMap(),
    val confirmed: Boolean = false,
    val issue: String? = null,
    val writeAttempted: Boolean = false,
    val detail: String? = null,
    val charging: Set<String> = emptySet()
) {
    val empty get() = controls.isEmpty() && battery.isEmpty()

    // A write usually reads back just one setting. Never guess its new value from the tap.
    fun afterChange(change: BudChange, next: BudReply): BudReply = next.copy(
        controls = controls.mapNotNull { old ->
            next.controls.singleOrNull { it.title == old.title }
                ?: old.takeUnless { it.title == change.before.title }
        },
        battery = next.battery.ifEmpty { battery },
        charging = if (next.battery.isEmpty()) charging else next.charging,
        detail = next.detail ?: detail
    )
}

internal class HardwareProfile(
    val brand: String,
    vararg ids: UUID,
    val supportsSettings: Boolean = true,
    val exchange: BudWire.(UUID) -> Unit
) {
    val services = ids.toList()
    fun select(advertised: List<UUID>): UUID? {
        // Never fall back to generic serial when a different soundcore model advertises its own port.
        if (brand=="soundcore" && advertised.any { it.toString().startsWith("0cf12d31-fac3-4553-bd80-d6832e7") })
            return services.firstOrNull { it!=serialPort && it in advertised }
        return services.firstOrNull { it in advertised }
    }

    fun run(wire: BudWire, service: UUID): BudReply {
        if (service !in services) return BudReply()
        try {
            wire.exchange(service)
        } catch (_: IOException) {
            // A timed-out optional query must not discard earlier valid readings.
        }
        return wire.reply
    }
}

internal val PairedOutput.hardware: HardwareProfile?
    get() = if (audio && !speaker && !enco) hardwareProfile(title) else null

private fun skullProfile(active: Boolean) = HardwareProfile("Skullcandy", UUID.fromString("00000000-0000-0000-0099-aabbccddeeff")) {
    val link = SkullLink(input,send)
    if (batteryOnly) {
        link.battery(::cell)
        return@HardwareProfile
    }
    for (module in 5..6) {
        val title = if (module == 5) NOISE else GAME
        if (!wants(title)) continue
        val choices = SkullMode.entries.filter { it.module == module }
        val labels = choices.map { it.label }
        val after = link.change(module) { before ->
            offer(title,labels,choices.indexOf(before))?.let { choices[it] }
        } ?: continue
        if (!reading) offer(title,labels,choices.indexOf(after))
    }
    if (wants(ONBOARD_EQ)) link.presets(active) { options, current -> offer(ONBOARD_EQ,options,current) }
}

internal fun hardwareProfile(name: String): HardwareProfile? {
    val model = name.trim().lowercase()
    return when (model.removePrefix("skullcandy ")) {
        "sesh anc" -> skullProfile(false)
        "sesh anc active", "push anc active" -> skullProfile(true)
        else -> galaxyProfile(model) ?: nothingProfile(model) ?: huaweiProfile(model)
            ?: sonyProfile(model) ?: boseProfile(model) ?: heyProfile(model) ?: boatProfile(model)
            ?: soundcoreProfile(model) ?: honorProfile(model) ?: earFunProfile(model)
    }
}

// Every exchange has one device, one socket, and at most one requested change.
internal class BudWire(
    val input: DataInputStream,
    private val change: BudChange?,
    val batteryOnly: Boolean = false,
    // A live transport can wait for an outstanding reply. Buffered replays have no producer.
    val pause: ((Long) -> Unit)? = null,
    val settingsOnly: Boolean = false,
    val send: (ByteArray) -> Unit
) {
    private val cells = linkedMapOf<String,Int>()
    private val charging = mutableSetOf<String>()
    private val observed = linkedMapOf<String,BudControl>()
    private var requested = false
    var issue: String? = null
    var detail: String? = null
    val reading get() = change == null
    val readBattery get() = reading && !settingsOnly
    fun wants(title: String) = !batteryOnly && (reading || change?.before?.title == title)
    val reply get() = BudReply(observed.values.toList(),cells.toMap(),
        requested && change != null && observed[change.before.title] == change.before.copy(selected = change.index),
        issue, writeAttempted=requested, detail=detail, charging=charging.toSet())

    fun rejectIdentity() {
        cells.clear()
        charging.clear()
        observed.clear()
        detail = null
        requested = false
        issue = "The model reply didn’t match this profile. No controls are available for this connection."
        throw IOException("Unexpected model")
    }

    fun cell(label: String, level: Int?, plugged:Boolean=false) {
        if (level == null || level !in 0..100) return
        cells[label] = level
        if (plugged) charging.add(label) else charging.remove(label)
    }

    // Return a target only on a fresh, matching read. Forget the old value until readback.
    fun offer(title: String, options: List<String>, index: Int): Int? {
        if (index !in options.indices || !wants(title)) return null
        val value = BudControl(title,options,index)
        if (requested || change == null || value != change.before ||
            change.index !in options.indices || change.index == index) {
            observed[title] = value
            return null
        }
        requested = true
        observed.remove(title)
        return change.index
    }
}

internal fun ByteArray.u(i: Int) = this[i].toInt() and 255
internal fun ByteArray.le(i: Int) = u(i) or (u(i+1) shl 8)
internal fun DataInputStream.takeBytes(size: Int): ByteArray {
    if (size !in 0..4096) throw IOException("Invalid Bluetooth packet length")
    return ByteArray(size).also { readFully(it) }
}
internal fun bytes(vararg octets: Int) = ByteArray(octets.size) { octets[it].toByte() }
internal fun ByteArray.xmodem(): Int {
    var crc = 0
    for (v in this) {
        crc = crc xor ((v.toInt() and 255) shl 8)
        repeat(8) { crc = ((crc shl 1) xor if (crc and 0x8000 != 0) 0x1021 else 0) and 0xffff }
    }
    return crc
}
