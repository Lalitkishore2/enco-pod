package dev.encopod

import java.io.BufferedReader

// Lookup is for display only. Real control selection always uses the bonded device.
internal data class ListedModel(
    val brand:String, val kind:String, val name:String, val detail:String, val support:String
) {
    val key = searchKey(name)
    val separateBuds get() = kind=="Earbuds"
}

private val spaces=Regex("""\s+""")
private val galaxySuffix=Regex(""" \([0-9a-f]{4}\)$""")
private fun searchKey(value:String) = value.lowercase().replace("+","plus")
    .filter(Char::isLetterOrDigit).replace("nirvanaa","nirvana")

internal class ModelCatalog(val models:List<ListedModel>) {
    private val exact=models.associateBy { it.name.lowercase() }
    private val aliases=buildMap<String,ListedModel?> {
        fun add(key:String,model:ListedModel) {
            put(key,if (containsKey(key) && get(key)!=model) null else model)
        }
        for (model in models) {
            add(model.key,model)
            val short=searchKey(model.name.removePrefix(model.brand+" "))
            if (short.length>=4 && (short.any(Char::isDigit) || ' ' in model.name.removePrefix(model.brand+" ") ||
                    short.startsWith("airpods") || short.startsWith("linkbuds"))) add(short,model)
        }
    }

    fun match(title:String):ListedModel? {
        val name=title.trim().lowercase().removePrefix("anker ")
        exact[name]?.let { return it }
        val base=if (name.removePrefix("samsung ").startsWith("galaxy buds")) name.replace(galaxySuffix,"") else name
        return aliases[searchKey(base)]
    }

    fun search(query:String,kind:String,support:String):List<ListedModel> {
        val words=query.split(spaces).map(::searchKey).filter(String::isNotEmpty)
        return models.filter { entry ->
            (kind.isEmpty() || entry.kind==kind) && (support.isEmpty() || entry.support==support) &&
                words.all(entry.key::contains)
        }
    }
}

internal fun readCatalog(reader:BufferedReader):ModelCatalog {
    val models=reader.lineSequence().drop(1).flatMap { row ->
        val (brand,kind,names,detail,support)=row.split('\t')
        names.split('|').map { ListedModel(brand,kind,"$brand $it",detail,support) }
    }.sortedBy { it.name.lowercase() }.toList()
    return ModelCatalog(models)
}

internal fun PairedOutput.controlLevel():String {
    if (!audio || speaker) return "Phone controls"
    if (enco) return "Device settings"
    val profile=hardware ?: return "Phone controls"
    return if (profile.supportsSettings) "Device settings" else "Battery only"
}
