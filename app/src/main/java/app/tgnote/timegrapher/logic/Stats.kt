package app.tgnote.timegrapher.logic

import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Watch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Measurements with less than this signal-to-noise ratio stay out of the comparison with the watch's own past and of the shared statistics. */
const val SNR_MIN = 50

fun median(a: List<Double>): Double { if (a.isEmpty()) return Double.NaN; val s = a.sorted(); val n = s.size; return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2 }
private fun mad(a: List<Double>): Double { val m = median(a); return 1.4826 * median(a.map { abs(it - m) }) }

// ---- averages ----

/** Mean of the last (up to) five measurements in one position; ± is their spread, or the measurement's own ± when there is one only. */
class Average(val pos: String, val n: Int, val total: Int, val rate: Double, val spread: Double?, val amp: Double?, val be: Double?)

fun average(recs: List<Rec>, pos: String): Average? {
    val all = recs.filter { it.pos == pos }
    val l = all.filter { !it.moved }.ifEmpty { all }.takeLast(5)   // one minute wobbles by a few tenths; a watch that was moved says nothing
    if (l.isEmpty()) return null
    val m = l.sumOf { it.rate } / l.size
    val sd = if (l.size > 1) sqrt(l.sumOf { (it.rate - m) * (it.rate - m) } / (l.size - 1)) else l[0].rateErr
    return Average(pos, l.size, all.size, m, sd, l.mapNotNull { it.amp }.mean(), l.mapNotNull { it.be }.mean())
}
private fun List<Double>.mean() = if (isEmpty()) null else sum() / size

/** the watch at a glance: the average in the position measured last */
fun headline(recs: List<Rec>): Average? = recs.lastOrNull()?.let { average(recs, it.pos) }

/** one average per position, in the usual order of the positions */
fun byPosition(recs: List<Rec>): List<Average> =
    recs.map { it.pos }.distinct().sortedBy { p -> Pos.of(p)?.ordinal ?: 99 }.mapNotNull { average(recs, it) }

// ---- changes against the watch's own past ----

enum class Sign { RECHECK, WIND, FASTER, RATE, BEAT, AMP, FADING }
/** [strong]: seen twice in a row and worth a check-up; otherwise only worth another look */
class Health(val sign: Sign, val strong: Boolean, val was: Double = 0.0, val now: Double = 0.0)

fun countable(r: Rec) = !r.moved && !(r.snr != null && r.snr < SNR_MIN)

/**
 * Compares a watch's latest measurements with its own usual values in the same position. Not a verdict on the watch: a
 * sudden change (magnetised, knocked, running down) is pointed out as advice, and only when two in a row agree. A rate
 * that moved together with a lower amplitude is first of all a mainspring that has run down: said at once.
 */
fun healthOf(all: List<Rec>): Health? {
    val recs = all.filter(::countable)
    val pos = recs.lastOrNull()?.pos ?: return null
    val same = recs.filter { it.pos == pos }
    val base = same.dropLast(2)
    if (base.size >= 5) {
        val mR = median(base.map { it.rate }); val tR = max(8.0, 4 * mad(base.map { it.rate }))
        val mB = median(base.mapNotNull { it.be })
        val amps = base.mapNotNull { it.amp }; val mA = median(amps); val tA = max(40.0, if (amps.size > 2) 4 * mad(amps) else 0.0)
        fun low(e: Rec) = e.amp != null && !mA.isNaN() && e.amp < mA - tA
        fun kind(e: Rec): Sign? { val d = e.rate - mR
            return when {
                abs(d) > tR -> if (d >= 10 && !low(e)) Sign.FASTER else Sign.RATE
                e.be != null && !mB.isNaN() && e.be > max(2.5 * mB, mB + 0.6) -> Sign.BEAT
                low(e) -> Sign.AMP
                else -> null
            }
        }
        val r1 = same.last(); val k = kind(r1); val again = k != null && kind(same[same.size - 2]) == k
        if (!again && k != Sign.BEAT && r1.amp != null && !mA.isNaN() && r1.amp <= mA - 20 && abs(r1.rate - mR) >= 2) return Health(Sign.WIND, false, mA, r1.amp)
        if (k != null) return when {
            !again -> Health(Sign.RECHECK, false)
            k == Sign.BEAT -> Health(k, true, mB, r1.be!!)
            k == Sign.AMP -> Health(k, false, mA, r1.amp!!)
            else -> Health(k, true, mR, r1.rate)
        }
    }
    // slow loss of amplitude over months (oil ageing): the first two months against the last two, same position only,
    // because lying flat runs some 30° higher than standing
    val wa = same.filter { it.amp != null }
    if (wa.isNotEmpty() && wa.last().ts - wa.first().ts >= 90 * DAY) {
        val early = wa.filter { it.ts - wa.first().ts < 60 * DAY }.map { it.amp!! }; val late = wa.filter { wa.last().ts - it.ts < 60 * DAY }.map { it.amp!! }
        val drop = median(early) - median(late)
        if (early.size >= 3 && late.size >= 3 && drop >= 30) return Health(Sign.FADING, false, median(early), median(late))
    }
    return null
}
private const val DAY = 86_400_000L

// ---- overhaul ----

enum class Due { OK, SOON, OVER }
/** [months] left until [due], or passed since when [state] is OVER; [part] of the interval gone, 0–1 */
class Service(val base: Day, val due: Day, val years: Int, val part: Float, val months: Int, val state: Due)

/** The clock starts at the last overhaul, else at the date in the warranty card, else at the purchase. */
val Watch.serviceBase: Day? get() = service ?: stamp ?: bought

fun serviceOf(w: Watch, today: Day): Service? {
    val base = w.serviceBase ?: return null
    if (base > today) return null
    val due = base.plusMonths(w.svcYears * 12)
    val left = if (today <= due) Day.months(today, due) else Day.months(due, today)
    val state = if (today > due) Due.OVER else if (left < 6 || due <= today.plusMonths(6)) Due.SOON else Due.OK
    return Service(base, due, w.svcYears, ((today - base).toFloat() / (due - base)).coerceIn(0f, 1f), left, state)
}
