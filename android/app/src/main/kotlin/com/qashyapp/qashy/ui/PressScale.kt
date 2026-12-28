package com.qashyapp.qashy.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.theme.LocalCorners
import com.qashyapp.qashy.theme.corner
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** The app's touch feedback: whatever is pressed dips and springs back. */
object PressScale : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressScaleNode(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = -1
}

private class PressScaleNode(private val source: InteractionSource) :
    Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    private val zoom = Animatable(1f)
    private var focused = false

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> zoom.animateTo(0.95f, tween(90))
                    // Started at once, so that a press right behind it takes over from it and not the reverse.
                    is PressInteraction.Release, is PressInteraction.Cancel ->
                        launch(start = CoroutineStart.UNDISPATCHED) { zoom.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f)) }
                    is FocusInteraction.Focus -> setFocused(true)
                    is FocusInteraction.Unfocus -> setFocused(false)
                }
            }
        }
    }

    private fun setFocused(value: Boolean) {
        focused = value
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        scale(zoom.value) { this@draw.drawContent() }
        // Keyboard focus needs to stay visible.
        if (focused) {
            val radius = corner(16.dp, currentValueOf(LocalCorners)).toPx()
            drawRoundRect(Color.Gray.copy(alpha = 0.24f), cornerRadius = CornerRadius(radius))
        }
    }
}
