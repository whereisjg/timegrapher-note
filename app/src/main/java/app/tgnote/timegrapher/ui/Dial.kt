package app.tgnote.timegrapher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Watch
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** A drawn dial, shown until the watch has a photo. */
class DialStyle(val key: String, private val label: String, val hi: Color, val lo: Color, val track: Color, val idx: Color, val idxLo: Color, val hand: Color, val handLo: Color, val sec: Color, val sun: Float) { val name get() = tx(label) }

val DIALS = listOf(
    DialStyle("ivory", "아이보리", Color(0xFFFBF6E9), Color(0xFFE3D8BC), Color(0xFF3A2E1A), Color(0xFFBFA46C), Color(0xFF86703F), Color(0xFFBFA46C), Color(0xFF7F6838), Color(0xFF2F4F86), 0.10f),
    DialStyle("black", "블랙", Color(0xFF333335), Color(0xFF0E0E10), Color(0xFFE9E4D6), Color(0xFFE6D6A6), Color(0xFFA8915A), Color(0xFFE6D6A6), Color(0xFFA8915A), Color(0xFFC96A4A), 0.09f),
    DialStyle("white", "화이트", Color(0xFFFFFFFF), Color(0xFFE6E4DC), Color(0xFF26262A), Color(0xFF5B5C62), Color(0xFF2F3034), Color(0xFF4A4B52), Color(0xFF232428), Color(0xFFB0432F), 0.08f),
    DialStyle("blue", "블루", Color(0xFF46699F), Color(0xFF14294F), Color(0xFFF2F2F2), Color(0xFFF1F1EE), Color(0xFFB4BAC6), Color(0xFFF1F1EE), Color(0xFFB4BAC6), Color(0xFFD98A63), 0.16f),
    DialStyle("green", "그린", Color(0xFF487F63), Color(0xFF15352A), Color(0xFFEDE8D5), Color(0xFFEDE4C2), Color(0xFFB3A676), Color(0xFFEDE4C2), Color(0xFFB3A676), Color(0xFFD7AE62), 0.15f),
    DialStyle("champagne", "샴페인", Color(0xFFEEDDB3), Color(0xFFC6AC73), Color(0xFF3A2E1A), Color(0xFF8F7440), Color(0xFF5E4A22), Color(0xFF6A5328), Color(0xFF40300F), Color(0xFF7A2E1E), 0.16f),
)
fun dialOf(key: String) = DIALS.find { it.key == key } ?: DIALS[0]

private val B0 = Color(0xFFD9C595); private val B1 = Color(0xFFA38A58); private val B2 = Color(0xFF77623A); private val B3 = Color(0xFF574626)   // satin brass, light to dark

