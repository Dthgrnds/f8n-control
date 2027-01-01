package app.liuku

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Theme { BLACK, WHITE, RED }

class Colours(val bg: Color, val panel: Color, val line: Color, val ink: Color, val dim: Color,
              val armed: Color, val pfl: Color, val onMark: Color, val well: Color, val cap: Color,
              val low: Color, val mid: Color, val high: Color, private val channels: List<Color>?) {
    fun channel(n: Int) = channels?.getOrNull(n - 1) ?: ink
}

private val rainbow = listOf(0xFFE24B4A, 0xFFEF7F1A, 0xFFE8C020, 0xFF639922, 0xFF17B0A8, 0xFF378ADD, 0xFF6A5FD0, 0xFFD4537E).map(::Color)

val palettes = mapOf(
    Theme.BLACK to Colours(Color.Black, Color(0xFF15181D), Color(0xFF3A414C), Color(0xFFF3F5F8), Color(0xFF9AA3AF),
        Color(0xFFF0483E), Color(0xFFF2C21A), Color.Black, Color(0xFF000000), Color(0xFFDDE2E9),
        Color(0xFF35B558), Color(0xFFF2C21A), Color(0xFFF0483E), rainbow),
    Theme.WHITE to Colours(Color.White, Color(0xFFF1F3F5), Color(0xFFB4BBC5), Color(0xFF0C0F13), Color(0xFF545D69),
        Color(0xFFD9291E), Color(0xFFF2C21A), Color.Black, Color(0xFFD3D8DE), Color(0xFF2A313B),
        Color(0xFF23963F), Color(0xFFE0A800), Color(0xFFD9291E), rainbow),
    // For darkness: one hue only, so numbers, letters and shapes carry the meaning.
    Theme.RED to Colours(Color.Black, Color(0xFF160202), Color(0xFF4A0C0A), Color(0xFFE5261C), Color(0xFF9C1B15),
        Color(0xFFE5261C), Color(0xFFE5261C), Color.Black, Color(0xFF000000), Color(0xFFB81F17),
        Color(0xFF7A1410), Color(0xFFB81F17), Color(0xFFFF3B2E), null),
)

val LocalColours = staticCompositionLocalOf { palettes.getValue(Theme.BLACK) }
val C: Colours @Composable @ReadOnlyComposable get() = LocalColours.current

