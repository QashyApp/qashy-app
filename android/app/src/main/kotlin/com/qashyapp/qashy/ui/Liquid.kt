package com.qashyapp.qashy.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.qashyapp.qashy.theme.LocalCorners
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.corner
import com.qashyapp.qashy.theme.lit
import com.qashyapp.qashy.theme.pane
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * How things under glass answer a finger. Nothing here does any work until it is touched.
 */

/**
 * Glass's touch feedback, in place of [PressScale]: what is pressed swells a little, lights up under
 * the finger and bends what is there, then wobbles back.
 */
object LiquidPress : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = LiquidPressNode(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = -2
}

private class LiquidPressNode(private val source: InteractionSource) :
    Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    private val down = Animatable(0f)
    private var finger = Offset.Zero
    private var focused = false
    private var layer: GraphicsLayer? = null
    private var shader: RuntimeShader? = null

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        finger = interaction.pressPosition
                        down.animateTo(1f, tween(110))
                    }
                    // Started at once, so that a press right behind it takes over from it and not the reverse.
                    is PressInteraction.Release, is PressInteraction.Cancel ->
                        launch(start = CoroutineStart.UNDISPATCHED) { down.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 420f)) }
                    is FocusInteraction.Focus -> setFocused(true)
                    is FocusInteraction.Unfocus -> setFocused(false)
                }
            }
        }
    }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
    }

    private fun setFocused(value: Boolean) {
        focused = value
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val press = down.value
        if (press == 0f) {
            drawContent()
        } else {
            // A small thing swells more than a wide one, for the same few points at its far ends.
            val swell = 1f + press * min(6.dp.toPx() / max(size.maxDimension, 1f), 0.1f)
            scale(swell) { this@draw.bend(press) }
        }
        // Keyboard focus needs to stay visible.
        if (focused) {
            val radius = corner(16.dp, currentValueOf(LocalCorners)).toPx()
            drawRoundRect(Color.Gray.copy(alpha = 0.24f), cornerRadius = CornerRadius(radius))
        }
    }

    /** The content with a soft lens and a light where the finger is. */
    private fun ContentDrawScope.bend(press: Float) {
        // Room around it, so that a shadow it casts is not cut off.
        val room = 32.dp.roundToPx()
        val shader = shader ?: RuntimeShader(BEND).also { shader = it }
        val layer = layer ?: requireGraphicsContext().createGraphicsLayer().also { layer = it }
        shader.setFloatUniform("finger", finger.x + room, finger.y + room)
        shader.setFloatUniform("from", room.toFloat(), room.toFloat())
        shader.setFloatUniform("to", size.width + room, size.height + room)
        shader.setFloatUniform("reach", max(44.dp.toPx(), min(size.minDimension, 90.dp.toPx())))
        shader.setFloatUniform("bulge", 0.18f * press)
        shader.setFloatUniform("light", 0.3f * press.coerceIn(0f, 1f))
        // The effect keeps the numbers it was made with, so it is made again as they change.
        layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        layer.record(IntSize(size.width.roundToInt() + 2 * room, size.height.roundToInt() + 2 * room)) {
            translate(room.toFloat(), room.toFloat()) { this@bend.drawContent() }
        }
        translate(-room.toFloat(), -room.toFloat()) { drawLayer(layer) }
    }
}

/** A soft magnifying drop at the finger, and light on whatever is drawn there. Colors are premultiplied. */
private const val BEND = """
uniform shader content;
uniform float2 finger;
uniform float2 from;
uniform float2 to;
uniform float reach;
uniform float bulge;
uniform float light;

half4 main(float2 coord) {
    float2 away = coord - finger;
    float near = max(1.0 - dot(away, away) / (reach * reach), 0.0);
    float2 source = finger + away * (1.0 - bulge * near * near);
    half4 c = content.eval(source);
    // Judged where the pixel came from, so the light follows a bulged edge and keeps off a shadow.
    float inside = step(from.x, source.x) * step(source.x, to.x) * step(from.y, source.y) * step(source.y, to.y);
    half k = half(light * near * near * inside) * smoothstep(0.0, 0.06, c.a);
    return c + k * (half4(1.0) - c);
}
"""

