package app.tgnote.timegrapher.logic

import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.data.Worn

/** One month of the collection: what was measured and worn, and how each watch did against its own usual values before that month. */
class Monthly(val month: Day, watches: List<Watch>, log: List<Rec>, wear: List<Worn>, today: Day) {
    /** a watch in the position it was measured in most; [was] = the average before the month, null = nothing to compare with */
    class Line(val watch: Watch, val pos: String, val now: Average, val was: Average?) {
        val rate: Double? get() = was?.let { now.rate - it.rate }
        val amp: Double? get() = was?.amp?.let { a -> now.amp?.minus(a) }
    }
    private val next: Day = month.plusMonths(1)
    private val until: Day = minOf(today + 1, next)
    private fun inside(d: Day) = d >= month && d < until
    val running = today >= month && today < next

    private val recs: List<Pair<Day, Rec>> = log.map { Day.of(it.ts) to it }.filter { it.first < until }
    val measured: Int = recs.count { it.first >= month }
    private val worn: List<Worn> = wear.filter { w -> inside(w.day) && watches.any { it.id == w.wid } }
    val days: Int = worn.distinctBy { it.day }.size
    val ranking: List<Pair<Watch, Int>> = worn.groupingBy { it.wid }.eachCount().let { c -> watches.mapNotNull { w -> c[w.id]?.let { w to it } } }.sortedByDescending { it.second }

    private val past: Map<Watch, List<Pair<Day, Rec>>> = watches.associateWith { w -> recs.filter { it.second.wid == w.id } }
    private val seen = watches.filter { w -> past.getValue(w).any { it.first >= month } }
    val watchesMeasured: Int = seen.size
    val lines: List<Line> = seen.mapNotNull { w ->
        val (before, now) = past.getValue(w).filter { countable(it.second) }.partition { it.first < month }
        val a = before.map { it.second }; val b = now.map { it.second }
        // a position with a past says more than one measured for the first time; then the one measured most, then latest
        val pos = b.groupBy { it.pos }.entries.maxWithOrNull(compareBy({ e -> a.any { it.pos == e.key } }, { Pos.of(it.key) != null }, { it.value.size }, { it.value.last().ts }))?.key ?: return@mapNotNull null
        average(b, pos)?.let { Line(w, pos, it, average(a, pos)) }
    }

    /** unlike its usual self at the end of the month */
    val health: List<Pair<Watch, Health>> = seen.mapNotNull { w -> healthOf(past.getValue(w).map { it.second })?.let { w to it } }
    val service: List<Pair<Watch, Service>> = watches.mapNotNull { w -> serviceOf(w, until + -1)?.takeIf { it.state != Due.OK }?.let { w to it } }
    /** has been measured before, but not in this month */
    val missed: List<Watch> = watches.filter { w -> w !in seen && past.getValue(w).isNotEmpty() }

    companion object {
        /** first and last month there is something to tell about; null = no records at all */
        fun range(log: List<Rec>, wear: List<Worn>, today: Day): ClosedRange<Day>? = listOfNotNull(log.minOfOrNull { Day.of(it.ts) }, wear.minOfOrNull { it.day }).minOrNull()?.firstOfMonth?.takeIf { it <= today }?.rangeTo(today.firstOfMonth)
        /** in its first week a month has little to say yet: the finished one before it is shown */
        fun start(range: ClosedRange<Day>, today: Day): Day = range.endInclusive.plusMonths(-1).takeIf { today.day <= 7 && it >= range.start } ?: range.endInclusive
    }
}
