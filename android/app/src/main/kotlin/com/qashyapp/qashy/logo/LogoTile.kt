package com.qashyapp.qashy.logo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded

val LocalArt = staticCompositionLocalOf<Art> { error("No art provided") }

/**
 * The square that shows a category or a logo: a light wash of the brand's colour behind its mark,
 * a plain tile without one, and the first letter of [title] when there is nothing to draw.
 */
@Composable
fun LogoTile(
    id: String?,
    title: String,
    size: Dp,
    modifier: Modifier = Modifier,
    radius: Dp = size * 0.36f,
    /** For a tile that sits on a filled chip. */
    plain: Color = Qashy.colors.well,
    ink: Color = Qashy.colors.ink,
) {
    val art = LocalArt.current
    val ready = id?.let(art::peek)
    // Kept with its id: a reused tile must not show the drawing of the one before.
    val state by produceState<Pair<String, Drawing?>?>(null, id) {
        if (id != null) value = id to art.load(id)
    }
    val late = state?.takeIf { it.first == id }
    val drawing = ready ?: late?.second
    // Looked up and still nothing means the logo is gone, and the letter stands in.
    val loaded = id == null || ready != null || late != null
    // Colors are mixed with the tile as it looks, where it is see-through.
    val under = plain.compositeOver(Qashy.colors.background)
    val (tile, mark) = tileColors(drawing, under, ink, darkPage = Qashy.colors.background.luminance() < 0.3f)

    Box(modifier.size(size).clip(rounded(radius)).background(tile), contentAlignment = Alignment.Center) {
        when (val shown = drawing) {
            is Drawing.Shapes -> Canvas(Modifier.size(size * 0.54f)) {
                val scale = this.size.minDimension / maxOf(shown.width, shown.height)
                val left = (this.size.width - shown.width * scale) / 2
                val up = (this.size.height - shown.height * scale) / 2
                withTransform({
                    translate(left, up)
                    scale(scale, scale, pivot = Offset.Zero)
                    translate(0f, -shown.top)
                }) {
                    shown.parts.forEach { (path, stroked) ->
                        if (stroked) {
                            // 2.3 on the line icons' grid of 48.
                            val style = Stroke(shown.width * 2.3f / 48f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            drawPath(path, mark, style = style)
                        } else {
                            drawPath(path, mark)
                        }
                    }
                }
            }
            is Drawing.Picture -> Image(
                shown.image,
                contentDescription = null,
                modifier = Modifier.size(size * 0.56f),
                colorFilter = if (shown.oneColour) ColorFilter.tint(mark) else null,
            )
            is Drawing.Own -> Image(shown.image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            null -> if (loaded) {
                Text(
                    title.take(1).uppercase(),
                    style = QashyText.number,
                    color = ink,
                    fontSize = (size.value * 0.42f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** The tile's fill and the colour of the mark on it. Widgets draw their logos by the same rule. */
internal fun tileColors(drawing: Drawing?, plain: Color, ink: Color, darkPage: Boolean): Pair<Color, Color> {
    val brand = when (drawing) {
        is Drawing.Shapes -> drawing.color
        is Drawing.Picture -> drawing.color
        else -> null
    }?.let { Color(it) }
    val tile = when {
        brand == null -> plain
        // A very dark picture needs a light tile on the dark theme.
        darkPage && (drawing as? Drawing.Picture)?.let { it.dark && !it.oneColour } == true -> ink
        else -> mix(brand, plain, 0.26f)
    }
    val mark = when {
        brand == null || brand.brightness() < 90f / 255f -> ink
        else -> mix(brand, ink, 0.62f)
    }
    return tile to mark
}

private fun Color.brightness() = red * 0.299f + green * 0.587f + blue * 0.114f

/** [share] of [a] with the rest [b], mixed in sRGB as the design does. */
private fun mix(a: Color, b: Color, share: Float) = Color(
    red = a.red * share + b.red * (1 - share),
    green = a.green * share + b.green * (1 - share),
    blue = a.blue * share + b.blue * (1 - share),
)
