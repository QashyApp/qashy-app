package com.qashyapp.qashy.widget

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import com.qashyapp.qashy.R
import com.qashyapp.qashy.logo.Drawing
import com.qashyapp.qashy.logo.tileColors
import com.qashyapp.qashy.theme.DropRim
import com.qashyapp.qashy.theme.DropRimFaint
import com.qashyapp.qashy.theme.DropSheen
import com.qashyapp.qashy.theme.Glass
import com.qashyapp.qashy.theme.QashyColors
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** How solid a drop of colored glass is on a widget: what is written on it must still read. */
private const val DROP = 0.88f
private const val SHADOW = 0x66000000

/** The most a line is squeezed to fit, as a share of its size, before it is left out. */
private const val SQUEEZE = 0.75f

/**
 * A widget drawn as one picture, which lets it use the app's own fonts and shapes: a home screen
 * can't load them into a widget's text views. Lengths are in dp.
 */
internal class Painter(
    val resources: Resources,
    val colors: QashyColors,
    val width: Float,
    val height: Float,
    density: Float,
    /** Under the Glass style, what it is made of: the wallpaper shows through, unblurred. */
    private val glass: Glass? = null,
    /** How solid the card is, from 0 to 1, where the widget says. Null leaves it to the style. */
    private val opacity: Float? = null,
) {
    val bitmap: Bitmap = Bitmap.createBitmap(
        max(1, (width * density).roundToInt()),
        max(1, (height * density).roundToInt()),
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(bitmap).apply { scale(density, density) }

    val number: Typeface = resources.getFont(R.font.bricolage_bold)
    val label: Typeface = resources.getFont(R.font.figtree_semibold)
    val strong: Typeface = resources.getFont(R.font.figtree_bold)

    /** Text follows the phone's size setting, within what a widget can hold. */
    val textScale = resources.configuration.fontScale.coerceIn(0.85f, 1.3f)

    /** The corner the home screen cuts its widgets to. */
    private val radius =
        resources.getDimension(android.R.dimen.system_app_widget_background_radius) / resources.displayMetrics.density

    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun card() = Path().apply { addRoundRect(0f, 0f, width, height, radius, radius, Path.Direction.CW) }

    /**
     * The card everything is drawn on. Under glass it lets the wallpaper through and has a lit edge,
     * and a [filled] one, in the accent, is a drop of colored glass.
     */
    fun background(color: Int, filled: Boolean = false) {
        if (glass == null) {
            fill.color = color
            fill.alpha = (fill.alpha * (opacity ?: 1f)).roundToInt()
            canvas.drawPath(card(), fill)
            fill.alpha = 255
            return
        }
        glassy(RectF(0f, 0f, width, height), radius, color, opacity ?: if (filled) DROP else glass.widget, filled)
    }

    /** A rounded piece of glass: its color as solid as [solid], the light on it and its thin lit edge. */
    private fun glassy(area: RectF, corner: Float, color: Int, solid: Float, filled: Boolean) {
        val glass = glass ?: return
        fill.color = color
        fill.alpha = (fill.alpha * solid).roundToInt()
        canvas.drawRoundRect(area, corner, corner, fill)
        fill.alpha = 255

        val sheen = if (filled) DropSheen else glass.sheen
        fill.shader = LinearGradient(
            area.left, area.top, area.left + area.width() * 0.27f, area.bottom,
            IntArray(3) { sheen[it].toArgb() }, floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(area, corner, corner, fill)
        fill.shader = null

        val edge = if (filled) DropRim else glass.rim
        val faint = (if (filled) DropRimFaint else glass.rimFaint).toArgb()
        val rim = stroke(1f, Color.WHITE)
        rim.shader = LinearGradient(
            area.left, area.top, area.right, area.bottom,
            intArrayOf(edge.toArgb(), faint, faint, edge.copy(alpha = edge.alpha * 0.7f).toArgb()),
            floatArrayOf(0f, 0.28f, 0.68f, 1f), Shader.TileMode.CLAMP,
        )
        val inside = RectF(area).apply { inset(0.5f, 0.5f) }
        canvas.drawRoundRect(inside, corner - 0.5f, corner - 0.5f, rim)
        rim.shader = null
    }

    /** Draws [value] from [x], or up to or around it, shrunk if need be to fit [room]. Returns its width. */
    fun text(
        value: String,
        x: Float,
        baseline: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align = Paint.Align.LEFT,
        room: Float = Float.MAX_VALUE,
    ): Float {
        style(size, face, color)
        text.textAlign = align
        val wide = text.measureText(value)
        if (wide > room) text.textSize *= room / wide
        canvas.drawText(value, x, baseline, text)
        return min(wide, room)
    }

    /** Draws [value] from [x], cut off with an ellipsis where [room] ends. */
    fun name(value: String, x: Float, baseline: Float, size: Float, face: Typeface, color: Int, room: Float) {
        style(size, face, color)
        text.textAlign = Paint.Align.LEFT
        val cut = TextUtils.ellipsize(value, text, max(0f, room), TextUtils.TruncateAt.END)
        canvas.drawText(cut.toString(), x, baseline, text)
    }

    fun measure(value: String, size: Float, face: Typeface): Float {
        style(size, face, 0)
        return text.measureText(value)
    }

    private fun style(size: Float, face: Typeface, color: Int) {
        text.typeface = face
        text.textSize = size * textScale
        text.color = color
        text.fontFeatureSettings = "tnum"
        // Over a wallpaper, light words get a soft shadow to stand on.
        if ((glass != null || (opacity ?: 1f) < 0.7f) && Color.luminance(color) > 0.3f) {
            text.setShadowLayer(3f, 0f, 1f, SHADOW)
        } else {
            text.clearShadowLayer()
        }
    }

    /** Whether [value] would still be readable squeezed into [room]. A line that wouldn't be is left out. */
    fun fits(value: String, size: Float, face: Typeface, room: Float) = measure(value, size, face) * SQUEEZE <= room

    /** How far down a line of [size] text its letters sit. */
    fun rise(size: Float) = size * textScale * 0.95f

    fun box(left: Float, top: Float, right: Float, bottom: Float, corner: Float, color: Int) {
        fill.color = color
        canvas.drawRoundRect(left, top, right, bottom, corner, corner, fill)
    }

    private fun stroke(width: Float, color: Int) = line.also {
        it.strokeWidth = width
        it.color = color
        it.pathEffect = null
    }

    /** A track filled to [share], with a line across it at [mark]. */
    fun bar(left: Float, top: Float, right: Float, thick: Float, share: Float, track: Int, color: Int, mark: Float?, markColor: Int) {
        box(left, top, right, top + thick, thick / 2, track)
        val end = left + (right - left) * share.coerceIn(0f, 1f)
        if (end > left) box(left, top, max(end, left + thick), top + thick, thick / 2, color)
        if (mark != null) {
            val x = left + (right - left) * mark.coerceIn(0f, 1f)
            canvas.drawLine(x, top - 2, x, top + thick + 2, stroke(2.5f, markColor))
        }
    }

    /** A circle [across] wide, filled clockwise from the top to [share], with a mark at [mark]. */
    fun ring(cx: Float, cy: Float, across: Float, share: Float, track: Int, color: Int, mark: Float?, markColor: Int) {
        val thick = across * 0.11f
        val r = (across - thick) / 2
        val round = RectF(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(round, 0f, 360f, false, stroke(thick, track))
        if (share > 0f) canvas.drawArc(round, -90f, share.coerceAtMost(1f) * 360, false, stroke(thick, color))
        if (mark != null) {
            val angle = mark * 2 * Math.PI - Math.PI / 2
            val x = cos(angle).toFloat()
            val y = sin(angle).toFloat()
            val inner = r - thick / 2 - 1
            val outer = r + thick / 2 + 1
            canvas.drawLine(cx + x * inner, cy + y * inner, cx + x * outer, cy + y * outer, stroke(2.5f, markColor))
        }
    }

    /** The liquid of the tank look, standing [level] high, with its wavy top. Returns its shape. */
    fun tank(level: Float, color: Int): Path? {
        if (level <= 0.5f) return null
        val surface = height - level
        val period = 195f
        val wave = Path().apply {
            var x = 0f
            moveTo(x, surface + 1)
            lineTo(x, surface - 6)
            while (x < width) {
                quadTo(x + period / 4, surface - 14, x + period / 2, surface - 6)
                quadTo(x + period * 3 / 4, surface + 2, x + period, surface - 6)
                x += period
            }
            lineTo(x, surface + 1)
            close()
        }
        canvas.save()
        canvas.clipPath(card())
        fill.color = color
        canvas.drawRect(0f, surface, width, height, fill)
        canvas.drawPath(wave, fill)
        canvas.restore()
        wave.addRect(0f, surface, width, height, Path.Direction.CW)
        return wave
    }

    /** Draws [draw] only where it is under [liquid], to write what it covers in a colour that reads on it. */
    fun within(liquid: Path, draw: () -> Unit) {
        canvas.save()
        canvas.clipPath(liquid)
        draw()
        canvas.restore()
    }

    /** A dashed line at [y], from [from] to the right edge. */
    fun dashes(y: Float, color: Int, from: Float = 0f) {
        val paint = stroke(2f, color)
        paint.strokeCap = Paint.Cap.BUTT
        paint.pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        canvas.save()
        canvas.clipPath(card())
        canvas.drawPath(Path().apply { moveTo(from, y); lineTo(width, y) }, paint)
        canvas.restore()
        paint.strokeCap = Paint.Cap.ROUND
    }

    /** One bar of the day chart: rounder at the top, and only an outline for a day to come. */
    fun dayBar(left: Float, top: Float, right: Float, bottom: Float, color: Int, outline: Boolean) {
        val inset = if (outline) 0.75f else 0f
        val path = Path().apply {
            addRoundRect(
                left + inset,
                min(top + inset, bottom - inset),
                right - inset,
                bottom - inset,
                floatArrayOf(4f, 4f, 4f, 4f, 2f, 2f, 2f, 2f),
                Path.Direction.CW,
            )
        }
        if (outline) {
            val paint = stroke(1.5f, color)
            paint.pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
            canvas.drawPath(path, paint)
        } else {
            fill.color = color
            canvas.drawPath(path, fill)
        }
    }

    /** The add button: a rounded square [across] wide with its right edge and top at the given point. */
    fun plus(right: Float, top: Float, across: Float, back: Int, sign: Int) {
        if (glass == null) {
            box(right - across, top, right, top + across, across * 0.38f, back)
        } else {
            glassy(RectF(right - across, top, right, top + across), across * 0.38f, back, DROP, filled = true)
        }
        val cx = right - across / 2
        val cy = top + across / 2
        val arm = across * 0.21f
        val paint = stroke(2.6f, sign)
        canvas.drawLine(cx - arm, cy, cx + arm, cy, paint)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, paint)
    }

    /** A title and a line under it in the middle, with a padlock above when [locked]. */
    fun message(title: String, detail: String, locked: Boolean) {
        background(colors.card.toArgb())
        val icon = if (locked) 56f else 0f
        var y = (height - icon - 36 * textScale) / 2
        if (locked) {
            val cx = width / 2
            box(cx - 24, y, cx + 24, y + 48, 18f, colors.pill.toArgb())
            val paint = stroke(1.9f, colors.ink.toArgb())
            canvas.drawRoundRect(cx - 7, y + 22, cx + 7, y + 33, 2f, 2f, paint)
            val arch = Path().apply {
                moveTo(cx - 4, y + 22)
                lineTo(cx - 4, y + 19)
                arcTo(cx - 4, y + 15, cx + 4, y + 23, 180f, 180f, false)
                lineTo(cx + 4, y + 22)
            }
            canvas.drawPath(arch, paint)
            y += icon
        }
        val room = width - 24
        text(title, width / 2, y + rise(15f), 15f, strong, colors.ink.toArgb(), Paint.Align.CENTER, room)
        text(detail, width / 2, y + rise(15f) + 19 * textScale, 13f, label, colors.muted.toArgb(), Paint.Align.CENTER, room)
    }
}

/** A logo on its tile, or the first letter of [title], drawn as the app draws them. */
internal fun tileBitmap(
    drawing: Drawing?,
    title: String,
    colors: QashyColors,
    letter: Typeface,
    size: Int,
): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val (tile, mark) = tileColors(drawing, colors.well, colors.ink, darkPage = colors.background.red < 0.3f)
    val corner = size * 0.32f
    paint.color = tile.toArgb()
    canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), corner, corner, paint)
    paint.color = mark.toArgb()
    when (drawing) {
        is Drawing.Shapes -> {
            val box = size * 0.54f
            val scale = box / maxOf(drawing.width, drawing.height)
            val place = Matrix().apply {
                setTranslate(0f, -drawing.top)
                postScale(scale, scale)
                postTranslate((size - drawing.width * scale) / 2, (size - drawing.height * scale) / 2)
            }
            drawing.parts.forEach { (path, stroked) ->
                val moved = Path(path.asAndroidPath()).apply { transform(place) }
                paint.style = if (stroked) Paint.Style.STROKE else Paint.Style.FILL
                paint.strokeWidth = drawing.width * 2.3f / 48f * scale
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                canvas.drawPath(moved, paint)
            }
        }
        is Drawing.Picture -> {
            val picture = drawing.image.asAndroidBitmap()
            val box = size * 0.56f
            val scale = box / maxOf(picture.width, picture.height)
            val wide = picture.width * scale
            val tall = picture.height * scale
            if (drawing.oneColour) paint.colorFilter = PorterDuffColorFilter(mark.toArgb(), PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(picture, null, RectF((size - wide) / 2, (size - tall) / 2, (size + wide) / 2, (size + tall) / 2), paint)
        }
        is Drawing.Own -> {
            val picture = drawing.image.asAndroidBitmap()
            val side = min(picture.width, picture.height)
            val from = Rect((picture.width - side) / 2, (picture.height - side) / 2, (picture.width + side) / 2, (picture.height + side) / 2)
            val round = Path().apply { addRoundRect(0f, 0f, size.toFloat(), size.toFloat(), corner, corner, Path.Direction.CW) }
            canvas.clipPath(round)
            canvas.drawBitmap(picture, from, Rect(0, 0, size, size), paint)
        }
        null -> {
            paint.color = colors.ink.toArgb()
            paint.typeface = letter
            paint.textSize = size * 0.42f
            paint.textAlign = Paint.Align.CENTER
            val metrics = paint.fontMetrics
            canvas.drawText(title.take(1).uppercase(), size / 2f, size / 2f - (metrics.ascent + metrics.descent) / 2, paint)
        }
    }
    return bitmap
}
