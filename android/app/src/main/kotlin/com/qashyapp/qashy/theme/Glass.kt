package com.qashyapp.qashy.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.data.Clarity

/** What glass is made of, in the colors of the day. */
@Immutable
data class Glass(
    /** The three soft lights that lie behind everything, and how bright they are. */
    val glows: List<Color>,
    val glow: Float,
    /** The light on a card: at its top, its middle and its foot. */
    val sheen: List<Color>,
    /** The thin lit edge: where the light falls, and where it doesn't. */
    val rim: Color,
    val rimFaint: Color,
    /** What a floating piece is tinted with, and how far it blurs what is behind it. */
    val tint: Color,
    val blur: Dp,
    /**
     * The brightest what is behind a floating piece with words on it may be on the dark theme, and the
     * darkest on the light one, so that the words can always be read.
     */
    val limit: Float,
    val shade: Color,
    /** The drop that marks the chosen tab while it is at rest. */
    val mark: Color,
)

internal fun glassFor(dark: Boolean, clarity: Clarity, glows: List<Color>): Glass {
    val tinted = clarity == Clarity.Tinted
    return if (dark) {
        Glass(
            glows = glows,
            glow = 0.55f,
            sheen = listOf(Color.White.copy(alpha = 0.05f), Color.Transparent, Color.White.copy(alpha = 0.02f)),
            rim = Color.White.copy(alpha = 0.42f),
            rimFaint = Color.White.copy(alpha = 0.06f),
            tint = if (tinted) Color(0xFF143448).copy(alpha = 0.66f) else Color(0xFF2B5572).copy(alpha = 0.24f),
            blur = if (tinted) 23.dp else 6.dp,
            limit = 0.34f,
            shade = Color(0xFF000810).copy(alpha = 0.45f),
            mark = Color(0xFFAAD2EB).copy(alpha = 0.14f),
        )
    } else {
        Glass(
            glows = glows,
            glow = 0.42f,
            sheen = listOf(Color.White.copy(alpha = 0.3f), Color.Transparent, Color.White.copy(alpha = 0.16f)),
            rim = Color.White,
            rimFaint = Color(0xFF0C2430).copy(alpha = 0.08f),
            tint = Color.White.copy(alpha = if (tinted) 0.76f else 0.46f),
            blur = if (tinted) 23.dp else 6.dp,
            limit = 0.66f,
            shade = Color(0xFF143C55).copy(alpha = 0.18f),
            mark = Color(0xFF0C2430).copy(alpha = 0.08f),
        )
    }
}

/** Cards, wells and lines let what is behind them through. The rest is as it was. */
internal fun QashyColors.underGlass(): QashyColors = if (isDark) {
    copy(
        card = Color.White.copy(alpha = 0.05f),
        well = Color.White.copy(alpha = 0.085f),
        nav = Color(0xFF2B5572).copy(alpha = 0.3f),
        line = Color.White.copy(alpha = 0.16f),
        pill = Color(0xFFAAD2EB).copy(alpha = 0.16f),
    )
} else {
    copy(
        card = Color.White.copy(alpha = 0.6f),
        well = Color.White.copy(alpha = 0.66f),
        nav = Color.White.copy(alpha = 0.6f),
        line = Color(0xFF0C2430).copy(alpha = 0.14f),
        pill = Color(0xFF0C2430).copy(alpha = 0.09f),
    )
}

/** What lies behind everything under glass: the background with three soft lights on it. */
fun Modifier.ambient(background: Color, glass: Glass): Modifier = drawWithCache {
    val radius = 220.dp.toPx()
    val spots = listOf(
        Offset(size.width * 0.67f, size.height * 0.06f),
        Offset(size.width * -0.05f, size.height * 0.49f),
        Offset(size.width * 0.79f, size.height * 0.88f),
    )
    val strengths = floatArrayOf(1f, 0.7f, 0.8f)
    val lights = glass.glows.mapIndexed { index, color ->
        Brush.radialGradient(
            listOf(color.copy(alpha = glass.glow * strengths[index]), color.copy(alpha = 0f)),
            spots[index],
            radius,
        )
    }
    onDrawBehind {
        drawRect(background)
        lights.forEachIndexed { index, light -> drawCircle(light, radius, spots[index]) }
    }
}

/** A card's or a well's fill. Under glass it also has a little light on it, and a lit edge. */
@Composable
fun Modifier.pane(color: Color, shape: Shape): Modifier {
    val glass = Qashy.glass ?: return background(color, shape)
    return background(color, shape).lit(shape, glass)
}

/** The light on a piece of glass, and the thin line around it. */
fun Modifier.lit(shape: Shape, glass: Glass): Modifier = drawWithCache {
    val line = 1.dp.toPx()
    val inner = Size(size.width - line, size.height - line)
    val outline = shape.createOutline(inner, layoutDirection, this)
    val sheen = Brush.linearGradient(
        0f to glass.sheen[0],
        0.45f to glass.sheen[1],
        1f to glass.sheen[2],
        start = Offset.Zero,
        end = Offset(size.width * 0.27f, size.height),
    )
    val rim = Brush.linearGradient(
        0f to glass.rim,
        0.28f to glass.rimFaint,
        0.68f to glass.rimFaint,
        1f to glass.rim.copy(alpha = glass.rim.alpha * 0.7f),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    val stroke = Stroke(line)
    onDrawBehind {
        translate(line / 2, line / 2) {
            drawOutline(outline, sheen)
            drawOutline(outline, rim, style = stroke)
        }
    }
}