/** The watch face in a 100 × 100 space. [fine]: minute track and all the small parts (from about 80 dp on). */
private fun DrawScope.face(d: DialStyle, fine: Boolean, crown: Boolean) {
    val c = Offset(50f, 50f)
    if (crown) {
        drawRoundRect(Brush.verticalGradient(listOf(B2, B0, B1, B3), 45.6f, 54.4f), Offset(97.2f, 45.6f), Size(4.2f, 8.8f), androidx.compose.ui.geometry.CornerRadius(1.1f))
        for (i in 0 until 6) drawLine(B3.copy(alpha = 0.55f), Offset(97.8f, 46.7f + i * 1.32f), Offset(101f, 46.7f + i * 1.32f), 0.32f)
    }
    // case: brushed ring, dark gap, chamfer turned the other way
    drawCircle(Brush.linearGradient(listOf(B0, B1, B2, B1), Offset(18f, 10f), Offset(82f, 92f)), 49.4f, c)
    drawCircle(B3.copy(alpha = 0.55f), 49.2f, c, style = Stroke(0.4f))
    drawCircle(B3, 45.5f, c)
    drawCircle(Brush.linearGradient(listOf(B2, B1, B0), Offset(20f, 14f), Offset(80f, 88f)), 45.1f, c)
    drawCircle(lerp(d.lo, Color.Black, 0.45f), 43.4f, c)
    // dial: a soft light from the upper left and a satin sunburst
    drawCircle(Brush.radialGradient(0f to d.hi, 0.62f to lerp(d.hi, d.lo, 0.5f), 1f to d.lo, center = Offset(40f, 36f), radius = 58f), 42.9f, c)
    val s = Color.White.copy(alpha = d.sun); val z = Color.White.copy(alpha = 0f); val k = Color.Black.copy(alpha = d.sun * 0.55f)
    drawCircle(Brush.sweepGradient(0f to z, 0.07f to k, 0.14f to z, 0.21f to s, 0.28f to z, 0.36f to k, 0.45f to z, 0.52f to k, 0.61f to z, 0.68f to s, 0.76f to z, 0.86f to k, 1f to z, center = c), 42.9f, c)
    drawCircle(Brush.radialGradient(0.86f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.16f), center = c, radius = 42.9f), 42.9f, c)
    if (fine) {
        drawCircle(d.track.copy(alpha = 0.55f), 40.9f, c, style = Stroke(0.28f))
        for (i in 0 until 60) rotate(i * 6f, c) { drawLine(d.track.copy(alpha = if (i % 5 == 0) 0.95f else 0.6f), Offset(50f, 9.1f), Offset(50f, if (i % 5 == 0) 12.2f else 11f), if (i % 5 == 0) 0.6f else 0.32f) }
    }
    // applied batons: one side catches the light
    val top = if (fine) 14f else 10.5f; val len = if (fine) 8.4f else 9.5f; val w = if (fine) 1.05f else 1.6f
    fun baton(x: Float, len: Float) {
        drawRect(Color.Black.copy(alpha = 0.22f), Offset(x - w + 0.35f, top + 0.5f), Size(2 * w, len))
        drawRect(d.idx, Offset(x - w, top), Size(w, len)); drawRect(d.idxLo, Offset(x, top), Size(w, len))
    }
    for (i in 0 until 12) rotate(i * 30f, c) { if (i == 0) { baton(50f - w * 1.45f, len); baton(50f + w * 1.45f, len) } else baton(50f, if (i % 3 == 0 || !fine) len else len - 1.4f) }
    hand(304.5f, 23f, if (fine) 2.5f else 3.2f, d, c); hand(51.5f, 35.5f, if (fine) 2.1f else 2.7f, d, c)
    if (fine) rotate(217f, c) {
        drawLine(Color.Black.copy(alpha = 0.18f), Offset(50.5f, 60.6f), Offset(50.5f, 13f), 0.5f)
        drawLine(d.sec, Offset(50f, 60f), Offset(50f, 12.4f), 0.5f); drawLine(d.sec, Offset(50f, 60.5f), Offset(50f, 54f), 1.3f, StrokeCap.Round)
        drawCircle(d.sec, 1.9f, c)
    }
    drawCircle(d.handLo, if (fine) 1.1f else 2.2f, c)
}
/** faceted hand: light half, dark half, thin shadow */
private fun DrawScope.hand(deg: Float, len: Float, half: Float, d: DialStyle, c: Offset) = rotate(deg, c) {
    fun side(x: Float) = Path().apply { moveTo(50f, 50f - len); lineTo(50f + x, 50f - len * 0.16f); lineTo(50f + x * 0.5f, 54.6f); lineTo(50f, 54.6f); close() }
    translate(0.6f, 0.9f) { drawPath(side(-half), Color.Black.copy(alpha = 0.17f)); drawPath(side(half), Color.Black.copy(alpha = 0.17f)) }
    drawPath(side(-half), d.hand); drawPath(side(half), d.handLo)
}

private val faces = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 60 }
/** drawn once per colour and size, so lists and the calendar scroll smoothly */
private fun faceImage(d: DialStyle, px: Int, fine: Boolean, crown: Boolean): ImageBitmap = faces.getOrPut("${d.key} $px $fine $crown") {
    val img = ImageBitmap(px, px)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(img), Size(px.toFloat(), px.toFloat())) {
        scale(px / 100f, Offset.Zero) { if (crown) scale(0.955f, Offset(1f, 50f)) { face(d, fine, true) } else face(d, fine, false) }
    }
    img
}

/** a dial as an image of so many pixels (result picture) */
fun dialImage(key: String, px: Int): ImageBitmap = faceImage(dialOf(key), px, true, false)

/** set by the platform: JPEG, PNG or WebP bytes → image */
var decodeImage: (ByteArray) -> ImageBitmap? = { null }
private val photos = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 40 }
@OptIn(ExperimentalEncodingApi::class)
fun photoOf(dataUrl: String): ImageBitmap? = if (dataUrl.isEmpty()) null else photos[dataUrl] ?: try { decodeImage(Base64.decode(dataUrl.substringAfter(',')))?.also { photos[dataUrl] = it } } catch (e: Exception) { null }

