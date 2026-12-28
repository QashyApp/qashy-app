package com.qashyapp.qashy.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.lit
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.LocalSheetHost
import kotlinx.coroutines.flow.collectLatest

/** How far below the top a full tank stays, clear of the words. */
private val HEADROOM = 46.dp

/** What is left standing in a tank that is over budget. */
private val SPILLED = 28.dp

/** How long a wave takes to pass, in milliseconds. */
private const val WAVE = 4500

/**
 * The budget as a tank that drains as it is spent, red once it is overspent. The dashed line is
 * where even spending would have left it by today; a month that has ended or is overspent has none.
 */
@Composable
fun TankCard(standing: Standing, past: Boolean, line: String, spoken: String) {
    val over = standing.left < 0
    val tall = Qashy.room.card
    // Large text takes more of the top.
    val full = tall - HEADROOM * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
    val share = when {
        // Read against the roomy tank, so that changing the room doesn't set the water moving.
        over -> SPILLED / (196.dp - HEADROOM)
        standing.limit <= 0 -> 0f
        else -> (standing.left.toFloat() / standing.limit).coerceIn(0f, 1f)
    }
    // It fills the first time it is seen, and is simply there when it is scrolled back to.
    var filled by rememberSaveable { mutableStateOf(false) }
    val level = remember { Animatable(if (filled) share else 0f) }
    LaunchedEffect(share) {
        filled = true
        level.animateTo(share, spring(dampingRatio = 0.6f, stiffness = 90f))
    }
    var phase by remember { mutableFloatStateOf(0f) }
    val window = LocalWindowInfo.current
    val sheets = LocalSheetHost.current
    LaunchedEffect(window, sheets) {
        // The water lies still while there is none, or while something is over it, and goes on from where it was.
        snapshotFlow { level.value > 0f && window.isWindowFocused && sheets.up == 0 }.collectLatest { moving ->
            if (!moving) return@collectLatest
            val from = StartOffset((phase * WAVE).toInt(), StartOffsetType.FastForward)
            animate(0f, 1f, animationSpec = infiniteRepeatable(tween(WAVE, easing = LinearEasing), initialStartOffset = from)) { at, _ -> phase = at }
        }
    }
    val elapsed = standing.elapsed?.takeIf { !past && !over }
    val liquid by animateColorAsState(if (over) Qashy.colors.over else Qashy.colors.accent, label = "liquid")
    val card by animateColorAsState(if (over) Qashy.colors.overWash else Qashy.colors.well, label = "card")
    val ink by animateColorAsState(if (over) Qashy.colors.onOverWash else Qashy.colors.ink, label = "ink")
    // What the words in the water are written in.
    val sunk = Qashy.colors.onAccent
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
    val pace = stringResource(R.string.even_pace)
    val glass = Qashy.glass
    val shape = rounded(32.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .height(tall)
            .clip(shape)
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
                val words = measurer.measure(pace, style)
                onDrawBehind {
                    val height = level.value.coerceAtLeast(0f) * full.toPx()
                    val surface = size.height - height
                    val wavy = height > 0.5f
                    if (wavy) {
                        if (glass == null) {
                            drawRect(liquid, Offset(0f, surface), Size(size.width, height))
                            translate(-phase * period, surface - 13.dp.toPx()) { drawPath(wave, liquid) }
                        } else {
                            // Under glass the water is clearer the deeper it goes, though not so clear that words in it fade.
                            val deep = Brush.verticalGradient(listOf(liquid.copy(alpha = 0.94f), liquid.copy(alpha = 0.76f)), surface, size.height)
                            drawRect(deep, Offset(0f, surface), Size(size.width, height))
                            // Cut off at the surface: see-through water laid twice over itself would leave a line.
                            clipRect(bottom = surface) {
                                translate(-phase * period, surface - 13.dp.toPx()) { drawPath(wave, liquid.copy(alpha = 0.94f)) }
                            }
                        }
                    }
                    if (elapsed != null) {
                        val y = size.height - (1 - elapsed) * full.toPx()
                        drawLine(ink.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), pathEffect = dashes)
                        // The words sit on their line, and change ink where the water covers them.
                        val end = if (layoutDirection == LayoutDirection.Rtl) 18.dp.toPx() else size.width - 18.dp.toPx() - words.size.width
                        val at = Offset(end, y - words.size.height - 2.dp.toPx())
                        drawText(words, ink, at)
                        if (wavy) {
                            clipRect(top = surface) { drawText(words, sunk, at) }
                            val across = -phase * period
                            val down = surface - 13.dp.toPx()
                            translate(across, down) {
                                clipPath(wave) { drawText(words, sunk, at - Offset(across, down)) }
                            }
                        }
                    }
                }
            }
            .then(if (glass != null) Modifier.lit(shape, glass) else Modifier),
    ) {
        Text(
            line,
            Modifier.padding(start = 18.dp, top = 16.dp, end = 18.dp),
            color = ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
