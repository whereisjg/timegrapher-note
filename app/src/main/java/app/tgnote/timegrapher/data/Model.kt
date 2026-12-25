package app.tgnote.timegrapher.data

import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.flag
import app.tgnote.timegrapher.core.list
import app.tgnote.timegrapher.core.num
import app.tgnote.timegrapher.core.str
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import org.json.JSONArray
import org.json.JSONObject

// The JSON names are those of the first (HTML) version of the app, so its saved data and backup files still load.

const val LA_MIN = 30.0
const val LA_MAX = 65.0
const val LA_USUAL = 52.0
const val NO_WATCH = "미지정"   // stored watch name of a measurement made without a registered watch

data class Watch(
    val id: String,
    val name: String,
    val brand: String = "",
    val model: String = "",          // catalogue id, or "u-…" for a typed name (modelText)
    val modelText: String = "",
    val mov: String = "",            // "key|bph|lift angle" of the catalogue, "" = not known
    val bph: Int? = null,            // null = found from the sound
    val la: Double = LA_USUAL,
    val stamp: Day? = null,          // date in the warranty card
    val bought: Day? = null,
    val service: Day? = null,        // last overhaul
    val svcYears: Int = 5,
    val price: Long = 0,
    val photo: String = "",          // data:image/jpeg;base64,…
    val dial: String = "ivory",
    val memo: String = "",
) {
    /** when the watch was registered (ids are "w" + time stamp), or null */
    val since: Long? get() = id.drop(1).toLongOrNull()?.takeIf { it in 1_000_000_000_000..99_999_999_999_999 }

    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("brand", brand).put("model", model).put("modelText", modelText)
        .put("mov", mov).put("bph", bph?.toString() ?: "auto").put("la", la).put("stamp", stamp?.iso ?: "").put("bought", bought?.iso ?: "")
        .put("price", price).put("service", service?.iso ?: "").put("svcYears", svcYears).put("photo", photo).put("dial", dial).put("memo", memo)

    companion object {
        private val PHOTO = listOf("data:image/jpeg;base64,", "data:image/png;base64,", "data:image/webp;base64,")
        private fun isPhoto(s: String): Boolean { val p = PHOTO.find(s::startsWith) ?: return false; for (i in p.length until s.length) { val c = s[i]; if (c !in 'A'..'Z' && c !in 'a'..'z' && c !in '0'..'9' && c != '+' && c != '/' && c != '=') return false }; return s.length > p.length }

        fun of(o: JSONObject): Watch? {
            val id = o.str("id"); val name = o.str("name").trim()
            if (id.isEmpty() || name.isEmpty()) return null
            val bph = (o.num("bph")?.roundToInt() ?: o.str("bph").toIntOrNull())?.takeIf { it in 10_000..50_000 }
            return fixMovement(Watch(
                id, wholeName(name, o.str("model")), o.str("brand"), o.str("model"), o.str("modelText").take(60), o.str("mov"), bph,
                (o.num("la") ?: o.str("la").toDoubleOrNull() ?: LA_USUAL).takeIf { it in LA_MIN..LA_MAX } ?: LA_USUAL,
                Day.parse(o.str("stamp")), Day.parse(o.str("bought")), Day.parse(o.str("service")),
                (o.num("svcYears") ?: 5.0).roundToInt().takeIf { it in 1..20 } ?: 5,
                (o.num("price") ?: o.str("price").toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1e13).roundToLong(),
                o.str("photo").takeIf(::isPhoto) ?: "", o.str("dial").ifEmpty { "ivory" }, o.str("memo").take(1000),
            ))
        }

        // Names filled in from the list were once cut at 40 letters, in the middle of the brackets: "… 8 Giorni (PAM00914,"
        private fun wholeName(s: String, model: String): String {
            val at = s.lastIndexOf('('); return if (model.isNotEmpty() && s.length in 38..40 && at > 3 && s.indexOf(')', at) < 0) s.substring(0, at).trim() else s
        }

        // Movements stored by earlier versions: "bph|lift angle" only, the 3861 with 38° or none (watchmakers and Witschi
        // users set 36°), and the Daytona filed under the 3235.
        private val OLD = mapOf("28800|50" to "eta2824|28800|50", "21600|53" to "seiko4r|21600|53", "21600|52" to "miyota8|21600|52", "28800|52" to "miyota9|28800|52", "21600|50" to "h50|21600|")
        fun fixMovement(w: Watch): Watch = when {
            w.mov in OLD -> w.copy(mov = OLD.getValue(w.mov))
            w.mov == "om3861|21600|" -> w.copy(mov = "om3861|21600|36", la = if (w.la == 52.0) 36.0 else w.la)
            w.mov == "om3861|21600|38" -> w.copy(mov = "om3861|21600|36", la = if (w.la == 38.0) 36.0 else w.la)
            // listed with 21,600 up to version 13: only the H-50, built on it, beats that slowly
            w.mov == "eta2801|21600|50" -> if ((w.brand + w.modelText + w.name).lowercase().let { "hamilton" in it || "해밀턴" in it }) w.copy(mov = "h50|21600|") else w.copy(mov = "eta2801|28800|50", bph = if (w.bph == 21600) null else w.bph)
            // the OP X and OP XI of the PAM 111 / 112 are made from the faster 6497-2
            w.model == "panerai-luminor-marina-6497" && w.mov == "unitas6497|18000|" -> w.copy(mov = "eta64972|21600|", bph = if (w.bph == 18000) null else w.bph)
            w.model == "rolex-daytona-4130" && w.mov == "r3235|28800|" -> w.copy(mov = "r4130|28800|")
            else -> w
        }
    }
}

