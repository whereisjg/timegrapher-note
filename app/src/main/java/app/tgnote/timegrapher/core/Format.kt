package app.tgnote.timegrapher.core

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** 5.238 → "5.24" (a point in every language, as on a timegrapher) */
fun fix(v: Double, digits: Int): String = String.format(Locale.US, "%.${digits}f", v)

/** Seconds a day with its sign: "+5.24", "−1.35". Rounded first, so a hair below zero is not shown as "−0.00". */
fun rateText(r: Double, digits: Int = 2): String { val s = fix(abs(r), digits); return (if (r < 0 && s.any { it in '1'..'9' }) "−" else "+") + s }
fun ampText(a: Double?) = if (a == null) "—" else "${a.roundToInt()}°"
fun beatText(b: Double?) = if (b == null) "—" else fix(b, 2) + " ms"

/** 21600 → "21,600" / "21.600" by language */
fun intText(n: Number): String = NumberFormat.getIntegerInstance(Lang.locale).format(n.toLong())
fun moneyText(v: Double): String = intText(v.roundToLong())

// ---- dates by language ----
private val UTC = TimeZone.getTimeZone("UTC")
private fun Day.fmt(p: String): String = SimpleDateFormat(p, Lang.locale).apply { timeZone = UTC }.format(Date(n * 86_400_000L))
private fun pick(ko: String, en: String, ja: String, de: String, zh: String) = when (Lang.code) { "ko" -> ko; "ja" -> ja; "de" -> de; "zh" -> zh; else -> en }

val Day.full: String get() = fmt(pick("yyyy년 M월 d일", "MMM d, yyyy", "yyyy年M月d日", "d. MMM yyyy", "yyyy年M月d日"))
val Day.monthTitle: String get() = fmt(pick("yyyy년 M월", "MMMM yyyy", "yyyy年M月", "MMMM yyyy", "yyyy年M月"))
val Day.short: String get() = fmt(pick("M월 d일", "MMM d", "M月d日", "d. MMM", "M月d日"))
val Day.shortWeek: String get() = fmt(pick("M월 d일 (E)", "EEE, MMM d", "M月d日(E)", "EE, d. MMM", "M月d日 EEE"))
val Day.dots: String get() = fmt(pick("yyyy.MM.dd", "MMM d, yyyy", "yyyy.MM.dd", "dd.MM.yyyy", "yyyy.MM.dd"))
val Day.yearMonth: String get() = fmt(pick("yyyy년 M월", "MMM yyyy", "yyyy年M月", "MMM yyyy", "yyyy年M月"))
/** axis label: month and day */
val Day.tick: String get() = fmt(pick("M/d", "MMM d", "M/d", "d.M.", "M/d"))
val Day.weekdayName: String get() = fmt("EEE")
fun timeText(ts: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ts))
/** one-letter weekday names, 0 = Sunday */
val weekLetters: List<String> get() = when (Lang.code) { "ko" -> "일월화수목금토"; "ja" -> "日月火水木金土"; "de" -> "SMDMDFS"; "zh" -> "日一二三四五六"; else -> "SMTWTFS" }.map { it.toString() }
val weekStart: Int get() = if (Lang.code == "de") 1 else 0

/** "3년 8개월", "4개월", "12일": how long since a day */
fun sinceText(from: Day, today: Day): String {
    val mo = Day.months(from, today)
    return if (mo < 1) tx("{0}일", today - from) else monthsText(mo)
}
fun monthsText(m: Int): String = when {
    m < 1 -> tx("1개월 미만")
    m < 12 -> tx("{0}개월", m)
    m % 12 == 0 -> tx("{0}년", m / 12)
    else -> tx("{0}년 {1}개월", m / 12, m % 12)
}
