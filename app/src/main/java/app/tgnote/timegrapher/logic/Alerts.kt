package app.tgnote.timegrapher.logic

import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.data.Worn
import java.util.Calendar
import org.json.JSONArray
import org.json.JSONObject

/** What the app hands to its alarms (Reminders.java, WearNote.java). */
object Alerts {
    private fun hash(s: String): Int { var h = 7L; for (c in s) h = (h * 31 + c.code) % 2_147_483_000; return (h + 1).toInt() }
    private fun at10(d: Day): Long = Calendar.getInstance().apply { clear(); set(d.year, d.month - 1, d.day, 10, 0, 0) }.timeInMillis

    /** overhaul: six months before the due date and on the day, 10 in the morning; dates that have passed are shown in the app instead */
    fun overhaul(ws: List<Watch>, now: Long): String {
        val out = JSONArray()
        for (w in ws) {
            val s = serviceOf(w, Day.of(now)) ?: continue
            fun add(key: String, d: Day, body: String) { val t = at10(d); if (t > now) out.put(JSONObject().put("id", hash(w.id + key)).put("at", t).put("title", tx("오버홀 시기")).put("body", body)) }
            add("s", s.due.plusMonths(-6), tx("{0}: 오버홀 권장 시기까지 6개월 남았습니다.", w.name))
            add("d", s.due, tx("{0}: 오버홀 권장 시기({1}년)가 되었습니다.", w.name, s.years))
        }
        return out.toString()
    }

    /** the lunchtime question, with buttons for the three watches worn most */
    fun wear(ws: List<Watch>, wear: List<Worn>, on: Boolean, today: Day): String = JSONObject().put("on", on && ws.isNotEmpty())
        .put("done", if (wear.any { e -> e.day == today && ws.any { it.id == e.wid } }) today.iso else "")
        .put("title", tx("오늘 어떤 시계를 차셨어요?")).put("body", tx("아래 버튼을 누르면 바로 기록됩니다. 다른 시계는 알림을 눌러 앱에서 고르세요."))
        .put("watches", JSONArray(favourites(ws, wear, today, 3).map { JSONObject().put("id", it.id).put("name", it.name) })).toString()
}
