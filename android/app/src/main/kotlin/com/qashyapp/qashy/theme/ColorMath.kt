package com.qashyapp.qashy.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/** The least a color picked by hand stands out from what it lies on: what a mark or large text needs. */
internal const val SEEN = 3.0

/** A color kept as 0xRRGGBB. */
internal fun rgbColor(rgb: Int): Color = Color(rgb).copy(alpha = 1f)

internal val Color.rgb: Int get() = toArgb() and 0xFFFFFF

/** Writing that reads on [color]: a dark or a light of its own hue, whichever stands out more. */
internal fun inkOn(color: Color): Color {
    val dark = lerp(color, Color.Black, 0.82f)
    val light = lerp(color, Color.White, 0.93f)
    return if (contrast(dark, color) >= contrast(light, color)) dark else light
}

/** [under] has to be solid. */
internal fun contrast(color: Color, under: Color): Double = ColorUtils.calculateContrast(color.toArgb(), under.toArgb())

/** [color], lighter or darker along its own hue if need be, until it can be seen on [under]. */
internal fun seen(color: Color, under: Color): Color {
    var best = color
    var most = contrast(color, under)
    if (most >= SEEN) return color
    val hsl = color.hsl()
    val from = hsl[2]
    val first = if (ColorUtils.calculateLuminance(under.toArgb()) < 0.35) 0.02f else -0.02f
    // Both ways, a step at a time: on a middling color the nearer one keeps the hue best.
    for (n in 1..50) {
        for (step in floatArrayOf(first * n, -first * n)) {
            hsl[2] = (from + step).coerceIn(0f, 1f)
            val next = Color(ColorUtils.HSLToColor(hsl))
            val stands = contrast(next, under)
            if (stands >= SEEN) return next
            if (stands > most) {
                best = next
                most = stands
            }
        }
    }
    return best
}

private fun Color.hsl() = FloatArray(3).also { ColorUtils.colorToHSL(toArgb(), it) }

/** How saturated Qashy's own surfaces are about, which a tint as strong as this leaves as they are. */
private const val OWN_SATURATION = 0.65f

/**
 * A way to give a surface the hue of [tint], as Android gives its own the wallpaper's. It stays as
 * light or as dark as it was, so what reads on it still does, and a grey tint leaves it grey.
 */
internal fun tinting(tint: Color): (Color) -> Color {
    val to = tint.hsl()
    val strength = (to[1] / OWN_SATURATION).coerceAtMost(1.2f)
    return { color ->
        val hsl = color.hsl()
        hsl[0] = to[0]
        hsl[1] = (hsl[1] * strength).coerceAtMost(1f)
        Color(ColorUtils.HSLToColor(hsl)).copy(alpha = color.alpha)
    }
}
