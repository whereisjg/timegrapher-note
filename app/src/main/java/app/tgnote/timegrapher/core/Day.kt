package app.tgnote.timegrapher.core

import java.util.TimeZone

/** A calendar day, counted from 1970-01-01 (java.time needs Android 8, the app runs from Android 7). */
@JvmInline
value class Day(val n: Int) : Comparable<Day> {
    // year * 10000 + month * 100 + day
    private val civil: Int get() {
        val z = n + 719468
        val era = Math.floorDiv(z, 146097)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val m = if (mp < 10) mp + 3 else mp - 9
        return (yoe + era * 400 + (if (m <= 2) 1 else 0)) * 10000 + m * 100 + doy - (153 * mp + 2) / 5 + 1
    }
    val year: Int get() = civil / 10000
    val month: Int get() = civil / 100 % 100
    val day: Int get() = civil % 100
    /** 0 = Sunday … 6 = Saturday */
    val weekday: Int get() = Math.floorMod(n + 4, 7)
    val iso: String get() = civil.let { "%04d-%02d-%02d".format(java.util.Locale.US, it / 10000, it / 100 % 100, it % 100) }

    override fun compareTo(other: Day) = n.compareTo(other.n)
    operator fun minus(o: Day) = n - o.n
    operator fun plus(days: Int) = Day(n + days)

    /** The same day of another month; the 31st becomes the last day of a shorter month. */
    fun plusMonths(k: Int): Day {
        val m0 = year * 12 + month - 1 + k
        val y = Math.floorDiv(m0, 12); val m = Math.floorMod(m0, 12) + 1
        return of(y, m, minOf(day, daysIn(y, m)))
    }
    val firstOfMonth: Day get() = this + (1 - day)

    companion object {
        fun of(y: Int, m: Int, d: Int): Day {
            val yy = if (m <= 2) y - 1 else y
            val era = Math.floorDiv(yy, 400)
            val yoe = yy - era * 400
            val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
            return Day(era * 146097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719468)
        }
        fun daysIn(y: Int, m: Int) = of(if (m == 12) y + 1 else y, if (m == 12) 1 else m + 1, 1) - of(y, m, 1)
        /** "2026-12-22", or null for anything that is not a real date */
        fun parse(s: String?): Day? {
            val p = Regex("(\\d{4})-(\\d{2})-(\\d{2})").matchEntire(s ?: return null)?.groupValues ?: return null
            val y = p[1].toInt(); val m = p[2].toInt(); val d = p[3].toInt()
            return if (y >= 1 && m in 1..12 && d in 1..daysIn(y, m)) of(y, m, d) else null
        }
        /** the local day of a time stamp */
        fun of(ts: Long, tz: TimeZone = TimeZone.getDefault()) = Day(Math.floorDiv(ts + tz.getOffset(ts), 86_400_000L).toInt())
        /** whole months from a to b */
        fun months(a: Day, b: Day) = (b.year - a.year) * 12 + b.month - a.month - if (b.day < a.day) 1 else 0
    }
}
