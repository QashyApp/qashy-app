package com.qashyapp.qashy.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.data.Bend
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
    /** How wide the bent edge of a floating piece is, how far it bends there, and whether as a lens does. */
    val edge: Dp,
    val bend: Dp,
    val deep: Boolean,
    /** How solid the + is. */
    val button: Float,
    /**
     * The brightest what is behind a floating piece with words on it may be on the dark theme, and the
     * darkest on the light one, so that the words can always be read.
     */
    val limit: Float,
    val shade: Color,
    /** The drop that marks the chosen tab while it is at rest. */
    val mark: Color,
    /** How solid a sheet is over the blurred screen behind it. */
    val sheet: Float,
    /** How solid a widget is over the wallpaper, which it can't blur. */
    val widget: Float,
)

internal fun glassFor(colors: QashyColors, clarity: Clarity, bend: Bend, glows: List<Color>): Glass {
    val tinted = clarity == Clarity.Tinted
    // Only a little blur, or there is nothing left at the edge to see bending.
    val blur = if (tinted) 4.dp else 2.5.dp
    val button = if (tinted) 0.74f else 0.7f
    val edge = when (bend) {
        Bend.Low -> 16.dp
        Bend.Medium -> 22.dp
        Bend.High -> 26.dp
    }
    val reach = when (bend) {
        Bend.Low -> 24.dp
        Bend.Medium -> 40.dp
        Bend.High -> 60.dp
    }
    val deep = bend != Bend.Low
    return if (colors.isDark) {
        Glass(
            glows = glows,
            glow = 0.55f,
            sheen = listOf(Color.White.copy(alpha = 0.05f), Color.Transparent, Color.White.copy(alpha = 0.02f)),
            rim = Color.White.copy(alpha = 0.42f),
            rimFaint = Color.White.copy(alpha = 0.06f),
            tint = if (tinted) colors.tones.tinted.copy(alpha = 0.55f) else colors.tones.clear.copy(alpha = 0.24f),
            blur = blur,
            edge = edge,
            bend = reach,
            deep = deep,
            button = button,
            limit = 0.34f,
            shade = Color(0xFF000810).copy(alpha = 0.45f),
            mark = colors.tones.pale.copy(alpha = 0.14f),
            sheet = if (tinted) 0.86f else 0.72f,
            widget = if (tinted) 0.9f else 0.78f,
        )
    } else {
        Glass(
            glows = glows,
            glow = 0.42f,
            sheen = listOf(Color.White.copy(alpha = 0.3f), Color.Transparent, Color.White.copy(alpha = 0.16f)),
            rim = Color.White,
            rimFaint = colors.ink.copy(alpha = 0.08f),
            tint = Color.White.copy(alpha = if (tinted) 0.68f else 0.46f),
            blur = blur,
            edge = edge,
            bend = reach,
            deep = deep,
            button = button,
            limit = 0.66f,
            shade = Color(0xFF143C55).copy(alpha = 0.18f),
            mark = colors.ink.copy(alpha = 0.08f),
            sheet = if (tinted) 0.92f else 0.82f,
            widget = if (tinted) 0.88f else 0.74f,
        )
    }
}

/** Cards, wells and lines let what is behind them through. The rest is as it was. */
internal fun QashyColors.underGlass(): QashyColors = if (isDark) {
    copy(
        card = Color.White.copy(alpha = 0.05f),
        well = Color.White.copy(alpha = 0.085f),
        line = Color.White.copy(alpha = 0.16f),
        pill = tones.pale.copy(alpha = 0.16f),
    )
} else {
    copy(
        card = Color.White.copy(alpha = 0.6f),
        well = Color.White.copy(alpha = 0.66f),
        line = ink.copy(alpha = 0.14f),
        pill = ink.copy(alpha = 0.09f),
    )
}

/** On a light sheet glass's own wells would be white on white, so there they are inked. */
internal fun QashyColors.onLightSheet(): QashyColors = copy(
    card = ink.copy(alpha = 0.04f),
    well = ink.copy(alpha = 0.06f),
    line = ink.copy(alpha = 0.12f),
)

/** What lies behind everything under glass: the background with three soft lights on it. */
fun Modifier.ambient(background: Color, glass: Glass): Modifier = drawWithCache {
    val draw = lights(size, background, glass)
    onDrawBehind(draw)
}

/** The same, for a picture of a page that has it behind it. */
internal fun DrawScope.ambient(background: Color, glass: Glass) = lights(size, background, glass)()

private fun Density.lights(size: Size, background: Color, glass: Glass): DrawScope.() -> Unit {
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
    return {
        drawRect(background)
        lights.forEachIndexed { index, light -> drawCircle(light, radius, spots[index]) }
    }
}

/**
 * The fill of a card, a well or a button. Under glass it also has a little light on it, and a lit edge.
 * The [filled] ones, a chosen chip or the button to press, are drops of colored glass.
 */
@Composable
fun Modifier.pane(color: Color, shape: Shape, filled: Boolean = false): Modifier {
    val glass = Qashy.glass ?: return background(color, shape)
    if (!filled) return background(color, shape).lit(shape, glass)
    return background(color.copy(alpha = color.alpha * 0.86f), shape).lit(shape, DropSheen, DropRim, DropRimFaint)
}

/** Under glass, the button that matters most casts a little of its color. Goes before what is pressed. */
@Composable
fun Modifier.cast(color: Color, shape: Shape): Modifier {
    if (Qashy.glass == null) return this
    val shadow = Shadow(radius = 14.dp, color = color, spread = (-4).dp, offset = DpOffset(0.dp, 6.dp), alpha = 0.35f)
    return dropShadow(shape, shadow)
}

/** A clip that keeps a press inside its shape. Under glass a press may swell past it. */
@Composable
fun Modifier.held(shape: Shape): Modifier = if (Qashy.glass == null) clip(shape) else this

internal val DropSheen = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.White.copy(alpha = 0.16f))
internal val DropRim = Color.White.copy(alpha = 0.55f)
internal val DropRimFaint = Color.White.copy(alpha = 0.08f)

/** The light on a piece of glass, and the thin line around it. */
fun Modifier.lit(shape: Shape, glass: Glass): Modifier = lit(shape, glass.sheen, glass.rim, glass.rimFaint)

private fun Modifier.lit(shape: Shape, light: List<Color>, edge: Color, faint: Color): Modifier = drawWithCache {
    val line = 1.dp.toPx()
    // A corner less than nothing is refused.
    val inner = Size((size.width - line).coerceAtLeast(0f), (size.height - line).coerceAtLeast(0f))
    val outline = shape.createOutline(inner, layoutDirection, this)
    val sheen = Brush.linearGradient(
        0f to light[0],
        0.45f to light[1],
        1f to light[2],
        start = Offset.Zero,
        end = Offset(size.width * 0.27f, size.height),
    )
    val rim = Brush.linearGradient(
        0f to edge,
        0.28f to faint,
        0.68f to faint,
        1f to edge.copy(alpha = edge.alpha * 0.7f),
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
