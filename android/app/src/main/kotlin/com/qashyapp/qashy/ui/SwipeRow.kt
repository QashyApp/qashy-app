package com.qashyapp.qashy.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Swipe
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.rounded
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long a row that was sent away may take to go. */
internal const val STILL_HERE_MILLIS = 1_000L

/** What a swipe one way does. A [destructive] one takes the row away with it, and a [quiet] one is toned down. */
class SwipeAction(val label: String, val destructive: Boolean = false, val quiet: Boolean = false, val run: () -> Unit)

/** What [swipe] does on a row that can do these, or null where the row stays put. [own] is what only its list has. */
@Composable
fun swipeAction(swipe: Swipe, delete: () -> Unit, edit: () -> Unit, duplicate: () -> Unit, own: SwipeAction? = null) =
    when (swipe) {
        Swipe.Delete -> SwipeAction(stringResource(R.string.delete), destructive = true, run = delete)
        Swipe.Edit -> SwipeAction(stringResource(R.string.edit), run = edit)
        Swipe.Duplicate -> SwipeAction(stringResource(R.string.duplicate), quiet = true, run = duplicate)
        Swipe.Own -> own
        Swipe.Off -> null
    }

/**
 * A row that swipes each way to do something, showing what as it goes. A side without an action
 * does not move.
 */
@Composable
fun SwipeRow(
    toLeft: SwipeAction?,
    toRight: SwipeAction?,
    modifier: Modifier = Modifier,
    shape: Shape = rounded(22.dp),
    /** Whether what is swiped is cut off at the row's own edges, where something lies beside it. */
    inPlace: Boolean = false,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val glass = Qashy.glass != null
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { 96.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(0f) }
    val armed = abs(drag) >= far
    // The drag outlives the composition it began in.
    val left by rememberUpdatedState(toLeft)
    val right by rememberUpdatedState(toRight)

    Box(
        modifier
            // Only while swiped: a row at rest may swell past its edges under a finger.
            .graphicsLayer {
                clip = inPlace && drag != 0f
                this.shape = shape
            }
            .fillMaxWidth()
            .onSizeChanged { width = it.width.toFloat() }
            .semantics {
                customActions = listOfNotNull(toRight, toLeft).distinctBy { it.label }.map { action ->
                    CustomAccessibilityAction(action.label) { action.run(); true }
                }
            },
    ) {
        val shown = if (drag < 0) toLeft else toRight
        if (drag != 0f && shown != null) {
            Box(
                Modifier
                    .matchParentSize()
                    // Glass cards are see-through: the action keeps to what the card has uncovered.
                    .then(if (glass) Modifier.outside(shape) { drag } else Modifier)
                    .clip(shape)
                    .background(
                        when {
                            shown.destructive -> Qashy.colors.over
                            shown.quiet -> Qashy.colors.pill
                            else -> Qashy.colors.accent
                        },
                    )
                    .padding(horizontal = 24.dp),
                contentAlignment = if (drag < 0) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Text(
                    shown.label,
                    Modifier.graphicsLayer {
                        val scale = if (armed) 1.15f else 0.9f
                        scaleX = scale
                        scaleY = scale
                    },
                    color = when {
                        shown.destructive -> Qashy.colors.background
                        shown.quiet -> Qashy.colors.ink
                        else -> Qashy.colors.onAccent
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Box(
            Modifier
                // Right is to the right in every language.
                .offset { IntOffset(drag.roundToInt(), 0) }
                .draggable(
                    rememberDraggableState { delta ->
                        val was = abs(drag) >= far
                        var next = drag + delta
                        if (left == null) next = next.coerceAtLeast(0f)
                        if (right == null) next = next.coerceAtMost(0f)
                        drag = next
                        // A tick as the swipe becomes one that will count, and as it stops being one.
                        if (was != abs(drag) >= far) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    },
                    Orientation.Horizontal,
                    // Off both ways, the drag is left to what is around the row.
                    enabled = toLeft != null || toRight != null,
                    reverseDirection = false,
                    onDragStopped = {
                        val at = drag
                        val action = if (at <= -far) left else if (at >= far) right else null
                        scope.launch {
                            if (action?.destructive == true) {
                                animate(drag, if (at < 0) -width else width, animationSpec = tween(160)) { value, _ ->
                                    drag = value
                                }
                                action.run()
                                // Still here a moment later: it wasn't deleted after all, so it comes back.
                                delay(STILL_HERE_MILLIS)
                                animate(drag, 0f) { value, _ -> drag = value }
                            } else {
                                action?.run?.invoke()
                                animate(drag, 0f, animationSpec = spring(dampingRatio = 0.7f)) { value, _ ->
                                    drag = value
                                }
                            }
                        }
                    },
                ),
        ) {
            content()
        }
    }
}

/** Keeps what is drawn out from under a card of [shape] that has moved [by] sideways. */
private fun Modifier.outside(shape: Shape, by: () -> Float) = drawWithCache {
    val card = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val moved = Path()
    onDrawWithContent {
        moved.rewind()
        moved.addPath(card, Offset(by(), 0f))
        clipPath(moved, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
    }
}
