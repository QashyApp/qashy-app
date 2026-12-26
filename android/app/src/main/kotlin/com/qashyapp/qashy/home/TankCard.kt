package com.qashyapp.qashy.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.theme.Qashy

/** How high a full tank stands. */
private val FULL = 150.dp

/** What is left standing in a tank that is over budget. */
private val SPILLED = 28.dp

/**
 * The budget as a tank that drains as it is spent, red once it is overspent. The dashed line is
 * where even spending would have left it by today; a month that has ended or is overspent has none.
 */
@Composable
fun TankCard(standing: Standing, past: Boolean, line: String, spoken: String) {
    val over = standing.left < 0
    val share = when {
        over -> SPILLED / FULL
        standing.limit <= 0 -> 0f
        else -> (standing.left.toFloat() / standing.limit).coerceIn(0f, 1f)
    }
    val level = remember { Animatable(0f) }
    LaunchedEffect(share) { level.animateTo(share, spring(dampingRatio = 0.6f, stiffness = 90f)) }
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(4500, easing = LinearEasing)),
        label = "phase",
    )
    val elapsed = standing.elapsed?.takeIf { !past && !over }
    val liquid by animateColorAsState(if (over) Qashy.colors.over else Qashy.colors.accent, label = "liquid")
    val card by animateColorAsState(if (over) Qashy.colors.overWash else Qashy.colors.well, label = "card")
    val ink by animateColorAsState(if (over) Qashy.colors.onOverWash else Qashy.colors.ink, label = "ink")

    Box(
        Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(card)
            .clearAndSetSemantics { contentDescription = spoken }
            .drawWithCache {
                val period = 195.dp.toPx()
                val rest = 7.dp.toPx()
                val bottom = 14.dp.toPx()
                val wave = Path().apply {
                    var x = 0f
                    moveTo(x, bottom)
                    lineTo(x, rest)
                    // One more than fills the card, for the part that slides off its left.
                    while (x < size.width + period) {
                        quadraticTo(x + period / 4, -1.dp.toPx(), x + period / 2, rest)
                        quadraticTo(x + period * 3 / 4, 15.dp.toPx(), x + period, rest)
                        x += period
                    }
                    lineTo(x, bottom)
                    close()
                }
                val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                onDrawBehind {
                    val height = level.value.coerceAtLeast(0f) * FULL.toPx()
                    if (height > 0.5f) {
                        val surface = size.height - height
                        drawRect(liquid, Offset(0f, surface), Size(size.width, height))
                        translate(-phase * period, surface - 13.dp.toPx()) { drawPath(wave, liquid) }
                    }
                    if (elapsed != null) {
                        val y = size.height - (1 - elapsed) * FULL.toPx()
                        drawLine(ink.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), pathEffect = dashes)
                    }
                }
            },
    ) {
        if (elapsed != null) {
            Text(
                stringResource(R.string.even_pace),
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp)
                    // Clear of both the line and the water.
                    .offset {
                        val above = maxOf(FULL * level.value + 20.dp, FULL * (1 - elapsed) + 10.dp)
                        IntOffset(0, -above.roundToPx())
                    },
                color = ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            line,
            Modifier.padding(start = 18.dp, top = 16.dp, end = 18.dp),
            color = ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
