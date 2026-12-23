package app.tgnote.timegrapher.data

import app.tgnote.timegrapher.core.tx
import java.text.Normalizer
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** value = "key|bph|lift angle" (lift angle empty when the maker does not publish it) */
class Movement(val value: String, private val label: String) {
    private val p = value.split('|')
    val key: String get() = p[0]
    val bph: Int get() = p[1].toInt()
    val la: Double? get() = p[2].toDoubleOrNull()
    val name: String get() = tx(label)
    /** every word typed is in the shown name or in the Korean one */
    fun fits(text: String): Boolean { val t = searchable("$name $label"); return searchable(text).split(' ').all { it in t } }
}

class CatModel(val brand: String, val id: String, val name: String, val movs: List<Movement>) {
    val full: String get() = "$brand $name"
    /** what holds whichever of its movements is inside, null = they differ; Co-Axials (40° or less) are close enough to share the first one's lift angle */
    val bph: Int? get() = movs.map { it.bph }.distinct().singleOrNull()
    val la: Double? get() = movs.map { it.la ?: LA_USUAL }.let { l -> if (l.isNotEmpty() && l.all { it <= 40 }) l[0] else l.distinct().singleOrNull() }
    internal val brandWords by lazy { (searchable(brand) + " " + (BRANDS[brand] ?: "")).lowercase(Locale.ROOT).split(' ').filter { it.isNotEmpty() } }
    internal val search by lazy { (searchable(full).replace(" ", "") + " " + searchable(full) + " " + brandWords.joinToString(" ") + " " + SERIES.filterKeys { it in name }.values.joinToString(" ")).lowercase(Locale.ROOT) }
}

/** Brands, models and movements (assets/catalog.json): a draft list that grows; a watch that is not in it is typed in. */
object Catalog {
    var movements: List<Movement> = emptyList(); private set
    var models: List<CatModel> = emptyList(); private set
    val brands: List<String> get() = models.map { it.brand }.distinct()

    fun load(json: String) {
        val o = JSONObject(json)
        val ms = o.getJSONArray("movements")
        movements = List(ms.length()) { i -> ms.getJSONArray(i).let { Movement(it.getString(0), it.getString(1)) } }
        val by = movements.associateBy { it.value }
        val bs = o.getJSONArray("brands")
        models = (0 until bs.length()).flatMap { i ->
            val b = bs.getJSONArray(i); val list = b.getJSONArray(1)
            List(list.length()) { j -> list.getJSONArray(j).let { m -> CatModel(b.getString(0), m.getString(0), m.getString(1), m.getJSONArray(2).strings().mapNotNull(by::get)) } }
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, CatModel::full))
    }
    private fun JSONArray.strings() = List(length()) { getString(it) }

    fun movement(value: String): Movement? = movements.find { it.value == value }
    fun model(id: String): CatModel? = if (id.isEmpty()) null else models.find { it.id == id }

    /** Models whose brand and name hold every word that was typed. Local spellings count too, also run together ("튜더블랙베이"). */
    fun find(text: String): List<CatModel> {
        val q = searchable(text).split(' ').filter { it.isNotEmpty() }
        return if (q.isEmpty()) models else models.filter { m -> q.all { w -> w in m.search || m.brandWords.any { w.startsWith(it) && w.drop(it.length) in m.search } } }
    }

    /** Comparison key of a typed model name: its Latin letters and digits when there are enough, otherwise a hash of the text. */
    fun customKey(text: String): String {
        val t = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val a = Normalizer.normalize(t, Normalizer.Form.NFKD).filter { it in 'a'..'z' || it in '0'..'9' }
        if (a.length >= 3) return "u-" + a.take(40)
        var h = 2166136261L.toInt()
        for (c in t) if (!c.isWhitespace() && c !in ".,-_'\"()·") h = (h xor c.code) * 16777619
        return "u-k" + (h.toLong() and 0xffffffffL).toString(36)
    }

    /** The checks the server makes on a typed name; a name it would refuse is simply not shared. */
    fun labelOk(t: String) = t.length in 2..60 && !Regex("[<>@\\\\/{}\\[\\]|;\"]").containsMatchIn(t) &&
        !Regex("(https?:|www\\.|\\.com|\\.kr)", RegexOption.IGNORE_CASE).containsMatchIn(t) && !Regex("[0-9]{7,}").containsMatchIn(t)
}

/** what the model is called: the catalogue name, or the typed one */
val Watch.modelName: String get() = Catalog.model(model)?.full ?: modelText.ifEmpty { brand }
val Watch.movName: String get() = Catalog.movement(mov)?.name ?: ""
