package app.tgnote.timegrapher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The beats of the watch on their way to the screen. The microphone thread calls [heard]; each beat is shown 200 ms after
 * it sounded, so the rhythm is the watch's own and not that of the audio buffers.
 */
class Beats {
    private class Beat(val at: Long, val per: Long)
    private val coming = ConcurrentLinkedQueue<Beat>()
    private var last: Beat? = null; private var dir = 1
    private val ring = ArrayDeque<Long>()

    fun heard(behindMs: Double, periodMs: Double) { coming += Beat(System.nanoTime() + ((200 - behindMs) * 1e6).toLong(), (periodMs * 1e6).toLong()) }

    fun step(now: Long) {
        while (true) { val b = coming.peek() ?: break; if (b.at > now) break; coming.poll(); last = b; dir = -dir; ring.addLast(b.at) }
        while (ring.isNotEmpty() && now - ring.first() > RING) ring.removeFirst()
    }
    /** Degrees from the resting place. A tick is the wheel passing the middle: it swings out to one side and back within a beat, then to the other. */
    fun angle(now: Long): Float {
        val b = last ?: return 0f; val t = (now - b.at).toDouble() / b.per
        if (t < 0 || t > 3) return 0f
        return (dir * SWING * sin(PI * t) * if (t < 1) 1.0 else max(0.0, 1 - (t - 1) / 2)).toFloat()
    }
    /** ages of the ripples, 0–1 */
    fun ripples(now: Long): List<Float> = ring.map { ((now - it).toFloat() / RING).coerceIn(0f, 1f) }
    companion object { private const val RING = 1_500_000_000L; const val SWING = 150.0 }
}

/** The balance wheel at work, one ripple per tick. [area] is the size of the ripples, the wheel is 0.42 of it. */
@Composable
fun BalanceWheel(beats: Beats, area: Dp, modifier: Modifier = Modifier) {
    val now = remember { mutableLongStateOf(0L) }; val gold = Ui.c.brass
    LaunchedEffect(beats) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect   // animations are switched off on this phone
        while (true) withFrameNanos { val t = System.nanoTime(); beats.step(t); now.longValue = t }
    }
    Canvas(modifier.size(area)) {
        val t = now.longValue
        for (a in beats.ripples(t)) drawCircle(gold.copy(alpha = 0.55f * (1 - a) * (1 - a)), size.width * (0.2f + 0.3f * a), style = Stroke(1.6f * density))
        wheel(beats.angle(t), size.width * 0.42f)
    }
}

private val DARK = Color(0xFF5C4219)
private fun rad(d: Double) = d * PI / 180

/** Screwed balance with three arms; the rim's light stays put while it turns, the hairspring winds and unwinds with it. */
fun DrawScope.wheel(deg: Float, w: Float) = translate(size.width / 2, size.height / 2) { scale(w / 100f, Offset.Zero) {
    val arm = Brush.horizontalGradient(listOf(Color(0xFFE2C47F), Color(0xFFB8904B), Color(0xFF8E6B2F)), -2f, 2f)
    drawCircle(Color.Black.copy(alpha = 0.10f), 41f, Offset(0.8f, 2.4f), style = Stroke(6.5f))
    rotate(deg, Offset.Zero) {
        for (i in 0 until 3) rotate(i * 120f, Offset.Zero) {
            val p = Path().apply { moveTo(-1.7f, -5.7f); lineTo(-1.5f, -34f); lineTo(1.5f, -34f); lineTo(1.7f, -5.7f); close() }
            drawPath(p, arm); drawPath(p, DARK.copy(alpha = 0.55f), style = Stroke(0.35f))
        }
        for (i in 0 until 16) { val a = rad(11.25 + i * 22.5); val c = Offset((40.8 * cos(a)).toFloat(), (40.8 * sin(a)).toFloat())
            drawCircle(Brush.radialGradient(0f to Color(0xFFFBF0CF), 0.55f to Color(0xFFCFA85F), 1f to Color(0xFF7C5B25), center = Offset(c.x - 0.4f, c.y - 0.5f), radius = 2.7f), 2.1f, c)
            drawCircle(DARK.copy(alpha = 0.7f), 2.1f, c, style = Stroke(0.3f))
            val k = Offset((1.5 * cos(a)).toFloat(), (1.5 * sin(a)).toFloat()); drawLine(DARK, c - k, c + k, 0.45f)
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xFFF4E4B6), Color(0xFFC09A55), Color(0xFF86652C)), Offset(-1.5f, -1.6f), 9.8f), 7f, Offset.Zero); drawCircle(DARK.copy(alpha = 0.6f), 7f, Offset.Zero, style = Stroke(0.35f))
        drawCircle(Color(0xFFB01D3A), 1.05f, Offset(0f, 5.2f))
    }
    // rim: one ring, lit from the upper left
    drawCircle(Brush.linearGradient(0f to Color(0xFFF6E7BC), 0.3f to Color(0xFFD2AC66), 0.62f to Color(0xFF9A7535), 0.85f to Color(0xFFC9A562), 1f to Color(0xFFE8D196), start = Offset(-38f, -38f), end = Offset(38f, 38f)), 36.25f, Offset.Zero, style = Stroke(5.5f))
    for (r in listOf(39f, 33.5f)) drawCircle(DARK.copy(alpha = 0.7f), r, Offset.Zero, style = Stroke(0.45f))
    drawCircle(Color(0x59FFF7DC), 34.3f, Offset.Zero, style = Stroke(0.5f))
    drawArc(Color(0xBFFFFBEA), 195f, 55f, false, Offset(-36.2f, -36.2f), Size(72.4f, 72.4f), style = Stroke(1.1f, cap = StrokeCap.Round)); drawArc(Color(0x59FFFBEA), 20f, 22f, false, Offset(-36.2f, -36.2f), Size(72.4f, 72.4f), style = Stroke(0.8f, cap = StrokeCap.Round))
    // hairspring: the outer end is pinned to the stud, the inner end turns with the staff
    val n = 8 * 30; val sp = Path()
    for (i in 0..n) { val f = i / n.toDouble(); val a = rad(-90 + 8 * 360 * f + deg * (1 - f)); val r = 8.5 + 13 * f; val x = (r * cos(a)).toFloat(); val y = (r * sin(a)).toFloat(); if (i == 0) sp.moveTo(x, y) else sp.lineTo(x, y) }
    sp.quadraticTo(8f, -25f, 15f, -25.5f)
    drawPath(sp, Brush.linearGradient(listOf(Color(0xFF7FA2DA), Color(0xFF2D4C8C), Color(0xFF5677B5)), Offset(-22f, -22f), Offset(22f, 22f)), 0.85f, Stroke(0.55f))
    drawRoundRect(Color(0xFFC09A55), Offset(14.5f, -27.6f), Size(4.2f, 4.2f), CornerRadius(0.9f)); drawRoundRect(DARK.copy(alpha = 0.7f), Offset(14.5f, -27.6f), Size(4.2f, 4.2f), CornerRadius(0.9f), style = Stroke(0.3f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFF4E4B6), Color(0xFFC09A55), Color(0xFF86652C)), Offset(-1f, -1f), 6.4f), 4.6f, Offset.Zero); drawCircle(DARK.copy(alpha = 0.7f), 4.6f, Offset.Zero, style = Stroke(0.35f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF9FB0), Color(0xFFC21F3E), Color(0xFF58091A)), Offset(-0.7f, -0.9f), 3.8f), 2.7f, Offset.Zero); drawCircle(Color.White.copy(alpha = 0.8f), 0.7f, Offset(-0.9f, -1f))
} }
