package app.tgnote.timegrapher.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Fine line icons on a 24 grid. */
object Icon {
    private fun of(d: String, dots: String = "") = lazy {
        ImageVector.Builder("i", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            if (dots.isNotEmpty()) addPath(addPathNodes(dots.split(' ').joinToString("") { "M" + it.replace(',', ' ') + "h.01" }), stroke = SolidColor(Color.Black), strokeLineWidth = 2.5f, strokeLineCap = StrokeCap.Round)
        }.build()
    }
    private fun circle(x: Double, y: Double, r: Double) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    val Gauge by of("M4.6 17.5A8.8 8.8 0 1 1 19.4 17.5M12 13.4L15.6 8.2M6.3 12.6L7.6 12.8M12 6.3L12 7.6M17.7 12.6L16.4 12.8" + circle(12.0, 14.4, 1.2))
    val Watch by of(circle(12.0, 12.0, 5.8) + "M8.9 6.9L9.6 3H14.4L15.1 6.9M8.9 17.1L9.6 21H14.4L15.1 17.1M12 9.2V12L13.9 13.3M17.8 12H18.8")
    val Calendar by of("M5.5 5.5H18.5A1.5 1.5 0 0 1 20 7V18.5A1.5 1.5 0 0 1 18.5 20H5.5A1.5 1.5 0 0 1 4 18.5V7A1.5 1.5 0 0 1 5.5 5.5ZM4 9.8H20M8.3 3.5V7M15.7 3.5V7M9.2 14.7L11.2 16.6L14.9 12.9")
    val List by of("M9 6.5H20M9 12H20M9 17.5H20", "4.7,6.5 4.7,12 4.7,17.5")
    val More by of("", "5.5,12 12,12 18.5,12")
    val Plus by of("M12 5V19M5 12H19")
    val Minus by of("M5 12H19")
    val Check by of("M5 12.6L9.9 17.4L19.2 7.4")
    val Close by of("M6 6L18 18M18 6L6 18")
    val Back by of("M14.8 5.2L8 12L14.8 18.8")
    val Next by of("M9.4 5.6L15.8 12L9.4 18.4")
    val Down by of("M5.6 9.2L12 15.6L18.4 9.2")
    val Up by of("M5.6 14.8L12 8.4L18.4 14.8")
    val Edit by of("M4.6 19.4L5.6 15.3L16 4.9A1.7 1.7 0 0 1 18.4 4.9L19.1 5.6A1.7 1.7 0 0 1 19.1 8L8.7 18.4ZM14.4 6.5L17.5 9.6")
    val Trash by of("M4.8 7H19.2M9.5 7V4.4H14.5V7M6.8 7L7.6 19.8H16.4L17.2 7M10.3 10.6V16.2M13.7 10.6V16.2")
    val Share by of("M12 14.6V3.8M8.1 7.5L12 3.6L15.9 7.5M7.4 10.8H5.4V20H18.6V10.8H16.6")
    val Save by of("M12 4V14.6M8 10.9L12 14.9L16 10.9M5 19.4H19")
    val Again by of("M19.6 12A7.6 7.6 0 1 1 17.2 6.5M17.7 3.1V7H13.8")
    val Tune by of("M4 7.5H12.8M17.2 7.5H20M4 16.5H6.8M11.2 16.5H20" + circle(15.0, 7.5, 2.1) + circle(9.0, 16.5, 2.1))
    val Help by of(circle(12.0, 12.0, 8.6) + "M9.6 9.5A2.45 2.45 0 1 1 13.2 11.7C12.3 12.2 12 12.7 12 13.7", "12,16.6")
    val Info by of(circle(12.0, 12.0, 8.6) + "M12 11.2V16.4", "12,7.9")
    val Bell by of("M5.6 17H18.4C17.1 15.6 16.7 14.2 16.7 11.4A4.7 4.7 0 0 0 7.3 11.4C7.3 14.2 6.9 15.6 5.6 17ZM10.2 19.7A2 2 0 0 0 13.8 19.7M12 4.4V6.6")
    val Backup by of("M3.8 4.5H20.2V8.6H3.8ZM5 8.6V19.5H19V8.6M12 11.4V16.4M9.6 14.2L12 16.6L14.4 14.2")
    val Globe by of(circle(12.0, 12.0, 8.6) + "M3.4 12H20.6M12 3.4C14.8 6 15.9 8.8 15.9 12S14.8 18 12 20.6C9.2 18 8.1 15.2 8.1 12S9.2 6 12 3.4")
    val Lock by of("M6.4 10.8H17.6V19.6H6.4ZM8.7 10.8V8A3.3 3.3 0 0 1 15.3 8V10.8M12 14.2V16.2")
    val Crown by of("M4.6 18.2L3.6 8.2L8.4 11.4L12 5.4L15.6 11.4L20.4 8.2L19.4 18.2Z")
    val Camera by of("M4 7.8H7.6L9 5.4H15L16.4 7.8H20V18.8H4Z" + circle(12.0, 13.0, 3.3))
    val Image by of("M4 5H20V19H4ZM4.4 16.4L9.2 11.6L12.6 15L15 12.8L19.6 17" + circle(15.4, 8.9, 1.2))
    val Search by of(circle(10.8, 10.8, 6.1) + "M15.4 15.4L20 20")
    val Wave by of("M4 11V13M7.2 8.4V15.6M10.4 4.6V19.4M13.6 8V16M16.8 10V14M20 11V13")
    val Chart by of("M4 4.5V19.5H20M7.4 15L11 10.6L14 13L19 6.8")
    val People by of(circle(9.0, 8.6, 3.0) + "M3.6 18.8C3.6 15.6 6 13.8 9 13.8S14.4 15.6 14.4 18.8M15.2 5.9A3 3 0 0 1 15.2 11.3M17 14.3C19.2 14.9 20.4 16.6 20.4 18.8")
    val Mail by of("M4 6H20V18.4H4ZM4.4 6.6L12 12.8L19.6 6.6")
    val Alert by of("M12 4.4L20.8 19.4H3.2ZM12 10V14.2", "12,16.7")
    val Text by of("M5 6.5H19M5 11H19M5 15.5H13")
    val Mic by of("M12 3.6A2.9 2.9 0 0 1 14.9 6.5V11.3A2.9 2.9 0 0 1 9.1 11.3V6.5A2.9 2.9 0 0 1 12 3.6ZM5.9 11.2A6.1 6.1 0 0 0 18.1 11.2M12 17.4V20.6")
}
