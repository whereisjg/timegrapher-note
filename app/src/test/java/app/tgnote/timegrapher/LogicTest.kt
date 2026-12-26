package app.tgnote.timegrapher

import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.Lang
import app.tgnote.timegrapher.data.*
import app.tgnote.timegrapher.engine.Tg
import app.tgnote.timegrapher.logic.*
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class LogicTest {
    private val today = Day.of(2026, 12, 22)
    @Before fun assets() { Catalog.load(asset("catalog.json")); Lang.load(asset("i18n.json")); Lang.code = "ko" }
    private fun rec(n: Int, rate: Double, pos: Pos = Pos.UP, amp: Double? = 290.0, be: Double? = 0.1, moved: Boolean = false) = Rec(1_790_000_000_000 + n * 86_400_000L, "w", "시계", pos.key, rate, 0.1, amp, be, 28800, 200, moved)

    @Test fun averages() {
        val l = listOf(rec(0, 90.0), rec(1, 1.0), rec(2, 2.0), rec(3, 3.0), rec(4, 4.0), rec(5, 5.0), rec(6, 70.0, moved = true), rec(7, -3.0, Pos.H6))
        val a = average(l, Pos.UP.key)!!; assertEquals(3.0, a.rate, 1e-9); assertEquals(5, a.n); assertEquals(7, a.total); assertEquals(1.5811, a.spread!!, 1e-3)
        assertEquals(-3.0, headline(l)!!.rate, 0.0); assertEquals(0.1, headline(l)!!.spread!!, 0.0); assertEquals(listOf(Pos.UP.key, Pos.H6.key), byPosition(l).map { it.pos }); assertNull(headline(emptyList()))
    }

    @Test fun health() {
        val base = List(6) { rec(it, 5.0 + it % 2) }
        assertNull(healthOf(base)); assertEquals(Sign.RECHECK, healthOf(base + rec(7, 25.0))!!.sign)
        assertEquals(Sign.FASTER, healthOf(base + rec(7, 25.0) + rec(8, 26.0))!!.sign); assertEquals(Sign.RATE, healthOf(base + rec(7, -25.0) + rec(8, -26.0))!!.sign)
        assertEquals(Sign.AMP, healthOf(base + rec(7, 5.0, amp = 200.0) + rec(8, 5.0, amp = 210.0))!!.sign); assertEquals(Sign.BEAT, healthOf(base + rec(7, 5.0, be = 2.0) + rec(8, 5.0, be = 2.0))!!.sign)
        assertNull(healthOf(base + rec(7, 25.0, moved = true)))
        // run down: the Khaki Field of 2026-12-26, 9 minutes before and after winding
        val khaki = List(6) { rec(it, 2.6 + it % 2, amp = 287.0) }; val low = rec(7, 6.19, amp = 259.0)
        assertEquals(Sign.WIND, healthOf(khaki + low)!!.sign); assertNull(healthOf(khaki + low + rec(8, 2.82, amp = 282.0)))
        assertNull(healthOf(khaki + rec(7, 3.0, amp = 259.0))); assertNull(healthOf(khaki + rec(7, 6.19, amp = 280.0)))
        assertEquals(Sign.WIND, healthOf(khaki + rec(7, 14.0, amp = 240.0))!!.sign); assertEquals(Sign.RATE, healthOf(khaki + rec(7, 14.0, amp = 240.0) + rec(8, 14.0, amp = 240.0))!!.sign)
    }

    @Test fun service() {
        fun w(s: String) = Watch("w", "시계", service = Day.parse(s))
        assertNull(serviceOf(Watch("w", "시계"), today)); assertNull(serviceOf(w("2027-01-01"), today))
        assertEquals(Due.OK, serviceOf(w("2024-01-01"), today)!!.state)
        assertEquals(Due.OK, serviceOf(w("2022-06-23"), today)!!.state); assertEquals(Due.SOON, serviceOf(w("2022-06-22"), today)!!.state)   // six months before, the day of the reminder
        assertEquals(Due.SOON, serviceOf(w("2021-12-22"), today)!!.state); assertEquals(Due.OVER, serviceOf(w("2021-12-21"), today)!!.state)
        assertEquals(12, serviceOf(w("2020-12-10"), today)!!.months)
        val a = org.json.JSONArray(Alerts.overhaul(listOf(w("2022-08-01"), w("2020-01-01")), today.n * 86_400_000L)); assertEquals(2, a.length()); assertTrue(a.getJSONObject(0).getLong("at") < a.getJSONObject(1).getLong("at"))
    }

    @Test fun measureReminder() {
        val sun = Day.of(2026, 12, 20); assertEquals(0, sun.weekday); val now = today.n * 86_400_000L + 12 * 3_600_000L
        fun r(d: Day, id: String) = rec(0, 1.0).copy(ts = d.n * 86_400_000L + 43_200_000L, wid = id)
        val ws = listOf(Watch("a", "가"), Watch("b", "나"), Watch("c", "안 잰 것"))
        fun plan(log: List<Rec>, weeks: Int = 2, since: Day? = null) = org.json.JSONArray(Alerts.measure(ws, log, weeks, since, now)).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map { Day.of(it.getLong("at")) to it.getString("body") }
        assertTrue(plan(emptyList()).isEmpty()); assertTrue(plan(listOf(r(today, "a")), 0).isEmpty()); assertTrue(plan(listOf(r(today, "c0"))).isEmpty())
        val a = plan(listOf(r(sun, "a"))); assertEquals(listOf(14, 28, 42), a.map { it.first - sun }); assertEquals("가: 잰 지 14일 지났습니다. 지난번과 같은 자세로 재 보세요.", a[0].second)   // three times, then no more
        val b = plan(listOf(r(sun, "a"), r(sun + -9, "b"))); assertTrue(b.all { it.first.weekday == 0 }); assertTrue(b.zipWithNext().all { (x, y) -> y.first - x.first >= 14 }); assertEquals("나 외 1개: 잰 지 2주가 넘었습니다. 지난번과 같은 자세로 재 보세요.", b.first { "외" in it.second }.second)
        assertTrue(plan(listOf(r(today + -200, "a"))).isEmpty()); assertEquals(listOf(5, 19, 33), plan(listOf(r(today + -200, "a")), since = today).map { it.first - today })   // long ago: counted from the day it was switched on
    }

    @Test fun monthly() {
        val ws = listOf(Watch("a", "가"), Watch("b", "나", service = Day.of(2021, 12, 1)), Watch("c", "다")); val nov = Day.of(2026, 11, 1)
        fun r(d: Day, id: String, rate: Double, pos: Pos = Pos.UP, amp: Double? = 290.0, snr: Int = 200) = rec(0, rate, pos, amp).copy(ts = d.n * 86_400_000L + 43_200_000L, wid = id, snr = snr)
        val log = listOf(r(Day.of(2026, 9, 3), "c", 1.0), r(Day.of(2026, 10, 1), "a", 2.0), r(Day.of(2026, 10, 9), "a", 4.0), r(Day.of(2026, 11, 1), "a", 6.0, amp = 280.0), r(Day.of(2026, 11, 30), "a", 8.0, amp = 280.0), r(Day.of(2026, 11, 30), "a", 99.0, snr = 10), r(Day.of(2026, 11, 5), "b", -1.0, Pos.H6), r(Day.of(2026, 12, 1), "a", 50.0))
        val wear = listOf(Worn(Day.of(2026, 10, 31), "a"), Worn(Day.of(2026, 11, 2), "b"), Worn(Day.of(2026, 11, 3), "b"), Worn(Day.of(2026, 11, 4), "a"), Worn(Day.of(2026, 11, 5), "gone"))
        val m = Monthly(nov, ws, log, wear, today); assertFalse(m.running); assertEquals(4, m.measured); assertEquals(2, m.watchesMeasured); assertEquals(3, m.days); assertEquals(listOf("b" to 2, "a" to 1), m.ranking.map { it.first.id to it.second })
        assertEquals(listOf("a", "b"), m.lines.map { it.watch.id }); m.lines[0].let { assertEquals(7.0, it.now.rate, 1e-9); assertEquals(4.0, it.rate!!, 1e-9); assertEquals(-10.0, it.amp!!, 1e-9) }; assertNull(m.lines[1].rate)
        assertEquals(listOf("c"), m.missed.map { it.id }); assertEquals(listOf("b"), m.service.map { it.first.id }); assertTrue(m.health.isEmpty())
        val d = Monthly(Day.of(2026, 12, 1), ws, log, wear, today); assertTrue(d.running); assertEquals(1, d.measured)
        val range = Monthly.range(log, wear, today)!!; assertEquals(Day.of(2026, 9, 1), range.start); assertEquals(Day.of(2026, 12, 1), Monthly.start(range, today)); assertEquals(nov, Monthly.start(range, Day.of(2026, 12, 7))); assertNull(Monthly.range(emptyList(), emptyList(), today))
    }

    @Test fun wear() {
        val ws = listOf(Watch("a", "가", price = 1000), Watch("b", "나"), Watch("w1797000000000", "새것"))
        val log = (0..99).map { Worn(today + -it, if (it % 10 == 0) "b" else "a") }.sortedBy { it.day } + Worn(today, "지운 시계")
        val s = WearStats(ws, log, today, 30)
        assertEquals(listOf(27, 3, 0), s.ranking.map { it.second }); assertEquals(30, s.total); assertFalse(s.early)
        assertTrue(s.rarely.isNotEmpty() && s.rarely.all { it.first.watch.id != "a" && it.first.watch.id != "b" }); assertEquals(1000.0 / 90, s.cost[0].second!!, 1e-9); assertEquals(22, s.months.last().second)
        assertEquals("a", favourites(ws, log, today, 1)[0].id); assertEquals(0, idleOf(ws[0].copy(id = "b"), log, today)!!.days)
        val p = JSONObject(Alerts.wear(ws, log.dropLast(1).filter { it.day != today } + Worn(today, "지운 시계"), true, today)); assertEquals("", p.getString("done")); assertEquals(3, p.getJSONArray("watches").length())
        assertTrue(WearStats(ws, emptyList(), today, 0).empty)
    }

    /** ticks of a made-up watch: tick and tock differ in loudness, quiet noise */
    private fun ticks(bph: Int, sec: Int, tock: Double, from: Double = 0.0, sr: Int = 48000): ShortArray {
        val x = ShortArray(sec * sr); val r = Random(3); val p = sr * 3600.0 / bph
        for (i in x.indices) x[i] = (r.nextDouble(-20.0, 20.0)).toInt().toShort()
        var n = 0; while (true) { val t = from * sr + n * p; if (t + 500 >= x.size) break; for (k in 0 until 400) { val i = t.toInt() + k; x[i] = (x[i] + 6000 * (if (n % 2 == 1) tock else 1.0) * exp(-k / 60.0) * sin(2 * PI * 5000 * k / sr)).toInt().toShort() }; n++ }
        return x
    }
    private fun run(l: Live, x: ShortArray) { var i = 0; val c = ShortArray(4800); while (i + 4800 <= x.size && !l.full) { x.copyInto(c, 0, i, i + 4800); l.feed(c, 4800); i += 4800 } }

    @Test fun beatOfTheWatch() {
        for (bph in listOf(36000, 28800, 25200, 21600, 19800, 18000, 14400)) for (tock in listOf(1.0, 0.45)) for (known in listOf(true, false)) {
            val per = ArrayList<Double>(); val l = Live(48000, if (known) bph else null, 60) { _, p -> per += p }
            run(l, ticks(bph, 12, tock, 2.0))
            assertTrue("$bph $tock $known ${l.start}", l.start in 90_000..(if (known) 110_000 else 300_000)); assertFalse(l.late)
            assertTrue("$bph $tock $known", per.count { abs(it - 3_600_000.0 / bph) < 0.01 } > 0.9 * per.size && per.size > 20)
        }
        val quiet = Live(48000, 28800, 60); run(quiet, ShortArray(48000 * 11) { (it % 7).toShort() }); assertTrue(quiet.late); assertTrue(quiet.start > 0)
        assertEquals(12.5, Live.needs(28800), 1e-9); assertEquals(16.5, Live.needs(null), 1e-9); assertEquals(16.5, Live.needs(21600), 1e-9)
    }

    /** a knocking watch: 3.5 % fast, uneven, with a second sound near half a beat */
    @Test fun knocking() {
        fun watch(bph: Int, fast: Double, knock: Double, sec: Int = 30): FloatArray {
            val sr = 48000; val r = Random(5); val x = FloatArray(sec * sr) { (r.nextDouble(-1.0, 1.0) * 0.002).toFloat() }; val p = 3600.0 / bph / fast; var t = 0.05
            fun put(at: Double, a: Double) { val i = (at * sr).toInt(); for (k in 0 until 400) x[i + k] += (a * exp(-k / 60.0) * sin(2 * PI * 6000 * k / sr)).toFloat() }
            while (t + 0.3 < sec) { put(t, 0.1); if (knock > 0) put(t + 0.48 * p, knock * r.nextDouble(0.5, 1.2)); t += p * (if (knock > 0) r.nextDouble(0.98, 1.02) else 1.0) }
            return x
        }
        for (bph in listOf(21600, 28800)) for (set in listOf(bph, null)) {
            assertTrue("$bph $set", Tg.knocks(watch(bph, 1.035, 0.08), 48000, set)); assertFalse("$bph $set", Tg.knocks(watch(bph, 1.0, 0.0), 48000, set))
            assertFalse("only fast $bph $set", Tg.knocks(watch(bph, 1.035, 0.0), 48000, set)); assertFalse(Tg.knocks(watch(bph, 1.035, 0.08, 10), 48000, set))
        }
        assertFalse(Tg.knocks(FloatArray(48000 * 20), 48000, null))
    }

    @Test fun wav() {
        val x = ShortArray(100_001) { (it * 37 % 60000 - 30000).toShort() }; val o = ByteArrayOutputStream(); Wav.write(o, x, 44100)
        val s = Wav.read(o.toByteArray(), 60)!!; assertEquals(44100, s.sr); assertEquals(x.size, s.x.size); assertTrue(x.indices.all { s.x[it] == x[it] / 32768f })
        assertEquals(44100, Wav.read(o.toByteArray(), 1)!!.x.size); assertNull(Wav.read(ByteArray(100), 60)); assertNull(Wav.read("RIFF".toByteArray(), 60))
    }

    @Test fun sharing() = runBlocking {
        val dir = File(System.getProperty("java.io.tmpdir"), "wn-share-${System.nanoTime()}"); val s = Store(dir); val sent = ArrayList<Pair<String, String>>(); var answer = "true"
        val sh = Share(s, CoroutineScope(Dispatchers.Default)) { fn, b -> synchronized(sent) { sent += fn to b }; if (answer == "offline") throw java.io.IOException() else answer }
        s.put(Watch("w", "시계", model = "tudor-black-bay-58", mov = "mt54|28800|")); s.add(rec(0, 5.123)); s.add(rec(1, 4.0, moved = true)); s.add(rec(2, 400.0, amp = 500.0, be = 20.0)); s.add(rec(3, 3.0, amp = 500.0).copy(snr = 30)); s.add(rec(4, 2.0, amp = 400.0))
        sh.offer(s.log[0]); delay(100); assertTrue(sent.isEmpty())                       // off: nothing leaves the phone
        assertEquals(2, sh.switch(true)); delay(300)
        assertEquals(2, sent.size); val b = JSONObject(sent[0].second); assertEquals("mt54", b.getString("p_movement")); assertEquals("flat", b.getString("p_cls")); assertEquals(5.12, b.getDouble("p_rate"), 1e-6); assertEquals("tudor-black-bay-58", b.getString("p_model"))
        assertTrue(JSONObject(sent[1].second).isNull("p_amp")); assertFalse(sent[0].second.contains("시계")); assertEquals(listOf(true, false, false, false, true), s.log.map { it.shared }); assertTrue(s.settings.queue.isEmpty())
        answer = "false"; val r = rec(9, 1.0); s.add(r); repeat(4) { if (it == 0) sh.offer(r) else sh.flush(); delay(100) }; assertEquals(4, s.settings.queue[0].tries); sh.flush(); delay(100); assertTrue(s.settings.queue.isEmpty())
        answer = "offline"; val q = rec(10, 1.0); s.add(q); sh.offer(q); delay(100); assertEquals(0, s.settings.queue[0].tries); assertNull(sh.forget())
        sh.switch(false); assertTrue(s.settings.queue.isEmpty()); val n = sent.size; sh.offer(rec(11, 1.0)); sh.flush(); delay(50); assertEquals(n, sent.size)
    }

    /** a record moved to the watch it was really measured with */
    @Test fun recordOfAnotherWatch() = runBlocking {
        val r = Rec(1, "a", "가", "다이얼 위", 3.0, amp = 300.0, be = 0.1, bph = 21600, snr = 400, la = 50.0); val b = Watch("b", "나", la = 52.0, mov = "h50|21600|52"); val n = r.of(b)
        assertEquals(listOf("b", "나", 52.0, 0.1), listOf(n.wid, n.watch, n.la, n.be)); assertEquals(312.0, n.amp!!, 1e-9); assertNull(r.of(b.copy(la = 38.0)).amp); assertNull(r.copy(amp = 365.0).of(b).amp); assertEquals(300.0, r.copy(la = null).of(b).amp!!, 0.0)
        assertEquals(312.0, r.copy(la = null).of(b, 50.0).amp!!, 1e-9); r.copy(la = null).of(b, 36.0).let { assertNull(it.amp); assertNull(it.be) }   // saved before version 13
        val s = Store(File(System.getProperty("java.io.tmpdir"), "wn-move-${System.nanoTime()}")); val sent = ArrayList<String>(); var on = false
        val sh = Share(s, CoroutineScope(Dispatchers.Default)) { _, body -> if (!on) throw java.io.IOException(); synchronized(sent) { sent += body }; "true" }
        s.put(Watch("a", "가", mov = "mt54|28800|")); s.put(b); s.set { it.copy(share = true) }; s.add(r); sh.offer(r); delay(100); s.update(1) { it.of(b) }; on = true; sh.again(s.log[0]); delay(200)
        assertEquals(1, sent.size); assertEquals("h50", JSONObject(sent[0]).getString("p_movement")); assertTrue(s.log[0].shared)
        s.add(r.copy(ts = 2)); sh.offer(s.log[1]); delay(100); assertEquals(1, sent.size); assertTrue(s.settings.queue.isEmpty())   // 21,600 is no reading of a 28,800 movement
    }
}
