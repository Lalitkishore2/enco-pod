package dev.encopod

// Protocol facts: Omega-Destroyer/PairFree 67877f47ebce79ce2893799384f36ee48eb0e36e
// docs/honor/PROTOCOL.md §§2–4, data/honor/devices.json and the IRO-T10 report (#513).
// HONOR shares MBB framing with Huawei, but the two command sets overlap and differ.
private enum class HonorNoise(
    val strengths: List<String> = listOf("ANC"), val first: Int = 0, val awareness: Boolean = true
) {
    BINARY(awareness=false),
    BASIC,
    THREE(listOf("Cozy","Moderate","Ultra")),
    ONE_BASED(listOf("Cozy","Moderate","Ultra"),first=1),
    AUTO_FIRST(listOf("Intelligent","Cozy","Moderate","Ultra")),
    AUTO_LAST(listOf("Cozy","Moderate","Ultra","Intelligent"))
}

private enum class HonorEq(val names: List<String>, val ids: List<Int> = names.indices.toList()) {
    // Only the subset listed by the connected L-series earbuds is selectable.
    LISTED(listOf("Standard","Vocal","Pop","Super bass","Default","Bass boost","Treble boost",
        "Classical","Bass booster","Warm","Treble booster")),
    X2(listOf("Standard","Vocal","Pop","Super bass")),
    CLASSICAL(listOf("Classical","Bass booster","Warm","Treble booster"),listOf(100,101,102,103)),
    TREBLE_THIRD(listOf("Classical","Rich bass","Treble booster","Enhance voices")),
    VOICES_THIRD(listOf("Classical","Rich bass","Enhance voices","Treble booster")),
    CLIP(listOf("Classical","Rich bass","Voice boost","Treble booster")),
    OPEN(listOf("Classical","Workout boost")),
    CHOICE(listOf("Standard","Bass boost","Treble boost")),
    CHOICE_VOICE(listOf("Standard","Bass boost","Voice boost")),
    CHOICE_FOUR(listOf("Standard","Bass boost","Voice boost","Treble boost")),
    X5_PRO(listOf("Standard","Bass boost","Treble boost"),listOf(0,2,100)),
    X5E(listOf("Jazz","Country","Dance","Vocal","Standard","Natural","Classical","Pop"),
        listOf(0,1,2,100,200,201,202,203))
}

private data class HonorModel(
    val noise: HonorNoise? = null, val eq: HonorEq? = null,
    val wear: Boolean = false, val game: Boolean = false, val holdCycle: Boolean = false
)

private fun honorModel(name: String): HonorModel? = when (name) {
    "honor earbuds 3 pro" -> HonorModel(HonorNoise.AUTO_LAST,wear=true,holdCycle=true)
    "honor earbuds 2 lite","honor earbuds se" -> HonorModel(HonorNoise.BASIC,wear=true,holdCycle=true)
    "honor earbuds 3i","honor earbuds 3i premium" ->
        HonorModel(HonorNoise.BASIC,HonorEq.LISTED,wear=true,holdCycle=true)
    "honor earbuds x3" -> HonorModel(HonorNoise.THREE,HonorEq.LISTED,game=true)
    "honor earbuds x3i","honor earbuds x3 lite","honor earbuds x3 se" -> HonorModel(eq=HonorEq.LISTED)
    "honor earbuds x5" -> HonorModel(eq=HonorEq.LISTED,wear=true)

    // Eco products use indexed properties for their switches. Never probe L-series switches here.
    "honor earbuds x2" -> HonorModel(HonorNoise.AUTO_FIRST,HonorEq.X2)
    "honor earbuds 5e" -> HonorModel(HonorNoise.AUTO_FIRST,HonorEq.TREBLE_THIRD)
    "honor earbuds 4","honor earbuds a pro","honor earbuds s","honor earbuds x9",
    "honor earbuds a2 collector's edition" -> HonorModel(HonorNoise.ONE_BASED,HonorEq.TREBLE_THIRD)
    "honor earbuds a2 premium","honor earbuds x10","honor earbuds x10 pro","honor win earbuds" ->
        HonorModel(HonorNoise.AUTO_LAST,HonorEq.VOICES_THIRD)
    "honor earbuds x10 lite","honor earbuds s3 collector's edition" ->
        HonorModel(HonorNoise.THREE,HonorEq.VOICES_THIRD)
    "honor earbuds s3","honor earbuds x10 play","honor earbuds a2" -> HonorModel(eq=HonorEq.TREBLE_THIRD)
    "honor earbuds clip","honor earbuds clip pro" -> HonorModel(eq=HonorEq.VOICES_THIRD)
    "honor earclip x5","honor earbuds clip x5" -> HonorModel(eq=HonorEq.CLIP)
    "honor earbuds open" -> HonorModel(eq=HonorEq.OPEN)
    "honor earbuds a","honor earbuds x6","honor earbuds x7","honor earbuds x8",
    "honor earbuds x9 collector's edition" -> HonorModel(eq=HonorEq.CLASSICAL)

    // Exclude ambiguous CHOICE X7i and Clip variants and unbranded names.
    "honor choice earbuds x5 pro","honor choice earbuds x5 pro le" ->
        HonorModel(HonorNoise.AUTO_FIRST,HonorEq.X5_PRO)
    "honor choice earbuds x8","honor choice earbuds x8i" -> HonorModel(HonorNoise.AUTO_FIRST,HonorEq.CHOICE)
    "honor choice earbuds x7 pro","honor choice earbuds s8","honor choice earbuds s10" ->
        HonorModel(HonorNoise.AUTO_FIRST,HonorEq.CHOICE_FOUR)
    "honor choice earbuds e6","honor choice earbuds x5","honor choice earbuds x7 lite" ->
        HonorModel(HonorNoise.BASIC,HonorEq.CHOICE)
    "honor choice earbuds x7e","honor choice earbuds perfume" -> HonorModel(HonorNoise.BINARY,HonorEq.CHOICE)
    "honor choice earbuds s7" -> HonorModel(HonorNoise.BINARY,HonorEq.CHOICE_VOICE)
    "honor choice earbuds clip 2 pro" -> HonorModel(eq=HonorEq.CHOICE_FOUR)
    "honor choice earbuds x5e" -> HonorModel(eq=HonorEq.X5E)
    "honor choice earbuds e6i","honor choice earbuds h7 active","honor choice earbuds open 3",
    "honor choice earbuds s8 pro","honor choice earbuds x5 lite","honor choice earbuds x7 play",
    "honor choice earbuds x7e active","honor choice cubuds" -> HonorModel(eq=HonorEq.CHOICE)
    else -> null
}

