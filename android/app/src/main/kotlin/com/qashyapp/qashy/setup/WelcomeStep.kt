package com.qashyapp.qashy.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.QuietButton
import kotlinx.coroutines.delay

private val roll = CubicBezierEasing(0.2f, 1.2f, 0.3f, 1f)

/** The logo rolls in, large, across the top; the name and buttons rise below it. */
@Composable
internal fun WelcomeStep(problem: Int?, onStart: () -> Unit, onRestore: () -> Unit, onCopy: () -> Unit) {
    val entry = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entry.animateTo(1f, tween(1100, easing = roll)) }

    val mark = painterResource(R.drawable.ic_mark)
    val tint = ColorFilter.tint(Qashy.colors.accent)
    val logo = stringResource(R.string.logo)
    // Where the top of the name is, once laid out.
    var nameTop by remember { mutableFloatStateOf(Float.MAX_VALUE) }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = logo }) {
            // Upright it spills off the top. On its side it moves to the right, clear of the name.
            val wide = size.width > size.height
            val top = if (wide) 0f else -48.dp.toPx()
            // The drawing ends nine tenths of the way down its square, above which the name starts.
            val clear = (nameTop - top) / 0.9f
            // A name scrolled above the top leaves no room, and a drawing cannot have a negative side.
            val side = (if (wide) size.height else minOf(size.width * 1.385f, size.height * 0.64f, clear))
                .coerceAtLeast(0f)
            val left = if (wide) size.width - side * 0.95f else -side * 0.219f
            val t = entry.value
            val grow = 0.8f + 0.2f * t
            val centre = Offset(side / 2, side / 2)
            withTransform({
                translate(left = left, top = top)
                rotate(-40f * (1 - t), pivot = centre)
                scale(grow, grow, pivot = centre)
            }) {
                with(mark) { draw(Size(side, side), alpha = t.coerceIn(0f, 1f), colorFilter = tint) }
            }
        }
        val scroll = rememberScrollState()
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .verticalScroll(scroll)
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The last line stays while it fades away.
            var line by remember { mutableIntStateOf(R.string.sync_permission) }
            if (problem != null) line = problem
            AnimatedVisibility(problem != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                Text(
                    stringResource(line),
                    color = Qashy.colors.background,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .background(Qashy.colors.ink, rounded(18.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
            Text(
                stringResource(R.string.app_name),
                style = QashyText.title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 96.sp,
                lineHeight = 96.sp,
                letterSpacing = (-0.04).em,
                modifier = Modifier
                    .onGloballyPositioned { nameTop = it.positionInRoot().y }
                    .rise { entry.value }
                    .semantics { heading() },
            )
            Text(
                stringResource(R.string.tagline),
                color = Qashy.colors.muted,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                modifier = Modifier.widthIn(max = 300.dp).padding(bottom = 16.dp).rise { entry.value },
            )
            PrimaryButton(stringResource(R.string.get_started), onStart)
            QuietButton(stringResource(R.string.restore), onClick = onRestore)
            QuietButton(stringResource(R.string.copy_device), onClick = onCopy)
        }
    }
}

/** Fades up into place during the second half of the entrance. */
private fun Modifier.rise(progress: () -> Float): Modifier = graphicsLayer {
    val t = ((progress() - 0.3f) / 0.7f).coerceIn(0f, 1f)
    alpha = t
    translationY = (1 - t) * 14.dp.toPx()
}