/** Drawn for this app on a 24 x 24 grid. */
enum class Glyph(val lines: String, val fill: String = "") {
    EAR("M6 9.5a5 5 0 0 1 10 0c0 3-3 3.7-3.4 6.3S11.500 20.500 9 20.500 6.300 18.500 6.300 17.500M9 10a2 2 0 0 1 4 0c0 1.200-1.500 1.700-1.500 3M18.300 4.500l2.700-1.500M19 9h3.500M18.300 13.500l2.700 1.500"),
    PEN("M18 10V7l-4-4H4v18h7M7 9h6M7 13h4M13.500 20.500l.8-3 6-6 2.200 2.200-6 6z"),
    HALF("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18", "M12 3a9 9 0 0 1 0 18z"),
    GEAR("M12 5.800a6.200 6.200 0 1 0 0 12.400a6.200 6.200 0 0 0 0-12.400M12 9.700a2.300 2.300 0 1 0 0 4.600a2.300 2.300 0 0 0 0-4.600M12 2.500v3.300M12 18.200v3.300M2.500 12h3.300M18.200 12h3.300M5.300 5.300l2.300 2.300M16.400 16.400l2.300 2.300M18.700 5.300l-2.300 2.300M7.600 16.400l-2.300 2.300"),
    SLATE("M3 10.500h18V20.500H3zM3 10.500l-.8-3.700L19.700 2.500l.9 3.700L3 10.500M7.300 5.600l2.300 3.200M12.800 4.200l2.300 3.200"),
    LOCK("M8.300 11V8a3.700 3.700 0 0 1 7.400 0v3", "M5.500 11h13v9.500h-13z"),
    BLUETOOTH("M6.500 7.300l11 9.200L12 21V3l5.500 4.500-11 9.200"),
    BLUETOOTH_OFF("M6.500 7.300l11 9.200L12 21V3l5.500 4.500-11 9.200M3 3l18 18"),
    MIXER("M5.500 3.500v17M12 3.500v17M18.500 3.500v17M3 8.500h5M9.500 15.500h5M16 7h5"),
    MIXER_OFF("M5.500 3.500v17M12 3.500v17M18.500 3.500v17M3 8.500h5M9.500 15.500h5M16 7h5M2.500 2.500l19 19"),
    BATTERY("M2.500 8h16.500v8.500H2.500zM21.500 10.700v3"),
    PHONE("M7 2.500h10v19H7zM10.800 18.300h2.400"),
    SD_CARD("M4 2h11.500l5 5V22H4zM10.700 12.800H8.600a1.450 1.450 0 0 0 0 2.900h.6a1.450 1.450 0 0 1 0 2.900H6.900M13.600 12.800v5.800h1a2.900 2.900 0 0 0 0-5.800z"),
    SD_CARD_1("M4 2h11.500l5 5V22H4zM10.700 12.800H8.600a1.450 1.450 0 0 0 0 2.900h.6a1.450 1.450 0 0 1 0 2.900H6.900M13.600 12.800v5.800h1a2.900 2.900 0 0 0 0-5.800zM10.600 6.300l1.700-1.200V10"),
    SD_CARD_2("M4 2h11.500l5 5V22H4zM10.700 12.800H8.600a1.450 1.450 0 0 0 0 2.900h.6a1.450 1.450 0 0 1 0 2.900H6.900M13.600 12.800v5.800h1a2.900 2.900 0 0 0 0-5.800zM10 6.500a1.650 1.650 0 0 1 3.300 0c0 1.200-3.300 2-3.300 3.500h3.500"),
    CIRCLE("M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16"),
    CROSS("M5 5l14 14M19 5L5 19"),
    PLANE("M12 3v18M12 9l9 5M12 9l-9 5M12 18l3 2.500M12 18l-3 2.500"),
    CAR("M3 16v-4l2.500-5h13l2.500 5v4zM3 12h18M7 16v2.500M17 16v2.500"),
    CLOTH("M8 4L3 7.500l2 4 2-1V20h10v-9.500l2 1 2-4L16 4c-1 2.500-7 2.500-8 0z"),
    BANG("M12 2.500l2 5.500 5.500-2.500-2.500 5.500 5 2-5.500 2 1.500 5.500-5-3-5 3 1.500-5.500L4 13l4-2-3-5.500L10.500 8z"),
    TALK("M4 5h16v10.500h-8L7 20v-4.500H4zM8 9h8M8 12h5"),
    WIND("M3 9h11a3 3 0 1 0-3-3M3 13h15a3 3 0 1 1-3 3M3 17h7"),
    ARROW("M9 5l7 7-7 7"),
    ARROW_BACK("M15 5l-7 7 7 7"),
    BIN("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5"),
    SHARE("M12 15V3.500M8 7.500l4-4 4 4M5 11.500v9h14v-9"),
    QUIET("M2 12h4l1.500-2.500 2.500 5 2.500-5 2.500 5 1.500-2.500H22"),
    FOLDER("M3 6h6l2 2.500h10V19.500H3z"),
    FALSE_TAKE("M3 6h6l2 2.500h10V19.500H3zM9.300 11.500l5.400 5.400M14.700 11.500l-5.400 5.400"),
    PENCIL("M4.500 19.500l1-4.500L16 4.500l3.500 3.500L9 18.500zM13.500 7l3.500 3.500"),
    SWEEP("M2 12c1.500-8 4.500-8 6 0s3.500 8 5 0 2.500-8 3.500 0 1.500 8 2.300 0 1.300-8 2.200 0"),
    SINE_LOW("M2 12c3-9 6-9 10 0s7 9 10 0"),
    SINE("M2 12c1-8 2.500-8 3.500 0s2.500 8 3.500 0 2.500-8 3.500 0 2.500 8 3.500 0 2.500-8 3.500 0"),
    CHECK("M4.500 12.500l5 5L19.500 7"),
    ROW("M3 5v14M5.600 5v14M8.200 5v14M10.800 5v14M13.400 5v14M16 5v14M18.600 5v14M21.200 5v14"),
    GRID("M4 4v6.500M9.300 4v6.500M14.700 4v6.500M20 4v6.500M4 13.500V20M9.300 13.500V20M14.700 13.500V20M20 13.500V20"),
    ARMED("M4 5v14M20 5v14M9.500 17V7h3.300a2.700 2.700 0 0 1 0 5.500H9.500M12.500 12.500l3 4.500"),
    OUTPUTS("M4 9.500h4l5-4.500v14l-5-4.500H4zM16 9a4.300 4.300 0 0 1 0 6M18.500 6.500a8 8 0 0 1 0 11"),
    LOOP("M12 12c-2-3-4-4-6-4a4 4 0 0 0 0 8c2 0 4-1 6-4s4-4 6-4a4 4 0 0 1 0 8c-2 0-4-1-6-4"),
    BLACK("", "M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16"),
    WHITE("M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16"),
    MOON("M19 14.500A8 8 0 1 1 10.500 4.200a6.500 6.500 0 0 0 8.500 10.300z");

    val linePath by lazy { PathParser().parsePathString(lines).toPath() }
    val fillPath by lazy { PathParser().parsePathString(fill).toPath() }
}

@Composable
fun Sign(g: Glyph, colour: Color, size: Dp = 24.dp, label: String? = null, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)) {
        scale(this.size.width / 24f, Offset.Zero) {
            if (g.fill.isNotEmpty()) drawPath(g.fillPath, colour)
            if (g.lines.isNotEmpty()) drawPath(g.linePath, colour, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
