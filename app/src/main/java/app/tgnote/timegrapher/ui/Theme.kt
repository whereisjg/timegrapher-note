package app.tgnote.timegrapher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tgnote.timegrapher.core.Lang
import kotlin.random.Random

/** Matte catalogue look: warm paper with a fine grain, satin brass (no shine), serif titles and numbers. */
@Immutable
class Palette(
    val dark: Boolean, val bg: Color, val surface: Color, val raised: Color, val ink: Color, val muted: Color, val faint: Color, val line: Color,
    val brass: Color, val brassEdge: Color, val fill: Color, val onFill: Color, val gold: Color, val tint: Color,
    val tic: Color, val toc: Color, val ok: Color, val warn: Color, val bad: Color, val okBg: Color, val warnBg: Color, val badBg: Color,
)
val Light = Palette(false, Color(0xFFF1EADB), Color(0xFFFAF6EB), Color(0xFFFFFCF5), Color(0xFF2B2117), Color(0xFF6B604D), Color(0xFFA0947C), Color(0xFFE0D6BF),
    Color(0xFFA38A58), Color(0xFF8A7448), Color(0xFF86703F), Color(0xFFFFFBF0), Color(0xFF76602F), Color(0xFFEFE5CD),
    Color(0xFF2B6CA3), Color(0xFFB85A28), Color(0xFF2E6B4A), Color(0xFF8A5A12), Color(0xFF9C3B2B), Color(0xFFE4ECDC), Color(0xFFF5E7C9), Color(0xFFF4DFD5))
private val Dark = Palette(true, Color(0xFF151310), Color(0xFF1E1B17), Color(0xFF27231D), Color(0xFFEFE6D3), Color(0xFFABA08B), Color(0xFF7A705E), Color(0xFF353029),
    Color(0xFFB39A66), Color(0xFF8F7A4C), Color(0xFFB39A66), Color(0xFF17120A), Color(0xFFCDB580), Color(0xFF2F2A1F),
    Color(0xFF4E97C9), Color(0xFFD07A4C), Color(0xFF7DBA92), Color(0xFFD7AE62), Color(0xFFE08A78), Color(0xFF1F2B23), Color(0xFF302817), Color(0xFF36221D))

private val LocalPalette = staticCompositionLocalOf { Light }
private val LocalSerif = staticCompositionLocalOf<FontFamily> { FontFamily.Serif }
private val LocalBreaks = staticCompositionLocalOf { LineBreak.Heading }

/** colours and type of the app: Ui.c.brass, Ui.t.title … */
object Ui {
    val c: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current
    val t: Type @Composable get() { val s = LocalSerif.current; val b = LocalBreaks.current; val code = Lang.code; return remember(s, b, code) { Type(s, b, code) } }
}

class Type(serif: FontFamily, private val breaks: LineBreak, code: String) {
    private val lang = LocaleList(if (code == "zh") "zh-Hans" else code)   // the right shapes of Chinese characters, the right line breaks
    // The bundled serif has Korean and Latin only; Japanese and Chinese titles use the phone's own serif, numbers always the bundled one.
    private val words = if (code == "ja" || code == "zh") FontFamily.Serif else serif
    private fun s(size: Float, line: Float, w: FontWeight, f: FontFamily = FontFamily.Default, spacing: Float = 0f) = TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = w, fontFamily = f, letterSpacing = spacing.sp, localeList = lang,
        lineBreak = breaks, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    val huge = s(66f, 72f, FontWeight.Medium, serif, -1f)
    val big = s(40f, 46f, FontWeight.Medium, serif, -0.5f)
    val num = s(22f, 28f, FontWeight.Medium, serif)
    val numS = s(17f, 22f, FontWeight.Medium, serif)
    val numXs = s(13f, 17f, FontWeight.Medium, serif)
    val screen = s(27f, 34f, FontWeight.SemiBold, words)
    val name = s(22f, 29f, FontWeight.SemiBold, words)
    val title = s(18f, 25f, FontWeight.SemiBold, words)
    val row = s(16f, 22f, FontWeight.SemiBold, words)
    val body = s(15.5f, 23f, FontWeight.Normal)
    val bodyB = s(15.5f, 22f, FontWeight.SemiBold)
    val button = s(16.5f, 22f, FontWeight.SemiBold)
    val label = s(13.5f, 19f, FontWeight.Medium)
    val small = s(13f, 19f, FontWeight.Normal)
    val tiny = s(12f, 16f, FontWeight.Medium)
    val mark = s(12f, 16f, FontWeight.SemiBold, serif, 2.4f)
}

/** [breaks]: how lines are broken; Android passes the rule that keeps Korean words whole */
@Composable
fun AppTheme(serif: FontFamily, breaks: LineBreak, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Dark else Light
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.fill, onPrimary = c.onFill, primaryContainer = c.tint, onPrimaryContainer = c.ink, secondary = c.gold, onSecondary = c.onFill, secondaryContainer = c.tint, onSecondaryContainer = c.ink,
        background = c.bg, onBackground = c.ink, surface = c.surface, onSurface = c.ink, surfaceVariant = c.tint, onSurfaceVariant = c.muted, surfaceContainer = c.surface, surfaceContainerLow = c.surface,
        surfaceContainerHigh = c.raised, surfaceContainerHighest = c.tint, surfaceTint = Color.Transparent, outline = c.faint, outlineVariant = c.line, error = c.bad, inverseSurface = c.ink, inverseOnSurface = c.bg, inversePrimary = c.brass,
    )
    CompositionLocalProvider(LocalPalette provides c, LocalSerif provides serif, LocalBreaks provides breaks) {
        val t = Ui.t
        MaterialTheme(scheme, typography = Typography(bodyLarge = t.body, bodyMedium = t.body, labelLarge = t.button)) {
            CompositionLocalProvider(LocalContentColor provides c.ink, LocalTextStyle provides t.body, content = content)
        }
    }
}

/** What scrolls fades out at the lower edge, above buttons that stay; the paper behind is not painted over. */
fun Modifier.fadeBelow(h: Dp = 14.dp): Modifier = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent(); val y = size.height - h.toPx(); drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), y, size.height), Offset(0f, y), Size(size.width, h.toPx()), blendMode = BlendMode.DstIn)
}

/** the same at both sides, for what is swiped inside a column */
fun Modifier.fadeSides(w: Dp = 28.dp): Modifier = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent(); val k = w.toPx() / size.width; drawRect(Brush.horizontalGradient(0f to Color.Transparent, k to Color.Black, 1f - k to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** the page: paper colour with a fine grain, drawn once */
@Composable
fun Modifier.paper(): Modifier { val c = Ui.c; return background(c.bg).background(if (c.dark) darkGrain else lightGrain) }
private val lightGrain by lazy { grain(false) }
private val darkGrain by lazy { grain(true) }
private fun grain(dark: Boolean): ShaderBrush {
    val n = 180; val img = ImageBitmap(n, n); val g = Canvas(img); val r = Random(4)
    for (k in 0 until 6) g.drawRawPoints(PointMode.Points, FloatArray(5200) { r.nextFloat() * n }, Paint().apply {
        color = (if (dark) Color(0xFFE6D9B3) else if (k % 3 == 2) Color.White else Color(0xFF5A4829)).copy(alpha = if (dark) 0.022f + 0.006f * k else if (k % 3 == 2) 0.16f else 0.03f + 0.008f * k); strokeWidth = 1f
    })
    return ShaderBrush(ImageShader(img, TileMode.Repeated, TileMode.Repeated))
}