/** Where each choice of a pick-one row lies, and what a finger is doing with the drop behind them. */
internal class Choices<T> {
    val places = mutableStateMapOf<T, Rect>()

    /** Where the drop is drawn just now. */
    var drop by mutableStateOf<Rect?>(null)
    var room: LayoutCoordinates? = null

    /** Where a dragging finger has the middle of the drop, and the choice it is over. */
    var dragged by mutableStateOf<Float?>(null)
    var over by mutableStateOf<T?>(null)

    fun place(option: T): Modifier = Modifier.onGloballyPositioned { at ->
        val from = room?.takeIf { it.isAttached } ?: return@onGloballyPositioned
        val now = from.localBoundingBoxOf(at, clipBounds = false)
        // It is told again on every step of a scroll; only a move within the row matters.
        val was = places[option]
        if (was == null || (was.topLeft - now.topLeft).getDistanceSquared() > 1f || was.size != now.size) places[option] = now
    }
}

/**
 * A finger drawn across a pick-one row takes the drop with it, and chooses what it is let go on. A tap
 * is left to the choice under it.
 */
@Composable
internal fun <T> Modifier.draggedOver(choices: Choices<T>, selected: T, enabled: (T) -> Boolean, onSelect: (T) -> Unit): Modifier {
    val view = LocalView.current
    val chosen by rememberUpdatedState(selected)
    val allowed by rememberUpdatedState(enabled)
    val select by rememberUpdatedState(onSelect)
    // When letters follow the glass they are felt one by one instead.
    val follows by rememberUpdatedState(Qashy.glass?.follows == true)
    // Once let go, the drop waits where it was left until that is the choice.
    val waiting by remember(choices) { derivedStateOf { if (choices.dragged == null) choices.over else null } }
    LaunchedEffect(waiting, selected) {
        val over = waiting ?: return@LaunchedEffect
        // A choice that is saved comes back a moment later. One that only opens a question never does.
        if (over != selected) delay(600)
        choices.over = null
    }
    return pointerInput(choices) {
        // The first and last places of the row the finger started in: the drop stays between them.
        var row = 0f..0f
        var top = 0f
        fun end(choose: Boolean) {
            val landed = choices.over
            choices.dragged = null
            if (choose && landed != null && landed != chosen) select(landed) else choices.over = null
        }
        detectHorizontalDragGestures(
            onDragStart = { start ->
                val line = choices.places.entries.filter { start.y in it.value.top..it.value.bottom }
                if (line.isEmpty()) return@detectHorizontalDragGestures
                top = line.first().value.top
                row = line.minOf { it.value.center.x }..line.maxOf { it.value.center.x }
                choices.over = line.firstOrNull { start.x in it.value.left..it.value.right && allowed(it.key) }?.key ?: chosen
                choices.dragged = start.x.coerceIn(row)
            },
            onDragEnd = { end(true) },
            onDragCancel = { end(false) },
        ) { change, _ ->
            if (choices.dragged == null) return@detectHorizontalDragGestures
            change.consume()
            val x = change.position.x
            choices.dragged = x.coerceIn(row)
            val under = choices.places.entries.firstOrNull { (option, at) ->
                abs(at.top - top) < 1f && x in at.left..at.right && allowed(option)
            }?.key
            if (under != null && under != choices.over) {
                choices.over = under
                if (!follows) view.performHapticFeedback(Haptics.step)
            }
        }
    }
}

/**
 * The drop behind the chosen one of a pick-one row, which lies [at]. On its way to another, its front
 * runs ahead of its back, so that it stretches like liquid; while a finger has it, it swells.
 */
