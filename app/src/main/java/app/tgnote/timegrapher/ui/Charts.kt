package app.tgnote.timegrapher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.fix
import app.tgnote.timegrapher.core.tick
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.engine.Tg
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** 1, 2, 5, 10 … near x */
fun niceStep(x: Double): Double { val p = 10.0.pow(floor(log10(x))); val m = x / p; return (if (m < 1.5) 1.0 else if (m < 3.5) 2.0 else if (m < 7.5) 5.0 else 10.0) * p }

private fun DrawScope.text(tm: TextMeasurer, s: String, st: TextStyle, c: Color, x: Float, y: Float, ax: Float = 0.5f, ay: Float = 0.5f) {
    val l = tm.measure(s, st, softWrap = false, maxLines = 1); drawText(l, c, Offset((x - l.size.width * ax).coerceIn(0f, max(0f, size.width - l.size.width)), y - l.size.height * ay))
}

class Dot(val ts: Long, val v: Double, val hollow: Boolean = false)

/**
 * One measured value over time. Touching or dragging picks the nearest measurement ([onPick] gets its index, the caller
 * shows its values); vertical scrolling of the page keeps working.
 */
@Composable
fun Trend(dots: List<Dot>, picked: Int, label: (Double) -> String, modifier: Modifier = Modifier, zero: Boolean = false, minSpan: Double = 4.0, height: Dp = 178.dp, onPick: (Int) -> Unit) {
    val c = Ui.c; val tm = rememberTextMeasurer(); val st = Ui.t.tiny; val desc = tx("변화 그래프")
    if (dots.isEmpty()) return
    val t0 = dots.first().ts; val t1 = max(dots.last().ts, t0 + 1)
    val lo0 = dots.minOf { it.v }; val hi0 = dots.maxOf { it.v }; val mid = (lo0 + hi0) / 2; val half = max((hi0 - lo0) / 2 * 1.18, minSpan / 2); val lo = mid - half; val hi = mid + half
    val step = niceStep((hi - lo) / 3.4); val marks = generateSequence(ceil(lo / step) * step) { it + step }.takeWhile { it <= hi }.map { (if (abs(it) < step / 1e6) 0.0 else it).let { v -> v to label(v) } }.toList()
    val wide = marks.map { tm.measure(it.second, st, softWrap = false).size }   // the numbers get the room they need, also in large type
    val (left, line) = with(LocalDensity.current) { wide.maxOf { it.width }.toDp() + 8.dp to wide[0].height.toDp() }; val right = 12.dp; val bottom = line + 8.dp; val top = 10.dp
    fun fx(t: Long) = if (dots.size == 1) 0.5f else ((t - t0).toDouble() / (t1 - t0)).toFloat()
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = desc }.pointerInput(dots) {
        fun at(x: Float) { val f = (x - left.toPx()) / (size.width - left.toPx() - right.toPx()); onPick(dots.indices.minBy { abs(fx(dots[it].ts) - f) }) }
        awaitEachGesture {
            val d = awaitFirstDown(); at(d.position.x)
            val s = awaitHorizontalTouchSlopOrCancellation(d.id) { ch, _ -> ch.consume() } ?: return@awaitEachGesture
            at(s.position.x); horizontalDrag(s.id) { at(it.position.x); it.consume() }
        }
    }) {
        val L = left.toPx(); val W = size.width - L - right.toPx(); val T = top.toPx(); val H = size.height - T - bottom.toPx()
        fun x(t: Long) = L + fx(t) * W
        fun y(v: Double) = T + ((hi - v) / (hi - lo) * H).toFloat()
        for ((v, s) in marks) {
            val z = zero && v == 0.0
            drawLine(if (z) c.faint else c.line, Offset(L, y(v)), Offset(L + W, y(v)), if (z) 1.3.dp.toPx() else 1.dp.toPx(), pathEffect = if (z) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null)
            text(tm, s, st, c.muted, L - 8.dp.toPx(), y(v), 1f)
        }
        val yb = size.height - line.toPx() / 2; val d0 = Day.of(t0); val d1 = Day.of(t1)
        if (d0 == d1) text(tm, d0.tick, st, c.muted, L + W / 2, yb) else {
            text(tm, d0.tick, st, c.muted, L, yb, 0f); text(tm, d1.tick, st, c.muted, L + W, yb, 1f)
            if (d1 - d0 >= 2 && dots.size > 2) text(tm, Day.of(t0 + (t1 - t0) / 2).tick, st, c.muted, L + W / 2, yb)
        }
        if (picked in dots.indices) x(dots[picked].ts).let { drawLine(c.faint, Offset(it, T), Offset(it, T + H), 1.dp.toPx()) }
        val p = Path(); dots.forEachIndexed { i, d -> if (i == 0) p.moveTo(x(d.ts), y(d.v)) else p.lineTo(x(d.ts), y(d.v)) }
        drawPath(p, c.gold, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        // with many points only the picked one is marked
        val gap = W / max(1, dots.size - 1); val r = 4.dp.toPx()
        dots.forEachIndexed { i, d ->
            val o = Offset(x(d.ts), y(d.v)); val on = i == picked
            if (on || gap > 9.dp.toPx() || dots.size == 1) { val k = if (on) 1.45f else 1f
                drawCircle(c.surface, r * k + 2.dp.toPx(), o); drawCircle(c.gold, r * k, o); if (d.hollow) drawCircle(c.surface, r * k * 0.5f, o) }
        }
    }
}

