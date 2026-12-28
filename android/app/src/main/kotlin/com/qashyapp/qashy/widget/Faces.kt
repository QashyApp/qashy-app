package com.qashyapp.qashy.widget

import android.content.res.Resources
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.BudgetKind
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.data.WidgetChart
import com.qashyapp.qashy.home.DayState
import com.qashyapp.qashy.home.dayBars
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.subs.daysUntil
import com.qashyapp.qashy.ui.shortDate
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Where a drawing has its add button, for the touch target that goes over it. */
internal enum class Add { None, Top, Bottom }

/** Wider than this has room for the ring and words side by side. */
private const val WIDE = 240f

/** How high the red stands in a tank that is over budget. */
private const val SPILLED = 28f

/** What a budget widget says, whichever way it is drawn. */
internal class BudgetWords(resources: Resources, standing: Standing, currency: String, today: LocalDate) {
    val figure = formatRounded(abs(standing.left), currency)
    val word = resources.getString(if (standing.left < 0) R.string.hero_over else R.string.hero_left)
    private val limit = formatRounded(standing.limit.coerceAtLeast(0), currency)

    /** "left of ₪3,000" */
    val of: String = resources.getString(if (standing.left < 0) R.string.widget_over_of else R.string.widget_left_of, limit)

    /** The same, saying which stretch it is of. */
    val full: String = "$of " + when (standing.kind) {
        BudgetKind.Week -> resources.getString(R.string.widget_this_week)
        BudgetKind.Month -> resources.getString(R.string.widget_this_month)
        BudgetKind.Custom -> resources.getString(R.string.widget_until, shortDate(standing.period.last, today))
    }

    private val daysLeft = standing.daysLeft
    private val running = daysLeft != null && standing.gone != 0

    val pace: String = when {
        daysLeft == null -> resources.getString(R.string.finished)
        standing.gone == 0 -> resources.getString(R.string.not_started)
        standing.left < 0 -> resources.getString(R.string.widget_over_budget)
        else -> resources.getString(R.string.widget_a_day, formatRounded(standing.perDay, currency))
    }

    val days: String? = when {
        !running -> null
        daysLeft == 0 -> resources.getString(R.string.widget_last_day)
        else -> resources.getQuantityString(R.plurals.widget_days_left, daysLeft!!, daysLeft)
    }

    /** For a screen reader, which can't see the picture. */
    val spoken = "$figure $full. ${listOfNotNull(pace, days).joinToString(", ")}."
}