/** The six positions. key = stored text of the first version, label = what is shown: what faces the ceiling or the floor. */
enum class Pos(val key: String, val label: String, val brief: String) {
    UP("다이얼 위", "다이얼이 천장", "다이얼 천장"),
    DOWN("다이얼 아래", "다이얼이 바닥", "다이얼 바닥"),
    H9("9시 아래 (용두 위)", "9시가 바닥 (용두가 천장)", "9시 바닥"),
    H3("3시 아래 (용두 아래)", "3시가 바닥 (용두가 바닥)", "3시 바닥"),
    H6("6시 아래", "6시가 바닥", "6시 바닥"),
    H12("12시 아래", "12시가 바닥", "12시 바닥");

    val flat: Boolean get() = this == UP || this == DOWN

    companion object { fun of(key: String): Pos? = entries.find { it.key == key } }
}

/** One saved measurement. */
data class Rec(
    val ts: Long,
    val wid: String?,
    val watch: String,
    val pos: String,
    val rate: Double,                // seconds a day
    val rateErr: Double? = null,
    val amp: Double? = null,
    val be: Double? = null,          // ms
    val bph: Int? = null,
    val snr: Int? = null,
    val moved: Boolean = false,      // the watch was moved while measuring: kept, but left out of averages and statistics
    val shared: Boolean = false,     // the statistics server has it
    val la: Double? = null,
    val dur: Int? = null,            // seconds
) {
    fun json(): JSONObject = JSONObject().put("ts", ts).putOpt("wid", wid).put("watch", watch).put("pos", pos).put("rate", rate)
        .putOpt("rateErr", rateErr).putOpt("amp", amp).putOpt("be", be).putOpt("bph", bph).putOpt("snr", snr)
        .putOpt("mv", if (moved) 1 else null).putOpt("sh", if (shared) 1 else null).putOpt("la", la).putOpt("dur", dur)

    /**
     * the same measurement, counted for [w]. The amplitude is proportional to the lift angle; a Co-Axial (40° or less) is
     * worked out in another way, so from or to one the amplitude and the beat error are left blank.
     * [was]: lift angle of the watch it belonged to, for records from before version 13, which do not carry their own.
     */
    fun of(w: Watch, was: Double? = null): Rec {
        val l = la ?: was ?: return copy(wid = w.id, watch = w.name)
        val same = (l <= 40) == (w.la <= 40)
        return copy(wid = w.id, watch = w.name, la = w.la, amp = if (same) amp?.let { it * w.la / l }?.takeIf { it in 130.0..370.0 } else null, be = if (same) be else null)
    }

    companion object {
        fun of(o: JSONObject): Rec? {
            val ts = o.num("ts")?.toLong()?.takeIf { it > 0 } ?: return null
            val rate = o.num("rate") ?: return null
            return Rec(ts, o.str("wid").ifEmpty { null }, o.str("watch").ifEmpty { NO_WATCH }, o.str("pos").ifEmpty { NO_WATCH }, rate,
                o.num("rateErr")?.takeIf { it >= 0 }, o.num("amp")?.takeIf { it > 0 }, o.num("be")?.takeIf { it >= 0 }, o.num("bph")?.roundToInt(),
                o.num("snr")?.roundToInt(), o.flag("mv"), o.flag("sh"), o.num("la"), o.num("dur")?.roundToInt())
        }
    }
}

