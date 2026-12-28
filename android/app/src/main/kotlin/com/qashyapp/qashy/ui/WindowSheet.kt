package com.qashyapp.qashy.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Glass
import com.qashyapp.qashy.theme.OnSheet
import com.qashyapp.qashy.theme.Qashy
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** The + that was tapped: where it is in the window, how round, and how big its plus is, in pixels. */
class Plus(val at: Rect, val corner: Float, val icon: Float)

/** The sheets that live in the app's own window: how many are up, and where the next one comes from. */
@Stable
class SheetHost {
    var up by mutableIntStateOf(0)
        internal set
    private var from: Plus? = null

    /** The sheet about to open grows out of [plus]. */
    fun growFrom(plus: Plus) {
        from = plus
    }

    internal fun take(): Plus? = from.also { from = null }
}

internal val LocalSheetHost = staticCompositionLocalOf { SheetHost() }

/** What lies under a sheet of the window: blurred under glass, and out of reach of a reader and of keys. */
@Composable
fun CoveredBySheet(host: SheetHost, content: @Composable BoxScope.() -> Unit) {
    val covered by remember(host) { derivedStateOf { host.up > 0 } }
    Box(
        Modifier
            .fillMaxSize()
            .blurredWhen(covered)
            .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)
            .focusProperties { onEnter = { if (covered) cancelFocusChange() } }
            .focusGroup(),
    ) {
        // Told to what moves for good, which rests while it is covered.
        CompositionLocalProvider(LocalSheetHost provides host) { content() }
    }
}

/**
 * A sheet in the app's own window, for the ones the + opens: a sheet in a window of its own could not
 * grow out of a button. Like the others it dims what is behind it, and goes with a tap outside, a swipe
 * down or back. Under glass, one the + opened grows out of it, and goes back into it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WindowSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) {
    val host = LocalSheetHost.current
    val from = remember { host.take() }
    // Not saved: what an earlier sheet was doing must not be how the next one starts.
    val density = LocalDensity.current
    val state = remember {
        SheetState(
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            // Material's own.
            positionalThreshold = { with(density) { 56.dp.toPx() } },
            velocityThreshold = { with(density) { 125.dp.toPx() } },
            initialValue = if (from != null) SheetValue.Expanded else SheetValue.Hidden,
        )
    }
    // 0 is the + it came from, 1 the whole sheet. Its words come a little behind.
    val grown = remember { Animatable(if (from != null) 0f else 1f) }
    val words = remember { Animatable(if (from != null) 0f else 1f) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val dismissed by rememberUpdatedState(onDismiss)

    LaunchedEffect(Unit) {
        focus.clearFocus()
        if (from == null) {
            state.show()
        } else {
            launch { words.animateTo(1f, tween(280, delayMillis = 100)) }
            grown.animateTo(1f, tween(440, easing = Overshoot))
        }
    }

    fun leave(then: () -> Unit) {
        // Once only: a second tap on the way out must not add the same thing twice.
        if (leaving) return
        leaving = true
        keyboard?.hide()
        scope.launch {
            if (from == null) {
                state.hide()
            } else {
                launch { words.animateTo(0f, tween(110)) }
                grown.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
            }
        }.invokeOnCompletion { then() }
    }

    val here by remember { derivedStateOf { state.targetValue != SheetValue.Hidden } }
    if (here && !leaving) {
        DisposableEffect(host) {
            host.up++
            onDispose { host.up-- }
        }
    }
    val dim by animateFloatAsState(if (here) 1f else 0f, tween(220), label = "dim")
    if (from == null) {
        // Material's own back works only while the sheet is more than half in. This one, which comes
        // before it and so gives way to it, holds back off the screens for the rest of the way.
        BackHandler { leave(dismissed) }
    } else {
        // Stays on while the sheet leaves, so that a second back doesn't go on to close the app.
        PredictiveBackHandler { steps ->
            try {
                // It gives a little toward the + while back is being swiped.
                steps.collect { if (!leaving) grown.snapTo(1f - 0.12f * it.progress) }
                leave(dismissed)
            } catch (error: CancellationException) {
                // The gesture's own coroutine is over with it, so the way back runs in the sheet's.
                if (!leaving) {
                    scope.launch { words.animateTo(1f) }
                    scope.launch { grown.animateTo(1f) }
                }
                throw error
            }
        }
    }

    val glass = Qashy.glass
    val frosted = glass != null && LocalBlurOn.current
    val scrim = BottomSheetDefaults.ScrimColor
    val close = stringResource(R.string.close_sheet)
    Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
        Box(
            Modifier
                .fillMaxSize()
                // The color brings its own strength.
                .drawBehind { drawRect(scrim, alpha = dim * grown.value.coerceIn(0f, 1f)) }
                .pointerInput(Unit) { detectTapGestures { leave(dismissed) } }
                .semantics {
                    contentDescription = close
                    role = Role.Button
                    onClick {
                        leave(dismissed)
                        true
                    }
                },
        )
        Box(Modifier.fillMaxSize().then(if (from != null) Modifier.grownFrom(from, state, { grown.value }, glass) else Modifier)) {
            // Its own box, so that the sheet stops short of the status bar.
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
                BottomSheet(
                    modifier = Modifier.align(Alignment.TopCenter),
                    state = state,
                    onDismissRequest = dismissed,
                    gesturesEnabled = !leaving,
                    backHandlerEnabled = from == null,
                    contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
                    containerColor = if (frosted) Qashy.colors.sheet.copy(alpha = glass.sheet) else Qashy.colors.sheet,
                    dragHandle = { if (glass == null) BottomSheetDefaults.DragHandle() else LitHandle(glass) },
                ) {
                    Column(
                        Modifier.graphicsLayer {
                            alpha = words.value.coerceIn(0f, 1f)
                            translationY = (1f - words.value) * 22.dp.toPx()
                        },
                    ) {
                        OnSheet { content(::leave) }
                    }
                }
            }
        }
        // What is saved is read once the sheet has gone: no key may still change it on the way.
        if (leaving) TouchShield(Modifier.fillMaxSize())
    }
}

/** Quick out of the +, a touch too far, and settling. */
private val Overshoot = CubicBezierEasing(0.24f, 1.08f, 0.32f, 1f)

