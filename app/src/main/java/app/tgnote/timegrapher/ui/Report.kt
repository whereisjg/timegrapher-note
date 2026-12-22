package app.tgnote.timegrapher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.ampText
import app.tgnote.timegrapher.core.beatText
import app.tgnote.timegrapher.core.fix
import app.tgnote.timegrapher.core.full
import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.rateText
import app.tgnote.timegrapher.core.timeText
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Watch

/** A measurement as a picture to share or keep. */
@Composable
fun ReportSheet(r: Rec, w: Watch?, onClose: () -> Unit) {
    val m = LocalApp.current; val t = Ui.t; val fonts = LocalFontFamilyResolver.current
    val img = remember(r, w) { report(r, w, t, TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr, 0)) }
    // on a low screen the picture leaves room for the buttons below it
    val most = with(LocalDensity.current) { ((LocalWindowInfo.current.containerSize.height.toDp() - 250.dp) * 0.8f).coerceAtLeast(150.dp) }
    Sheet(tx("결과 이미지"), onClose) {
        Image(img, tx("결과 이미지"), Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 40.dp).widthIn(max = most).fillMaxWidth().aspectRatio(1080f / 1350f).clip(RoundedCornerShape(12.dp)).border(1.dp, Ui.c.line, RoundedCornerShape(12.dp)))
        Row(Modifier.padding(horizontal = 22.dp).padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
            Secondary(tx("저장"), Modifier.weight(1f), Icon.Save) { m.saveImage(img, r.ts) }; Primary(tx("공유"), Modifier.weight(1f), Icon.Share) { m.shareImage(img, r.ts) }
        }
    }
}

private fun report(r: Rec, w: Watch?, t: Type, tm: TextMeasurer): ImageBitmap {
    val W = 1080f; val H = 1350f; val c = Light; val img = ImageBitmap(W.toInt(), H.toInt()); val photo = photoOf(w?.photo ?: "")
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(img), Size(W, H)) {
        /** centred at x, top at y; [fit]: made smaller until it fits, then cut */
        fun text(s: String, st: TextStyle, size: Float, col: Color, y: Float, x: Float = W / 2, fit: Float = 900f): Float {
            var z = size; fun lay() = tm.measure(words(s), st.copy(fontSize = z.sp, lineHeight = (z * 1.25f).sp), TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = fit.toInt()))
            var l = lay(); while (l.hasVisualOverflow && z > size * 0.62f) { z -= 2; l = lay() }
            drawText(l, col, Offset(x - l.size.width / 2f, y)); return y + l.size.height
        }
        drawRect(c.bg); drawRect(c.brass, Offset(34f, 34f), Size(W - 68, H - 68), style = Stroke(3f)); drawRect(c.brass.copy(alpha = 0.55f), Offset(46f, 46f), Size(W - 92, H - 92), style = Stroke(1.2f))
        text("WATCH NOTE", t.mark.copy(letterSpacing = 9.sp), 30f, c.gold, 78f)
        val z = 178; val x0 = (W - z) / 2; val y0 = 138f
        if (photo == null) translate(x0, y0) { drawImage(dialImage(w?.dial ?: "ivory", z)) } else {
            drawCircle(c.brass, z / 2f, Offset(W / 2, y0 + z / 2)); val k = minOf(photo.width, photo.height)
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(W / 2, y0 + z / 2), z / 2f - 5)) }) { drawImage(photo, IntOffset((photo.width - k) / 2, (photo.height - k) / 2), IntSize(k, k), IntOffset(x0.toInt(), y0.toInt()), IntSize(z, z)) }
        }
        text(watchText(r, w), t.name, 54f, c.ink, 332f)
        text(posText(r.pos) + "  ·  " + Day.of(r.ts).full + " " + timeText(r.ts), t.body, 30f, c.muted, 408f)
        val g = 2.05f; translate((W - 320 * g) / 2, 470f) { scale(g, Offset.Zero) { gauge(gaugeSpan(r.rate), (r.rate / gaugeSpan(r.rate)).coerceIn(-1.04, 1.04).toFloat(), false, c, tm, t.numXs) } }
        text(rateText(r.rate), t.huge, 150f, c.ink, 802f)
        text(tx("초/일") + (r.rateErr?.let { "   ± " + fix(it, 2) } ?: ""), t.body, 34f, c.muted, 1004f)
        text(rateSentence(r.rate), t.title, 40f, c.ink, 1066f)
        drawLine(c.line, Offset(110f, 1146f), Offset(W - 110, 1146f), 2f)
        listOf(tx("진폭") to ampText(r.amp), tx("비트 에러") to beatText(r.be), tx("진동수") to (r.bph?.let(::intText) ?: "—")).forEachIndexed { i, (n, v) -> val x = 110 + (W - 220) * (i + 0.5f) / 3; text(v, t.num, 46f, c.ink, 1168f, x, 270f); text(n, t.label, 27f, c.muted, 1232f, x, 270f); if (i > 0) { val q = 110 + (W - 220) * i / 3; drawLine(c.line, Offset(q, 1172f), Offset(q, 1264f), 2f) } }
    }
    return img
}
