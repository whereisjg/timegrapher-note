package app.tgnote.timegrapher.logic

import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.data.Worn

fun lastWorn(wear: List<Worn>, wid: String): Day? = wear.lastOrNull { it.wid == wid }?.day

/** Days since a watch was last worn. One never worn counts from the first wear record, or from its registration when that is later. */
class Idle(val watch: Watch, val days: Int, val never: Boolean)

fun idleOf(w: Watch, wear: List<Worn>, today: Day): Idle? {
    val first = wear.firstOrNull()?.day ?: return null
    val last = lastWorn(wear, w.id)
    return Idle(w, today - (last ?: maxOf(first, w.since?.let { Day.of(it) } ?: first)), last == null)
}

/** the watches worn most in the last 60 days first (buttons of the lunchtime question) */
fun favourites(ws: List<Watch>, wear: List<Worn>, today: Day, n: Int): List<Watch> {
    val c = wear.filter { today - it.day in 0..60 }.groupingBy { it.wid }.eachCount()
    return ws.sortedWith(compareByDescending<Watch> { c[it.id] ?: 0 }.thenByDescending { lastWorn(wear, it.id)?.n ?: 0 }).take(n)
}

/** Everything the wear statistics show. [days] = period of the ranking (0 = all); the rest always uses every record. */
class WearStats(watches: List<Watch>, all: List<Worn>, today: Day, days: Int) {
    private val ids = watches.map { it.id }.toSet()
    private val wear = all.filter { it.wid in ids && it.day <= today }
    private fun List<Worn>.count() = groupingBy { it.wid }.eachCount()

    val empty = wear.isEmpty()
    private val period = wear.filter { days == 0 || today - it.day < days }
    val total = period.size
    val ranking: List<Pair<Watch, Int>> = period.count().let { c -> watches.map { it to (c[it.id] ?: 0) }.sortedByDescending { it.second } }

    /** a month of records first: before that nearly every watch looks unused */
    val early = empty || today - wear.first().day < 30
    /** not worn for 60 days, or less than 5 % of the last year's wears */
    val rarely: List<Pair<Idle, Int>> = if (early) emptyList() else {
        val year = wear.filter { today - it.day < 365 }; val c = year.count()
        watches.mapNotNull { w -> idleOf(w, wear, today)?.let { it to (c[w.id] ?: 0) } }
            .filter { (i, n) -> i.days >= 60 || (year.size >= 20 && n < 0.05 * year.size) }.sortedByDescending { it.first.days }
    }
    /** the watch worn most on each weekday, 0 = Sunday */
    val weekdays: List<Pair<Watch, Int>?> = (0..6).map { d ->
        wear.filter { it.day.weekday == d }.count().maxWithOrNull(compareBy({ it.value }, { -watches.indexOfFirst { w -> w.id == it.key } }))
            ?.let { e -> watches.first { it.id == e.key } to e.value }
    }
    /** days with a record in each of the last 12 months, oldest first */
    val months: List<Pair<Day, Int>> = (11 downTo 0).map { k -> today.firstOfMonth.plusMonths(-k) }.map { m -> m to wear.filter { it.day.firstOfMonth == m }.distinctBy { it.day }.size }
    /** price ÷ days worn, dearest first; null = not worn yet */
    val cost: List<Triple<Watch, Double?, Int>> = wear.count().let { c -> watches.filter { it.price > 0 }.map { w -> (c[w.id] ?: 0).let { n -> Triple(w, if (n > 0) w.price.toDouble() / n else null, n) } } }
        .sortedByDescending { it.second ?: Double.MAX_VALUE }
}