/** Draws the budget as [chart], on a card [filled] with the accent or not, and says where the add button ended up. */
internal fun Painter.budget(chart: WidgetChart, filled: Boolean, standing: Standing, words: BudgetWords, today: LocalDate): Add {
    val wide = width >= WIDE
    val pad = if (wide) 16f else 14f
    // Filled, the whole card is the accent, or red over budget, and everything on it takes its ink.
    val over = standing.left < 0
    val on = if (over) colors.onOver else colors.onAccent
    val back = (if (over) colors.over else colors.accent).toArgb()
    val ink = (if (filled) on else colors.ink).toArgb()
    val muted = (if (filled) on else colors.muted).toArgb()
    val accent = (if (filled) on else colors.accent).toArgb()
    val onAccent = if (filled) back else colors.onAccent.toArgb()
    val meter = (if (filled) on else if (over) colors.over else colors.mark).toArgb()
    val track = (if (filled) on.copy(alpha = 0.18f) else colors.well).toArgb()
    fun card() = if (filled) background(back, filled = true) else background(colors.card.toArgb())
    val leftShare = if (standing.limit <= 0) 0f else (standing.left.toFloat() / standing.limit).coerceIn(0f, 1f)
    val across = if (wide) 48f else 40f
    val bottom = height - pad - 3

    /** The figure with a small word after it, on one line. The word goes where both can't be read. */
    fun figureAndWord(size: Float, baseline: Float, room: Float, figureColor: Int, wordColor: Int) {
        val wordSize = size * 0.4f
        val beside = room - measure(words.word, wordSize, strong) - 8
        if (!fits(words.figure, size, number, beside)) {
            text(words.figure, pad, baseline, size, number, figureColor, room = room)
            return
        }
        val took = text(words.figure, pad, baseline, size, number, figureColor, room = beside)
        text(words.word, pad + took + 8, baseline, wordSize, strong, wordColor)
    }

    /** A line at the foot of a narrow widget, only where it has room below [above] and beside the button. */
    fun foot(value: String, above: Float, color: Int, room: Float) {
        val baseline = height - pad - 14
        if (baseline - above >= 15 * textScale && fits(value, 13f, label, room)) {
            text(value, pad, baseline, 13f, label, color, room = room)
        }
    }

    when (chart) {
        WidgetChart.Ring -> {
            card()
            if (!wide) {
                val d = min(width, height) - 2 * pad
                val cx = width / 2
                val cy = height / 2
                ring(cx, cy, d, standing.share, track, meter, standing.elapsed, ink)
                val size = d * 0.2f
                text(words.figure, cx, cy + size * 0.15f, size, number, ink, Paint.Align.CENTER, d * 0.68f)
                text(words.word, cx, cy + size * 0.15f + 17 * textScale, 13f, label, muted, Paint.Align.CENTER, d * 0.6f)
                return Add.None
            }
            // A low one has a smaller ring and button, to leave the words their width.
            val short = height < 134
            val d = minOf(height - 2 * pad, width * if (short) 0.32f else 0.4f, 150f)
            val cx = pad + d / 2
            val cy = height / 2
            ring(cx, cy, d, standing.share, track, meter, standing.elapsed, ink)
            val size = d * 0.19f
            text("${(standing.share * 100).roundToInt()}%", cx, cy + size * 0.1f, size, number, ink, Paint.Align.CENTER, d * 0.65f)
            text(resources.getString(R.string.hero_spent), cx, cy + size * 0.1f + 17 * textScale, 13f, label, muted, Paint.Align.CENTER, d * 0.65f)
            val x = pad + d + if (short) 12 else 16
            val button = if (short) 40f else across
            val beside = width - x - pad - button - 8
            val room = width - x - pad
            val top = pad + rise(32f)
            // The figure stands above the button, so it has the whole width.
            text(words.figure, x, top, 34f, number, ink, room = room)
            if (short) {
                val of = if (fits(words.of, 13f, label, beside)) words.of else words.word
                text(of, x, top + 20 * textScale, 13f, label, muted, room = beside)
            } else {
                text(words.of, x, top + 20 * textScale, 13f, label, muted, room = room)
                val line = if (words.days != null) bottom - 18 * textScale else bottom
                if (fits(words.pace, 13f, label, beside)) text(words.pace, x, line, 13f, label, ink, room = beside)
                words.days?.let { text(it, x, bottom, 13f, label, muted, room = beside) }
            }
            plus(width - pad, height - pad - button, button, accent, onAccent)
            return Add.Bottom
        }

        WidgetChart.Bar -> {
            card()
            val size = if (wide) 56f else across
            val room = if (wide) width - 2 * pad - size - 12 else width - 2 * pad
            val top = pad + rise(if (wide) 46f else 34f)
            text(words.figure, pad, top, if (wide) 48f else 34f, number, ink, room = room)
            val below = min(top + 20 * textScale, height - 8)
            text(if (wide) words.full else words.word, pad, below, 13f, label, muted, room = room)
            if (wide) {
                // With large text, the line at the foot and then the bar give way before anything overlaps.
                val tail = height >= 130 && bottom - below >= 17 * textScale
                val floor = if (tail) bottom - 14 * textScale else height - pad
                if (height >= 140 && floor - below >= 18) {
                    bar(pad, (below + 2 + floor) / 2 - 7, pad + room, 14f, standing.share, track, meter, standing.elapsed, ink)
                }
                if (tail) {
                    text(listOfNotNull(words.pace, words.days).joinToString(", "), pad, bottom, 13f, label, muted, room = room)
                }
            } else {
                val over = height - pad - across
                if (height >= 140 && over - below >= 16) {
                    bar(pad, (below + 4 + over) / 2 - 6, width - pad, 12f, standing.share, track, meter, standing.elapsed, ink)
                }
                foot(words.pace, below, muted, width - 2 * pad - size - 8)
            }
            plus(width - pad, height - pad - size, size, accent, onAccent)
            return Add.Bottom
        }

        WidgetChart.Tank -> {
            val red = standing.left < 0
            val writing = if (red && !filled) colors.onOverWash.toArgb() else ink
            val quiet = if (red) writing else muted
            if (filled) card() else background((if (red) colors.overWash else colors.card).toArgb())
            // The most the liquid can stand, clear of the figure above it.
            val full = max(height * 0.42f, height - pad - 68)
            // Over budget, a little red is left standing.
            val level = if (red) min(SPILLED, full) else leftShare * full
            // Solid, as the wave and the body under it overlap by a line that would show twice.
            // Water is wide enough to be seen in the accent as it is.
            val liquid = tank(level, if (filled) lerp(Color(back), on, 0.22f).toArgb() else back)
            val top = pad + rise(30f)
            val size = if (wide) 34f else 28f
            val of = if (wide) words.of else words.word
            val below = top + 19 * textScale
            fun write(figureColor: Int, ofColor: Int) {
                text(words.figure, pad, top, size, number, figureColor, room = width - 2 * pad)
                text(of, pad, below, 13f, label, ofColor, room = width - 2 * pad)
            }
            write(writing, quiet)
            // Early in a period the liquid stands behind the words.
            if (liquid != null && !red && !filled) within(liquid) { write(onAccent, onAccent) }
            // Over budget, the red would stand above the line and read as money to spare.
            val elapsed = standing.elapsed?.takeIf { !red }
            if (elapsed != null) {
                val line = height - (1 - elapsed) * full
                // The line starts after the words where it would strike them through.
                val through = line > top + 4 && line < below + 5
                val from = if (through) pad + min(measure(of, 13f, label), width - 2 * pad) + 8 else 0f
                dashes(line, (if (filled) on else colors.ink).copy(alpha = 0.6f).toArgb(), from)
                val at = height - max(level + 16, (1 - elapsed) * full + 6)
                if (wide && at > top + 36) {
                    // Beside the button where it would run into it.
                    val right = if (at > height - pad - across - 4) width - pad - across - 10 else width - pad
                    text(resources.getString(R.string.even_pace), right, at, 13f, label, ink, Paint.Align.RIGHT)
                }
            }
            // The button stands in the liquid, so it takes the liquid's colors turned about; over budget, the words'.
            val (face, sign) = when {
                filled -> accent to onAccent
                red -> colors.onOverWash.toArgb() to colors.overWash.toArgb()
                else -> onAccent to accent
            }
            plus(width - pad, height - pad - across, across, face, sign)
            return Add.Bottom
        }

        WidgetChart.Days -> {
            card()
            val button = if (wide) 40f else 36f
            val room = width - 2 * pad - button - if (wide) 10 else 6
            figureAndWord(if (wide) 28f else 24f, pad + rise(26f), room, ink, muted)
            var from = pad + button + 8
            if (wide && height >= 140) {
                text(listOfNotNull(words.pace, words.days).joinToString(", "), pad, pad + rise(26f) + 19 * textScale, 13f, label, muted, room = room)
                from = max(from, pad + rise(26f) + 30 * textScale)
            }
            val to = height - pad - 16
            val bars = dayBars(standing, today, if (standing.gone == null) 4f else 2.2f)
            // Many bars on a small widget get thinner gaps, so that they don't take all the width.
            val gap = min(if (bars.size > 40 || !wide) 1f else 3f, (width - 2 * pad) / bars.size * 0.3f)
            val each = (width - 2 * pad - gap * (bars.size - 1)) / bars.size
            bars.forEachIndexed { i, bar ->
                val x = pad + i * (each + gap)
                val outline = bar.state == DayState.Ahead && each >= 6f
                val color = when (bar.state) {
                    DayState.Past -> if (filled) on.copy(alpha = 0.55f).toArgb() else meter
                    DayState.Today -> ink
                    DayState.Ahead -> when {
                        filled -> on.copy(alpha = if (outline) 0.7f else 0.3f).toArgb()
                        outline -> muted
                        else -> colors.muted.copy(alpha = 0.4f).toArgb()
                    }
                }
                if (to > from) dayBar(x, to - (to - from) * bar.height, x + each, to, color, outline)
            }
            text(shortDate(standing.period.first, today), pad, bottom + 1, 11f, label, muted)
            text(shortDate(standing.period.last, today), width - pad, bottom + 1, 11f, label, muted, Paint.Align.RIGHT)
            plus(width - pad, pad, button, accent, onAccent)
            return Add.Top
        }
    }
}

