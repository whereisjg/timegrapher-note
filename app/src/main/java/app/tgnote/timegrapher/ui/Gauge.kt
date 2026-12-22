package app.tgnote.timegrapher.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import app.tgnote.timegrapher.core.tx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** end of the scale for a rate: ±10 s/d, wider only when the watch needs it */
fun gaugeSpan(rate: Double?): Int = if (rate == null) 10 else listOf(10, 30, 60, 120, 300).firstOrNull { abs(rate) <= it } ?: 600

/** Half-dial: the needle shows seconds a day; the gold bands are the COSC (−4…+6) and METAS (0…+5) ranges. */
@Composable
fun Gauge(rate: Double?, modifier: Modifier = Modifier, faint: Boolean = false, animate: Boolean = true) {
    val span = gaugeSpan(rate); val c = Ui.c; val tm = rememberTextMeasurer(); val num = Ui.t.numXs
    val to = ((rate ?: -span * 1.0) / span).coerceIn(-1.04, 1.04).toFloat()
    val v by animateFloatAsState(to, if (animate) spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow) else spring(stiffness = 1e6f))
    val label = rate?.let { tx("오차 계기판") + " " + app.tgnote.timegrapher.core.rateText(it) } ?: tx("오차 계기판")
    Canvas(modifier.aspectRatio(W / H).semantics { contentDescription = label }) { scale(size.width / W, Offset.Zero) { gauge(span, if (rate == null) null else v, faint, c, tm, num) } }
}
const val W = 320f; private const val H = 172f

/** in a 320 × 172 space */
fun DrawScope.gauge(span: Int, at: Float?, faint: Boolean, c: Palette, tm: TextMeasurer, num: TextStyle) {
    val o = Offset(160f, 158f); val R = 138f
    fun p(f: Float, r: Float): Offset { val a = PI * (1 - (f + 1) / 2.0); return Offset(o.x + (r * cos(a)).toFloat(), o.y - (r * sin(a)).toFloat()) }
    fun arc(f0: Float, f1: Float, r: Float, color: Color, w: Float) = drawArc(color, 180 + (f0 + 1) * 90, (f1 - f0) * 90, false, Offset(o.x - r, o.y - r), Size(2 * r, 2 * r), style = Stroke(w))
    // brushed brass rim
    drawArc(Brush.linearGradient(listOf(c.brass, c.brassEdge, c.brass), Offset(20f, 20f), Offset(300f, 150f)), 180f, 180f, false, Offset(o.x - R - 5, o.y - R - 5), Size(2 * R + 10, 2 * R + 10), style = Stroke(5f))
    arc(-1f, 1f, R + 8.2f, c.brassEdge.copy(alpha = 0.45f), 0.6f)
    if (span <= 30) { arc(-4f / span, 6f / span, R - 7, c.brass.copy(alpha = 0.26f), 10f); arc(0f, 5f / span, R - 7, c.brass.copy(alpha = 0.55f), 10f) }
    val step = span / 10f; val minor = if (span == 10) 2 else 1
    for (i in -10 * minor..10 * minor) {
        val f = i / (10f * minor); val big = i % (5 * minor) == 0; val mid = i % minor == 0
        drawLine(c.ink.copy(alpha = if (big) 0.95f else if (mid) 0.7f else 0.35f), p(f, R), p(f, R - if (big) 14f else if (mid) 8.5f else 5f), if (big) 1.7f else if (mid) 0.95f else 0.7f)
    }
    for (i in listOf(-10, -5, 0, 5, 10)) {
        val v = (i * step).roundToInt(); val s = if (v > 0) "+$v" else if (v < 0) "−${-v}" else "0"
        // measured in real pixels, drawn in the scaled space
        val l = tm.measure(s, num.copy(fontSize = 13.sp)); val k = 1 / density; val q = p(i / 10f, R - 28)
        translate(q.x - l.size.width * k / 2, q.y - l.size.height * k / 2) { scale(k, Offset.Zero) { drawText(l, c.muted) } }
    }
    if (at != null) {
        val ang = at * 90f; val a = if (faint) 0.45f else 1f
        val needle = Path().apply { moveTo(o.x, o.y - R + 13); lineTo(o.x + 2.7f, o.y - 8); lineTo(o.x + 1.7f, o.y + 14); lineTo(o.x - 1.7f, o.y + 14); lineTo(o.x - 2.7f, o.y - 8); close() }
        translate(1.4f, 2.2f) { rotate(ang, o) { drawPath(needle, Color.Black.copy(alpha = 0.13f * a)) } }
        rotate(ang, o) {
            drawPath(needle, c.ink.copy(alpha = a))
            drawLine(c.bg.copy(alpha = 0.35f * a), Offset(o.x, o.y - R + 26), Offset(o.x, o.y - 14), 0.5f)
        }
    }
    drawCircle(Brush.linearGradient(listOf(c.brass, c.brassEdge), Offset(o.x - 6, o.y - 7), Offset(o.x + 6, o.y + 7)), 7.6f, o); drawCircle(c.brassEdge, 7.6f, o, style = Stroke(0.7f)); drawCircle(c.ink, 2.2f, o)
}
