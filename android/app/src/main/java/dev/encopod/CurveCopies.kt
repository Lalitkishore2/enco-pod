package dev.encopod

/** Local copies never carry a hardware destination, selection or Bluetooth address. */
internal object CurveCopies {
    const val KEY = "curve.copies"
    const val LIMIT = 30

    fun read(values: Set<String>?): List<CustomEq> = values.orEmpty()
        .mapNotNull(EqShape::decode)
        .filter { it.id == 0 && it.name == it.name.trim() && valid(it.name) }
        .sortedBy { it.name.lowercase() }
        .distinctBy { it.name.lowercase() }
        .take(LIMIT)

    fun valid(name: String) = EqShape.invalidName(name,emptyList(),0) == null

    fun compatible(draft: CustomEq, copy: CustomEq) =
        draft.frequencies == copy.frequencies && copy.gains.all { it in draft.min..draft.max }

    fun sameSound(a: CustomEq, b: CustomEq) = a.frequencies == b.frequencies && a.gains == b.gains

    fun store(existing: List<CustomEq>, draft: CustomEq, name: String): List<CustomEq>? {
        val title = name.trim()
        if (!valid(title)) return null
        val others = existing.filterNot { it.name.equals(title,true) }
        if (others.size >= LIMIT) return null
        return (others + draft.copy(id=0, name=title, selected=false)).sortedBy { it.name.lowercase() }
    }

    /** Preserve every previous version. Never replace another locally saved mix automatically. */
    fun backup(existing: List<CustomEq>, preset: CustomEq): List<CustomEq>? {
        if (existing.any { sameSound(it,preset) }) return existing
        if (existing.size >= LIMIT) return null
        val base = if (preset.name == "My EQ") preset.curveLabel() ?: "Slot #${preset.id}" else preset.name
        for (i in 1..LIMIT+1) {
            val suffix = if (i == 1) "" else " $i"
            val name = (base + suffix).takeIf(::valid) ?: "Slot #${preset.id}$suffix"
            if (existing.none { it.name.equals(name,true) }) return store(existing,preset,name)
        }
        return null
    }
}