/**
 * Shows only as much of the sheet as has grown out of the +, from the button's own shape to the sheet's.
 * It starts in the button's color, plus and all, so that it is the button that opens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Modifier.grownFrom(from: Plus, state: SheetState, grown: () -> Float, glass: Glass?): Modifier {
    val density = LocalDensity.current
    val top = WindowInsets.safeDrawing.getTop(density)
    val accent = Qashy.colors.accent.copy(alpha = if (glass == null) 1f else 0.86f)
    val ink = ColorFilter.tint(Qashy.colors.onAccent)
    val sign = rememberVectorPainter(Icons.plus)
    val widest = with(density) { BottomSheetDefaults.SheetMaxWidth.toPx() }
    val round = MaterialTheme.shapes.extraLarge.topStart.toPx(Size.Unspecified, density)

    fun piece(size: Size, way: Float): Rect {
        val wide = minOf(size.width, widest)
        val left = (size.width - wide) / 2
        val head = top + runCatching { state.requireOffset() }.getOrDefault(size.height)
        // Below the screen's foot, so that the sheet's lower corners are never seen.
        return lerp(from.at, Rect(left, head, left + wide, size.height + round), way)
    }

    fun corner(way: Float) = lerp(from.corner, round, way.coerceIn(0f, 1f))

    return graphicsLayer {
        val way = grown()
        if (way != 1f) {
            clip = true
            shape = Piece(piece(size, way), corner(way))
        }
    }.drawWithContent {
        drawContent()
        val way = grown()
        if (way == 1f) return@drawWithContent
        val at = piece(size, way)
        val button = (1f - way / 0.45f).coerceIn(0f, 1f)
        if (button > 0f) {
            drawRect(accent, at.topLeft, at.size, alpha = button)
            translate(at.center.x - from.icon / 2, at.center.y - from.icon / 2) {
                with(sign) { draw(Size(from.icon, from.icon), alpha = button, colorFilter = ink) }
            }
        }
        if (glass != null) {
            drawRoundRect(
                glass.rim,
                at.topLeft,
                at.size,
                CornerRadius(corner(way)),
                style = Stroke(1.dp.toPx()),
                alpha = (1f - way).coerceIn(0f, 1f),
            )
        }
    }
}

private data class Piece(val at: Rect, val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(at, CornerRadius(corner)))
}
