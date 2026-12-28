package com.qashyapp.qashy.shell

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.BarStyle
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.PlusPlace
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.ambient

/**
 * A page of setup with the bar and the + at its foot as [look] has them, to be seen and not pressed, and
 * [button] above them. [page] is told how much of its foot they take. It fades out there, but runs on
 * for the bar's glass, which would otherwise have nothing to bend.
 */
@Composable
internal fun WithBar(look: Look, button: @Composable () -> Unit, page: @Composable (foot: Dp) -> Unit) {
    val pill = look.bar == BarStyle.Pill
    val glass = Qashy.glass
    val background = Qashy.colors.background
    // The lights lie behind the whole of setup, so the glass is given a picture of the page with them.
    val behind = rememberLayerBackdrop {
        if (glass != null) ambient(background, glass)
        drawContent()
    }
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // As wide as the bar is in the app, which on a tablet is wider than setup.
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val fit = fitBar(look, window)
    val floating by animateFloatAsState(if (pill) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "float")
    val height by animateDpAsState(fit.height, spring(stiffness = Spring.StiffnessMediumLow), label = "height")
    val barTop = fit.height + if (pill) pillBottom(inset) else inset
    val corner = look.plusAt == PlusPlace.Corner
    // Large text makes the button taller.
    val foot = glide(barTop + 88.dp + with(LocalDensity.current) { 16.sp.toDp() }.coerceAtLeast(16.dp))
    Box(Modifier.fillMaxSize()) {
        val faded = Modifier.drawWithContent {
            val from = size.height - foot.toPx()
            drawIntoCanvas { it.saveLayer(size.toRect(), Paint()) }
            drawContent()
            drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), from, from + 16.dp.toPx()), blendMode = BlendMode.DstIn)
            drawIntoCanvas { it.restore() }
        }
        Box(if (glass == null) faded else faded.layerBackdrop(behind)) { page(foot) }
        // What has faded out takes no touch.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(foot - 16.dp).pointerInput(Unit) {})
        // Beside a + in the corner, level with it, or else right above the bar.
        val side = Qashy.room.side
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = side, end = glide(if (corner) side + 80.dp else side), bottom = glide(barTop + if (corner) 24.dp else 16.dp)),
        ) {
            button()
        }
        // A picture, which a screen reader has nothing to do with.
        Box(Modifier.align(Alignment.Center).requiredWidth(window).clearAndSetSemantics {}) {
            Floats(
                look,
                Tab.Home,
                fit,
                height,
                floating,
                inset,
                Add(R.string.add_expense) {},
                shown = { 1f },
                onSelect = null,
                behind.takeIf { glass != null },
                grow = null,
            )
        }
    }
}