/** upright bars with rounded tops; the value above, the name below */
@Composable
fun Bars(items: List<Pair<String, Int>>, modifier: Modifier = Modifier, height: Dp = 132.dp, desc: String = "") {
    val c = Ui.c; val tm = rememberTextMeasurer(); val st = Ui.t.tiny; val top = max(1, items.maxOfOrNull { it.second } ?: 1)
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = desc + " " + items.joinToString { "${it.first} ${it.second}" } }) {
        val w = size.width / items.size; val b = size.height - 22.dp.toPx(); val t = 20.dp.toPx(); val bw = minOf(w * 0.56f, 24.dp.toPx())
        drawLine(c.line, Offset(0f, b), Offset(size.width, b), 1.dp.toPx())
        items.forEachIndexed { i, (s, n) ->
            val x = w * (i + 0.5f); val h = (b - t) * n / top
            if (n > 0) { val r = CornerRadius(4.dp.toPx()); drawPath(Path().apply { addRoundRect(RoundRect(Rect(x - bw / 2, b - max(h, 3.dp.toPx()), x + bw / 2, b), r, r, CornerRadius.Zero, CornerRadius.Zero)) }, if (i == items.lastIndex) c.fill else c.brass.copy(alpha = 0.6f))
                text(tm, "$n", st, c.muted, x, b - max(h, 3.dp.toPx()) - 9.dp.toPx()) }
            text(tm, s, st, if (i == items.lastIndex) c.ink else c.muted, x, b + 12.dp.toPx())
        }
    }
}

