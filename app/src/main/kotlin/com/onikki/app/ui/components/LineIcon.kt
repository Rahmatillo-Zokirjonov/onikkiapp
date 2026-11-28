package com.onikki.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The design's line icons (24×24 SVG paths, round caps and joins) drawn as strokes in any colour.
 * Shapes (circles, rects) are written as paths so every icon is one list of `d` strings.
 */
enum class Glyph(vararg val paths: String) {
    HOME("M3 10.5 12 3l9 7.5", "M5 9.5V20h14V9.5"),
    WALLET("M5.5 6h13A2.5 2.5 0 0 1 21 8.5v8a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 16.5v-8A2.5 2.5 0 0 1 5.5 6z", "M3 10h13a2 2 0 0 1 2 2"),
    BOOK("M4 5.5A2.5 2.5 0 0 1 6.5 3H19v15H6.5A2.5 2.5 0 0 0 4 20.5z", "M4 20.5A2.5 2.5 0 0 1 6.5 18H19"),
    SHIELD("M12 3 5 6v5c0 4.5 3 7.5 7 9 4-1.5 7-4.5 7-9V6z"),
    GRID(
        "M5.5 4h3A1.5 1.5 0 0 1 10 5.5v3A1.5 1.5 0 0 1 8.5 10h-3A1.5 1.5 0 0 1 4 8.5v-3A1.5 1.5 0 0 1 5.5 4z",
        "M15.5 4h3A1.5 1.5 0 0 1 20 5.5v3a1.5 1.5 0 0 1-1.5 1.5h-3A1.5 1.5 0 0 1 14 8.5v-3A1.5 1.5 0 0 1 15.5 4z",
        "M5.5 14h3a1.5 1.5 0 0 1 1.5 1.5v3A1.5 1.5 0 0 1 8.5 20h-3A1.5 1.5 0 0 1 4 18.5v-3A1.5 1.5 0 0 1 5.5 14z",
        "M15.5 14h3a1.5 1.5 0 0 1 1.5 1.5v3a1.5 1.5 0 0 1-1.5 1.5h-3a1.5 1.5 0 0 1-1.5-1.5v-3a1.5 1.5 0 0 1 1.5-1.5z"
    ),
    PLUS("M12 5v14M5 12h14"),
    CHECK("M5 12.5 10 17l9-10"),
    NOTE("M5 4h11l3 3v13H5z", "M9 9h7M9 13h7M9 17h4"),
    PIN("M12 21s-7-5.2-7-11a7 7 0 0 1 14 0c0 5.8-7 11-7 11z", "M14.5 10a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0z"),
    CHART("M5 20V10M12 20V4M19 20v-7"),
    CLOCK("M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0z", "M12 7v5l3 2"),
    GEAR(
        "M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0z",
        "M19 12a7 7 0 0 0-.1-1l2-1.5-2-3.4-2.3 1a7 7 0 0 0-1.7-1l-.4-2.6h-4l-.4 2.6a7 7 0 0 0-1.7 1l-2.3-1-2 3.4 2 1.5a7 7 0 0 0 0 2l-2 1.5 2 3.4 2.3-1a7 7 0 0 0 1.7 1l.4 2.6h4l.4-2.6a7 7 0 0 0 1.7-1l2.3 1 2-3.4-2-1.5c.1-.3.1-.7.1-1z"
    ),
    CALENDAR("M5 4h14a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", "M3 9h18M8 2v4M16 2v4"),
    BELL("M18 8a6 6 0 0 0-12 0c0 7-3 8-3 8h18s-3-1-3-8", "M10 20a2 2 0 0 0 4 0"),
    TARGET("M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0z", "M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0z", "M12 12h.01"),
    SPARKLE("M12 3l1.8 4.2L18 9l-4.2 1.8L12 15l-1.8-4.2L6 9l4.2-1.8z"),
    REPEAT("M3 11l3-3 3 3M6 8v5a4 4 0 0 0 4 4h4M21 13l-3 3-3-3M18 16v-5a4 4 0 0 0-4-4h-4"),
    STEPS("M6 20c1-4 2-6 3-7m6 7c-1-4-2-6-3-7", "M14.6 4.5a1.6 1.6 0 1 1-3.2 0 1.6 1.6 0 0 1 3.2 0z", "M9 9l3-1 3 2"),
    MOON("M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z"),
    CHAT("M4 5h16v11H8l-4 4z"),
    KEY("M14 7a4 4 0 1 1-3.6 5.7L4 19v-3h3v-3h3l.4-.4A4 4 0 0 1 14 7z"),
    ARROW_UP("M12 19V5M6 11l6-6 6 6"),
    ARROW_DOWN("M12 5v14M18 13l-6 6-6-6"),
    CARD("M5.5 5h13A2.5 2.5 0 0 1 21 7.5v9a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 16.5v-9A2.5 2.5 0 0 1 5.5 5z", "M3 10h18"),
    WAVE("M3 10v4M6 7v10M9 4v16M12 8v8M15 6v12M18 9v6M21 11v2"),
    MIC("M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M5 11a7 7 0 0 0 14 0M12 18v3"),
    PEN("M12 20h9", "M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"),
    USER("M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0z", "M4 20c0-4 4-6 8-6s8 2 8 6"),
    BACK("M15 5l-7 7 7 7"),
    CHEVRON("M9 5l7 7-7 7"),
    MONEY_IN("M5 4h14a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", "M3 9h18")
}

@Composable
fun LineIcon(icon: Glyph, tint: Color, size: Dp = 22.dp, strokeWidth: Float = 1.9f, modifier: Modifier = Modifier) {
    val paths = remember(icon) { icon.paths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier = modifier.size(size)) {
        val k = this.size.minDimension / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            paths.forEach { drawPath(it, color = tint, style = stroke) }
        }
    }
}