@Composable
internal fun <T> Drop(choices: Choices<T>, at: Rect, color: Color, shape: Shape, ridges: Ridges?) {
    val left = remember { Animatable(at.left) }
    val right = remember { Animatable(at.right) }
    val top = remember { Animatable(at.top) }
    val height = remember { Animatable(at.height) }
    val rest by rememberUpdatedState(at)
    LaunchedEffect(choices) {
        // One effect for good: a new animation takes over from a running one without losing its pace.
        snapshotFlow {
            val under = choices.over?.let { choices.places[it] } ?: rest
            val finger = choices.dragged
            // Under a finger it goes where the finger is, and keeps the width of what it is over.
            if (finger == null) under else under.translate(finger - under.center.x, 0f)
        }.collect { aim ->
            val front = spring<Float>(dampingRatio = 0.75f, stiffness = 900f)
            val back = spring<Float>(dampingRatio = 0.8f, stiffness = 420f)
            val rightwards = aim.center.x > (left.value + right.value) / 2
            launch { left.animateTo(aim.left, if (rightwards) back else front) }
            launch { right.animateTo(aim.right, if (rightwards) front else back) }
            launch { top.animateTo(aim.top, front) }
            launch { height.animateTo(aim.height, front) }
        }
    }
    val held by remember(choices) { derivedStateOf { choices.dragged != null } }
    val swell by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "swell")
    Box(
        Modifier
            .layout { measurable, _ ->
                val grow = 3.dp.toPx() * swell
                val wide = (right.value - left.value + 2 * grow).roundToInt().coerceAtLeast(0)
                val tall = (height.value + 2 * grow).roundToInt().coerceAtLeast(0)
                val drop = measurable.measure(Constraints.fixed(wide, tall))
                val x = (left.value - grow).roundToInt()
                val y = (top.value - grow).roundToInt()
                val now = Rect(x.toFloat(), y.toFloat(), (x + wide).toFloat(), (y + tall).toFloat())
                choices.drop = now
                ridges?.live = choices.dragged != null
                ridges?.under(now)
                layout(0, 0) { drop.place(x, y) }
            }
            .pane(color, shape, filled = true),
    )
}

/**
 * The switch under glass. Held, or on its way across, its thumb lifts into a clear lens that bends the
 * track under it.
 */
@Composable
internal fun GlassSwitch(checked: Boolean, source: InteractionSource) {
    val glass = Qashy.glass ?: return
    val blur = LocalBlurOn.current
    val pressed by source.collectIsPressedAsState()
    val way = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        way.animateTo(if (checked) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 500f, visibilityThreshold = 0.001f))
    }
    val moving by remember {
        derivedStateOf {
            // Read, so that this is worked out again on every step: the speed alone is not watched.
            way.value
            way.isRunning && abs(way.velocity) > 1f
        }
    }
    val lift by animateFloatAsState(if (pressed || moving) 1f else 0f, spring(dampingRatio = 0.65f, stiffness = 700f), label = "lift")
    val up by remember { derivedStateOf { lift > 0.02f } }
    val track = rememberLayerBackdrop()
    val on = Qashy.colors.accent.copy(alpha = 0.9f)
    val off = Qashy.colors.line
    Box(Modifier.size(52.dp, 32.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(track)
                .drawBehind { drawRoundRect(lerp(off, on, way.value.coerceIn(0f, 1f)), cornerRadius = CornerRadius(size.height / 2)) }
                .lit(CircleShape, glass),
        )
        val placed = Modifier.layout { measurable, _ ->
            val rest = 20.dp.toPx() + 4.dp.toPx() * way.value.coerceIn(0f, 1f)
            val wide = (rest + (38.dp.toPx() - rest) * lift).roundToInt().coerceAtLeast(0)
            val tall = (rest + (32.dp.toPx() - rest) * lift).roundToInt().coerceAtLeast(0)
            val thumb = measurable.measure(Constraints.fixed(wide, tall))
            val middle = 16.dp.toPx() + 20.dp.toPx() * way.value
            layout(0, 0) { thumb.place((middle - wide / 2f).roundToInt(), (16.dp.toPx() - tall / 2f).roundToInt()) }
        }
        Box(
            if (up && blur) {
                placed.drawBackdrop(
                    backdrop = track,
                    shape = { CircleShape },
                    effects = { lens(8.dp.toPx(), 12.dp.toPx(), depthEffect = true) },
                    highlight = { Highlight.Default.copy(alpha = glass.shine) },
                    shadow = { Shadow(radius = 8.dp, color = glass.shade) },
                    onDrawSurface = { drawRect(Color.White.copy(alpha = (1f - 0.9f * lift).coerceIn(0.1f, 1f))) },
                )
            } else {
                placed.shadow(2.dp, CircleShape).background(Color.White, CircleShape)
            },
        )
    }
}