@Composable
fun Dial(key: String, size: Dp, modifier: Modifier = Modifier, crown: Boolean = false) {
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(8)
    Image(remember(key, px, crown) { faceImage(dialOf(key), px, size >= 76.dp, crown) }, null, modifier.size(size), contentScale = ContentScale.FillBounds)
}

/** a watch: its photo in a brass ring, or a drawn dial */
@Composable
fun WatchPic(w: Watch?, size: Dp, modifier: Modifier = Modifier, crown: Boolean = false) = PhotoOrDial(w?.photo ?: "", w?.dial ?: "ivory", size, modifier, crown)

@Composable
fun PhotoOrDial(photo: String, dial: String, size: Dp, modifier: Modifier = Modifier, crown: Boolean = false) {
    val img = remember(photo) { photoOf(photo) }
    if (img == null) { Dial(dial, size, modifier, crown); return }
    val ring = (size * 0.022f).coerceIn(1.dp, 5.dp)
    Box(modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(Brush.linearGradient(listOf(B0, B1, B2, B1), Offset(r * 0.4f, r * 0.2f), Offset(r * 1.6f, r * 1.9f)), r)
        }
        Image(img, null, Modifier.fillMaxSize().padding(ring).clip(CircleShape), contentScale = ContentScale.Crop)
    }
}

/** How the watch lies in each position: seen from the front with that hour at the floor, or lying flat seen from the side. */
@Composable
fun PosPic(pos: Pos, size: Dp, color: Color, accent: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val u = this.size.width / 40f; val st = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    scale(u, Offset.Zero) {
        val s = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color.copy(alpha = 0.45f), Offset(5f, 37f), Offset(35f, 37f), 1.2f, StrokeCap.Round)
        if (pos.flat) {
            val up = pos == Pos.UP
            // case seen at an angle: the face (hands) or the case back (ring) on top
            val y = 22f
            val side = Path().apply { moveTo(6.5f, y); lineTo(6.5f, y + 6.5f); cubicTo(6.5f, 36.6f, 33.5f, 36.6f, 33.5f, y + 6.5f); lineTo(33.5f, y) }
            drawPath(side, color, style = s)
            drawOval(color, Offset(6.5f, y - 7.5f), Size(27f, 15f), style = s)
            if (up) {
                drawOval(accent.copy(alpha = 0.20f), Offset(9.4f, y - 5.6f), Size(21.2f, 11.2f))
                drawLine(accent, Offset(20f, y), Offset(14.6f, y - 2.4f), 1.7f, StrokeCap.Round); drawLine(accent, Offset(20f, y), Offset(26.2f, y - 3f), 1.7f, StrokeCap.Round)
            } else {
                drawOval(color.copy(alpha = 0.5f), Offset(11.4f, y - 4.6f), Size(17.2f, 9.2f), style = Stroke(1.1f))
                for (a in listOf(20f, 140f, 260f)) { val r = Math.toRadians(a.toDouble()); drawCircle(color, 0.75f, Offset(20f + 11f * kotlin.math.cos(r).toFloat(), y + 5.9f * kotlin.math.sin(r).toFloat())) }
            }
        } else rotate(when (pos) { Pos.H12 -> 180f; Pos.H3 -> 90f; Pos.H9 -> -90f; else -> 0f }, Offset(20f, 19.5f)) {
            val c = Offset(20f, 19.5f)
            for (x in listOf(15.2f, 24.8f)) { drawLine(color, Offset(x, 8.4f), Offset(x, 5f), 2f, StrokeCap.Round); drawLine(color, Offset(x, 30.6f), Offset(x, 34f), 2f, StrokeCap.Round) }
            drawLine(color, Offset(33.4f, 17.9f), Offset(33.4f, 21.1f), 2.4f, StrokeCap.Round)
            drawCircle(accent.copy(alpha = 0.14f), 11.4f, c); drawCircle(color, 11.6f, c, style = s)
            drawLine(accent, c, Offset(15.4f, 16.6f), 1.9f, StrokeCap.Round); drawLine(accent, c, Offset(26.2f, 14.4f), 1.6f, StrokeCap.Round)
            drawLine(color, Offset(20f, 9.9f), Offset(20f, 12f), 1.4f)
        }
    }
}
