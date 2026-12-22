package app.tgnote.timegrapher.data

import app.tgnote.timegrapher.core.tx
import java.text.Normalizer
import org.json.JSONArray
import org.json.JSONObject

/** value = "key|bph|lift angle" (lift angle empty when the maker does not publish it) */
class Movement(val value: String, private val label: String) {
    private val p = value.split('|')
    val key: String get() = p[0]
    val bph: Int get() = p[1].toInt()
    val la: Double? get() = p[2].toDoubleOrNull()
    val name: String get() = tx(label)
}

class CatModel(val brand: String, val id: String, val name: String, val movs: List<Movement>) { val full: String get() = "$brand $name" }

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

    /** models whose brand and name hold every word that was typed */
    fun find(text: String): List<CatModel> {
        val q = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(java.util.Locale.ROOT).split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
        return if (q.isEmpty()) models else models.filter { m -> val s = (m.full + " " + (ALIAS[m.brand] ?: "")).lowercase(java.util.Locale.ROOT).replace("-", ""); q.all { it in s } }
    }
    /** brand names as they are typed in Korean, Japanese and Chinese */
    private val ALIAS = mapOf(
        "Hamilton" to "해밀턴 해밀톤 ハミルトン 汉米尔顿", "Tudor" to "튜더 튜도르 チューダー チュードル 帝舵", "Rolex" to "롤렉스 로렉스 ロレックス 劳力士", "Omega" to "오메가 オメガ 欧米茄",
        "Seiko" to "세이코 セイコー 精工", "Grand Seiko" to "그랜드 그랜드세이코 グランドセイコー 冠蓝狮", "Orient" to "오리엔트 オリエント 东方双狮", "Citizen" to "시티즌 シチズン 西铁城", "Tissot" to "티쏘 티소 ティソ 天梭",
        "Longines" to "론진 ロンジン 浪琴", "Nomos" to "노모스 ノモス 诺莫斯", "Zenith" to "제니스 ゼニス 真力时", "Breitling" to "브라이틀링 ブライトリング 百年灵", "Cartier" to "까르띠에 카르티에 カルティエ 卡地亚",
        "Sinn" to "진 ジン 辛恩", "Baltic" to "발틱 バルチック", "Vostok" to "보스톡 ボストーク 沃斯托克", "Sea-Gull" to "시걸 씨걸 シーガル 海鸥", "Ball" to "볼 ボール 波尔", "Bulova" to "부로바 ブローバ 宝路华",
        "Certina" to "써티나 서티나 サーチナ 雪铁纳", "Christopher Ward" to "크리스토퍼워드 크리스토퍼 워드 クリストファーウォード", "Doxa" to "독사 ドクサ 时度", "Frederique Constant" to "프레드릭콘스탄트 프레드릭 콘스탄트 フレデリックコンスタント 康斯登",
        "Invicta" to "인빅타 インビクタ 英威塔", "IWC" to "아이더블유씨 万国", "Junghans" to "융한스 ユンハンス 荣汉斯", "Laco" to "라코 ラコ 朗坤", "Mido" to "미도 ミドー 美度", "Montblanc" to "몽블랑 モンブラン 万宝龙", "Oris" to "오리스 オリス 豪利时",
        "Panerai" to "파네라이 パネライ 沛纳海", "Rado" to "라도 ラドー 雷达", "Raymond Weil" to "레이몬드웨일 레이몬드 웨일 レイモンドウェイル 蕾蒙威", "Squale" to "스콸레 스쿠알레 スクワーレ", "Steinhart" to "스타인하트 슈타인하트 シュタインハルト",
        "Stowa" to "스토바 ストーヴァ 诗多娃", "TAG Heuer" to "태그호이어 태그 호이어 タグホイヤー 泰格豪雅")

    /** Comparison key of a typed model name: its Latin letters and digits when there are enough, otherwise a hash of the text. */
    fun customKey(text: String): String {
        val t = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(java.util.Locale.ROOT)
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