/** the ticks against an ideal watch: rising = gaining; two lines apart = beat error */
@Composable
fun Trace(r: Tg.Result, modifier: Modifier = Modifier) {
    val c = Ui.c; val tm = rememberTextMeasurer(); val st = Ui.t.tiny; val desc = tx("시간에 따른 틱 위치 그래프")
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = desc }) {
            if (r.trace.isEmpty()) return@Canvas
            val L = 40.dp.toPx(); val R = 8.dp.toPx(); val B = 22.dp.toPx(); val T = 8.dp.toPx(); val W = size.width - L - R; val H = size.height - T - B
            val x1 = max(r.dur, r.trace.maxOf { it.t }); val a = r.trace.minOf { it.y }; val b = r.trace.maxOf { it.y }; val mid = (a + b) / 2; val half = max((b - a) / 2 * 1.15, 2.0)
            fun x(t: Double) = L + (t / x1 * W).toFloat()
            fun y(v: Double) = T + ((mid + half - v) / (2 * half) * H).toFloat()
            val s = niceStep(2 * half / 4); var v = ceil((mid - half) / s) * s
            while (v <= mid + half) { drawLine(c.line, Offset(L, y(v)), Offset(L + W, y(v)), 1.dp.toPx()); text(tm, if (abs(v) < s / 1e6) "0" else fix(v, if (s < 1) 1 else 0).replace('-', '−'), st, c.muted, L - 7.dp.toPx(), y(v), 1f); v += s }
            val q = niceStep(x1 / 4); var t = 0.0
            while (t <= x1 + 1e-6) { text(tm, fix(t, 0) + "s", st, c.muted, x(t), size.height - 9.dp.toPx()); t += q }
            text(tm, "ms", st, c.faint, 0f, T + 2.dp.toPx(), 0f)
            for (p in r.trace) drawCircle(if (p.odd == 1) c.toc else c.tic, if (r.trace.size < 80) 3.4.dp.toPx() else 2.dp.toPx(), Offset(x(p.t), y(p.y)))
        }
        Row(Modifier.padding(top = 8.dp, start = 4.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Key(c.tic, tx("틱")); Key(c.toc, tx("톡")); T(tx("위로 기울면 빠름"), Ui.t.tiny, Ui.c.muted) }
    }
}
@Composable
private fun Key(c: Color, s: String) = Row(verticalAlignment = Alignment.CenterVertically) { Canvas(Modifier.size(9.dp)) { drawCircle(c) }; GapW(6.dp); T(s, Ui.t.tiny, Ui.c.muted) }

/** the average tick: first small sound (unlock) to the last loud one (drop) = lift time, which gives the amplitude */
@Composable
fun TickShape(r: Tg.Result, modifier: Modifier = Modifier) {
    val s = r.shape ?: return; val c = Ui.c; val tm = rememberTextMeasurer(); val st = Ui.t.tiny; val desc = tx("평균 틱 소리 파형"); val u = tx("언락"); val d = tx("드롭")
    Canvas(modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = desc }) {
        val B = 20.dp.toPx(); val T = 22.dp.toPx(); val n = s.sm.size; val m = s.sm.max(); val ms = 1000 / s.sr
        fun x(j: Double) = (j / (n - 1) * size.width).toFloat()
        fun y(v: Double) = T + ((1 - (v - s.base) / (if (m > s.base) m - s.base else 1.0)) * (size.height - T - B)).toFloat()
        val base = y(s.base); val lift = s.start >= 0 && s.drop > s.start && r.liftMs != null
        if (lift) drawRect(c.brass.copy(alpha = 0.14f), Offset(x(s.start.toDouble()), T), androidx.compose.ui.geometry.Size(x(s.drop.toDouble()) - x(s.start.toDouble()), base - T))
        drawLine(c.line, Offset(0f, base), Offset(size.width, base), 1.dp.toPx())
        val p = Path(); for (j in 0 until n) { val v = max(s.sm[j], s.base); if (j == 0) p.moveTo(x(0.0), y(v)) else p.lineTo(x(j.toDouble()), y(v)) }
        val f = Path().apply { addPath(p); lineTo(size.width, base); lineTo(0f, base); close() }
        drawPath(f, c.gold.copy(alpha = 0.10f)); drawPath(p, c.gold, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))
        if (lift) for ((j, t) in listOf(s.start to u, s.drop to d)) { val q = x(j.toDouble()); drawLine(c.ink.copy(alpha = 0.55f), Offset(q, T), Offset(q, base), 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))); text(tm, t, st, c.ink, q, 9.dp.toPx()) }
        val pre = s.pre * ms; var k = -floor(pre / 5) * 5
        while (k + pre < n * ms) { val q = x((k + pre) / ms); if (q > 14.dp.toPx() && q < size.width - 14.dp.toPx()) text(tm, fix(k, 0).replace("-", "−") + if (k == 0.0) " ms" else "", st, c.muted, q, size.height - 8.dp.toPx()); k += 5 }
    }
}