/** When a charge falls due, as the widget puts it. */
private fun Resources.dueWords(due: LocalDate, today: LocalDate, withYear: Boolean): String {
    val days = daysUntil(today, due)
    return when {
        days < -1 -> getString(R.string.widget_due_since, shortDate(due, today))
        days == -1 -> getString(R.string.widget_due_yesterday)
        days == 0 -> getString(R.string.today)
        days == 1 -> getString(R.string.tomorrow)
        days <= 14 -> getQuantityString(R.plurals.in_days, days, days)
        // A date in its own year is written without it.
        else -> shortDate(due, if (withYear) today else due)
    }
}

/** For a picture drawn at another size than its own. */
private val SMOOTH = Paint(Paint.FILTER_BITMAP_FLAG)

/** Draws the upcoming charges, as many as there is room for, and says what was drawn. */
internal fun Painter.subscriptions(subs: List<SubFigure>, today: LocalDate): String {
    background(colors.card.toArgb())
    val pad = 16f
    val tile = 34f
    val rows = subs.take(((height - 2 * pad + 10) / (tile + 10)).toInt().coerceAtLeast(1))
    // Spread over the height, but not so far that they stop reading as one list.
    val step = if (rows.size < 2) 0f else min((height - 2 * pad - tile) / (rows.size - 1), tile + 20)
    val start = if (rows.size < 2) (height - tile) / 2 else (height - tile - step * (rows.size - 1)) / 2
    val ink = colors.ink.toArgb()
    val muted = colors.muted.toArgb()
    val spoken = rows.mapIndexed { i, sub ->
        val y = start + i * step
        val mark = if (colors.isDark) sub.night ?: sub.tile else sub.tile
        mark?.let { canvas.drawBitmap(it, null, RectF(pad, y, pad + tile, y + tile), SMOOTH) }
        val x = pad + tile + 10
        val narrow = width < 230f
        val due = resources.dueWords(sub.due, today, withYear = !narrow)
        val late = sub.due < today
        val amount = if (narrow) -10f else text(sub.amount, width - pad, y + 22, 15f, number, ink, Paint.Align.RIGHT, width * 0.4f)
        val room = width - pad - amount - 10 - x
        name(sub.name, x, y + 15, 14f, strong, ink, room)
        if (narrow) {
            // The amount comes first there, so it's never the part that gets cut. What follows is the
            // day in words, or else just its date, or nothing. A late one is then red.
            val short = shortDate(sub.due, sub.due)
            val left = room - measure(sub.amount, 12f, number) - 8
            val said = listOf(due, short).firstOrNull { measure(it, 12f, label) <= left }
            val told = said == due
            val red = colors.over.toArgb()
            val lead = text(sub.amount, x, y + 31, 12f, number, if (late && said == null) red else ink, room = room) + 8
            said?.let { text(it, x + lead, y + 31, 12f, label, if (late && !told) red else muted) }
        } else {
            name(due, x, y + 31, 12f, label, muted, room)
        }
        "${sub.name}, $due, ${sub.amount}"
    }
    return spoken.joinToString(". ")
}