/** A watch worn on a day (several watches a day are possible). */
data class Worn(val day: Day, val wid: String) {
    fun json(): JSONObject = JSONObject().put("d", day.iso).put("wid", wid)

    companion object { fun of(o: JSONObject): Worn? { return Worn(Day.parse(o.str("d")) ?: return null, o.str("wid").ifEmpty { return null }) } }
}

/** A reading waiting to be sent to the statistics server; tries = how often the server refused it. */
data class Queued(val ts: Long, val body: String, val tries: Int = 0)

data class Settings(
    val lang: String = "",           // "" = the phone's
    val seconds: Int = 60,
    val cal: Double = 0.0,           // added to every rate: the phone's own clock error
    val clearOnly: Boolean = false,
    val watch: String = "",          // last watch chosen for measuring
    val pos: String = Pos.UP.key,
    val remind: Boolean = false,
    val wearNote: Boolean = false,
    val wearDays: Int = 90,          // period of the wear statistics, 0 = all
    val share: Boolean = false,
    val device: String = "",         // random id of this phone for the anonymous statistics
    val queue: List<Queued> = emptyList(),
    val moved: Boolean = false,      // the data of the first app version has been taken over
    val measureWeeks: Int = 0,       // reminder to measure after so many weeks, 0 = none
    val measureSince: Day? = null,   // the day it was switched on
) {
    fun json(): JSONObject = JSONObject().put("lang", lang).put("seconds", seconds).put("cal", cal).put("clearOnly", clearOnly).put("watch", watch).put("pos", pos)
        .put("remind", remind).put("wearNote", wearNote).put("wearDays", wearDays).put("share", share).put("device", device)
        .put("queue", JSONArray(queue.map { JSONObject().put("ts", it.ts).put("b", it.body).put("n", it.tries) })).put("moved", moved).put("measureWeeks", measureWeeks).put("measureSince", measureSince?.iso)

    companion object {
        val LENGTHS = listOf(60, 120, 180)       // seconds of a measurement
        val PERIODS = listOf(30, 90, 365, 0)     // days of the wear statistics
        val WEEKS = listOf(0, 1, 2, 4)           // reminder to measure
        fun of(o: JSONObject): Settings { val d = Settings()
            return Settings(o.str("lang"), o.num("seconds")?.roundToInt()?.takeIf { it in LENGTHS } ?: d.seconds, (o.num("cal") ?: 0.0).coerceIn(-60.0, 60.0),
                o.flag("clearOnly"), o.str("watch"), Pos.of(o.str("pos"))?.key ?: d.pos, o.flag("remind"), o.flag("wearNote"),
                o.num("wearDays")?.roundToInt()?.takeIf { it in PERIODS } ?: d.wearDays, o.flag("share"), o.str("device"),
                o.list("queue").mapNotNull { q -> Queued(q.num("ts")?.toLong() ?: return@mapNotNull null, q.str("b"), q.num("n")?.toInt() ?: 0) }, o.flag("moved"), o.num("measureWeeks")?.roundToInt()?.takeIf { it in WEEKS } ?: 0, Day.parse(o.str("measureSince")))
        }
    }
}
