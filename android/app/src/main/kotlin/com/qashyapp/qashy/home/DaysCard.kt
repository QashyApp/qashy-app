package com.qashyapp.qashy.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.shortDate
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The budget's period as a bar a day. Days still to come are stubs. */
@Composable
fun DaysCard(standing: Standing, today: LocalDate, past: Boolean, line: String, spoken: String) {
    val bars = remember(standing, today, past) { dayBars(standing, today, if (past) 4f else 2.2f) }
    // They come up the first time they are seen, and are simply there when they are scrolled back to.
    var filled by rememberSaveable { mutableStateOf(false) }
    val heights = remember(bars.size) { bars.map { Animatable(if (filled) it.height else 0f) } }
    LaunchedEffect(bars) {
        filled = true
        // With animations off they are there at once, rather than popping in one by one.
        val still = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        bars.forEachIndexed { i, bar ->
            launch {
                // They come up one after another, and later changes move together.
                if (heights[i].value == 0f && !still) delay(i * 14L)
                heights[i].animateTo(bar.height, spring(dampingRatio = 0.6f, stiffness = 200f))
            }
        }
    }
    val over = standing.left < 0
    val now = bars.indexOfFirst { it.state == DayState.Today }
    val spent = if (over) Qashy.colors.over else Qashy.colors.mark
    val ink = Qashy.colors.ink
    val muted = Qashy.colors.muted

    Column(
        Modifier
            .fillMaxWidth()
            .height(Qashy.room.card)
            .pane(Qashy.colors.well, rounded(32.dp))
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(line, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        val glows = Qashy.glass != null
        // Shorter rather than push the dates out, when large text takes more lines.
        Canvas(Modifier.weight(1f, fill = false).fillMaxWidth().height(Qashy.room.card - 78.dp)) {
            val gap = if (bars.size > 40) 1.dp.toPx() else 3.dp.toPx()
            val width = (size.width - gap * (bars.size - 1)) / bars.size
            val top = CornerRadius(4.dp.toPx())
            val foot = CornerRadius(2.dp.toPx())
            val path = Path()
            bars.forEachIndexed { i, bar ->
                val height = heights[i].value.coerceIn(0f, 1f) * size.height
                if (height <= 0f) return@forEachIndexed
                val x = i * (width + gap)
                path.reset()
                path.addRoundRect(
                    RoundRect(
                        Rect(x, size.height - height, x + width, size.height),
                        topLeft = top,
                        topRight = top,
                        bottomRight = foot,
                        bottomLeft = foot,
                    ),
                )
                val color = if (bar.state == DayState.Today && !over) ink else spent
                val alpha = dayBarAlpha(bar.state, over, now >= 0)
                if (bar.state == DayState.Ahead) {
                    drawPath(path, muted.copy(alpha = 0.35f))
                } else if (glows) {
                    // A column of glass: bright at its top, thinner toward its foot.
                    drawPath(
                        path,
                        Brush.verticalGradient(
                            listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.5f)),
                            size.height - height,
                            size.height,
                        ),
                    )
                } else {
                    drawPath(path, color.copy(alpha = alpha))
                }
            }
        }
        Axis(
            first = shortDate(standing.period.first, today),
            today = if (now < 0) "" else stringResource(R.string.today_on, shortDate(today, today)),
            at = (now + 0.5f) / bars.size,
            last = shortDate(standing.period.last, today),
        )
    }
}

/** How strong a bar is drawn. Over budget the past ones are washed while there is a today to stand out. */
internal fun dayBarAlpha(state: DayState, over: Boolean, hasToday: Boolean): Float =
    if (over && hasToday && state == DayState.Past) 0.55f else 1f

/** The first and last days at the ends, today's under its own bar. An end makes way for it. */
@Composable
private fun Axis(first: String, today: String, at: Float, last: String) {
    val muted = Qashy.colors.muted
    Layout(
        content = { listOf(first, today, last).forEach { Text(it, color = muted, fontSize = 12.sp, maxLines = 1) } },
        modifier = Modifier.fillMaxWidth(),
    ) { texts, constraints ->
        val (start, now, end) = texts.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val gap = 6.dp.roundToPx()
        val x = (width * at - now.width / 2f).roundToInt().coerceIn(0, (width - now.width).coerceAtLeast(0))
        layout(width, maxOf(start.height, now.height, end.height)) {
            // Placed from the left whatever the language, as the bars are drawn.
            if (now.width == 0 || x >= start.width + gap) start.place(0, 0)
            if (now.width == 0 || x + now.width + gap <= width - end.width) end.place(width - end.width, 0)
            now.place(x, 0)
        }
    }
}