internal fun honorProfile(name: String): HardwareProfile? {
    val model = honorModel(name) ?: return null
    return HardwareProfile("HONOR",serialPort) {
        if (readBattery) {
            val tags = huaweiGet(1,8,bytes(1,0,2,0,3,0))
            if (tags.keys.any { it !in 1..3 }) return@HardwareProfile
            val parts = tags[2]
            if (parts != null) {
                if (parts.size != 3) return@HardwareProfile
                cell("Left",parts.u(0))
                cell("Right",parts.u(1))
                cell("Case",parts.u(2))
            } else tags[1]?.singleOrNull()?.let { cell("Device",it.toInt()) }
        }
        if (batteryOnly) return@HardwareProfile
        if (model.noise != null && wants(NOISE)) honorNoise(model.noise)
        if (model.eq != null && wants(ONBOARD_EQ)) honorEq(model.eq)
        if (model.wear && wants(WEAR)) honorToggle(WEAR,0x11,0x10)
        if (model.game && wants(GAME)) honorToggle(GAME,0x70,0x71)
        if (model.holdCycle && wants(HOLD_CYCLE)) honorHoldCycle()
    }
}

// Require exactly the short response layout for each setting. A status, notice or
// extended/duplicate field cannot stand in for an actual reading.
private fun BudWire.honorValue(command: Int, size: Int): ByteArray? {
    val tags = huaweiGet(0x2b,command,bytes(1,0))
    return tags[1]?.takeIf { tags.size == 1 && it.size == size }
}

private fun BudWire.honorNoise(noise: HonorNoise) {
    // Off can report a zero placeholder after reconnect. Make strength an explicit
    // choice when entering ANC, and keep the reported byte when leaving it.
    val options = listOf("Off") + noise.strengths.map { if (it == "ANC") it else "ANC · $it" } +
        if (noise.awareness) listOf("Awareness") else emptyList()
    repeat(2) {
        val state = honorValue(0x2a,2) ?: return
        val level = state.u(0)
        val strength = level - noise.first
        val mode = state.u(1)
        if (strength !in noise.strengths.indices) return
        val selected = when (mode) {
            0 -> 0
            1 -> strength + 1
            2 -> if (noise.awareness) options.lastIndex else return
            else -> return
        }
        val target = offer(NOISE,options,selected) ?: return
        val nextMode = when (target) {
            0 -> 0
            in 1..noise.strengths.size -> 1
            else -> 2
        }
        val nextLevel = if (nextMode == 1) target - 1 + noise.first else level
        huaweiSend(0x2b,4,bytes(1,2,nextMode,nextLevel))
    }
}

private fun BudWire.honorEq(eq: HonorEq) {
    // The 2B6D request repeats empty tag 1. Tag 2 belongs to the response.
    // See the HONOR read command table in PairFree's HonorTalk.kt at the revision above.
    repeat(2) {
        val tags = huaweiGet(0x2b,0x6d,bytes(1,0,1,0))
        if (tags.keys.any { it !in 1..2 }) return
        val current = tags[1]?.singleOrNull()?.toInt()?.and(255) ?: return
        val offered = tags[2]?.map { it.toInt() and 255 }
        if (eq == HonorEq.LISTED && offered == null) return
        if (eq != HonorEq.LISTED && offered != null && offered != eq.ids) return
        val ids = offered ?: eq.ids
        if (ids.size < 2 || ids.distinct().size != ids.size || ids.any { it !in eq.ids }) return
        val options = ids.map { eq.names[eq.ids.indexOf(it)] }
        val target = offer(ONBOARD_EQ,options,ids.indexOf(current)) ?: return
        huaweiSend(0x2b,0x6e,bytes(1,1,ids[target]))
    }
}

private fun BudWire.honorToggle(title: String, read: Int, write: Int) {
    repeat(2) {
        val value = honorValue(read,1) ?: return
        val target = offer(title,offOn,value.u(0)) ?: return
        huaweiSend(0x2b,write,bytes(1,1,target))
    }
}

private const val HOLD_CYCLE = "Press and hold modes"
private fun BudWire.honorHoldCycle() {
    val options = listOf("ANC and Off","All three","ANC and Awareness","Off and Awareness")
    repeat(2) {
        val tags = huaweiGet(0x2b,0x19,bytes(1,0,2,0))
        val left = tags[1]?.singleOrNull() ?: return
        if (tags.size != 2 || tags[2]?.singleOrNull() != left) return
        val target = offer(HOLD_CYCLE,options,left.toInt()-1) ?: return
        huaweiSend(0x2b,0x18,bytes(1,1,target+1,2,1,target+1))
    }
}
