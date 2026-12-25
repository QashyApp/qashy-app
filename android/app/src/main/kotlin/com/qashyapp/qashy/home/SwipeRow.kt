package com.qashyapp.qashy.home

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.qashyapp.qashy.theme.Qashy
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val SHAPE = RoundedCornerShape(22.dp)

/** A row that swipes left to delete and right to edit, showing which as it goes. */
@Composable
fun SwipeRow(onDelete: () -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { 96.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(0f) }
    val armed = abs(drag) >= far
    val delete = stringResource(R.string.delete)
    val edit = stringResource(R.string.edit)

    Box(
        modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width.toFloat() }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(edit) { onEdit(); true },
                    CustomAccessibilityAction(delete) { onDelete(); true },
                )
            },
    ) {
        if (drag != 0f) {
            val deleting = drag < 0
            Box(
                Modifier
                    .matchParentSize()
                    .clip(SHAPE)
                    .background(if (deleting) Qashy.colors.over else Qashy.colors.accent)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (deleting) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Text(
                    if (deleting) delete else edit,
                    Modifier.graphicsLayer {
                        val scale = if (armed) 1.15f else 0.9f
                        scaleX = scale
                        scaleY = scale
                    },
                    color = if (deleting) Qashy.colors.background else Qashy.colors.onAccent,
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
                        drag += delta
                        // A tick as the swipe becomes one that will count, and as it stops being one.
                        if (was != abs(drag) >= far) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    },
                    Orientation.Horizontal,
                    reverseDirection = false,
                    onDragStopped = {
                        val at = drag
                        scope.launch {
                            if (at <= -far) {
                                animate(drag, -width, animationSpec = tween(160)) { value, _ -> drag = value }
                                onDelete()
                            } else {
                                if (at >= far) onEdit()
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
