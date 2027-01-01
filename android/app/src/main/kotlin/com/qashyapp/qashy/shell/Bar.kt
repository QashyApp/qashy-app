package com.qashyapp.qashy.shell

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.data.BarStyle
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.PlusPlace
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.Haptics
import com.qashyapp.qashy.ui.Ridges
import com.qashyapp.qashy.ui.inked
import com.qashyapp.qashy.ui.rememberConfirm
import com.qashyapp.qashy.ui.rememberLiveShape
import com.qashyapp.qashy.ui.rememberRidge
import com.qashyapp.qashy.ui.rememberRidges
import com.qashyapp.qashy.ui.AddButton
import com.qashyapp.qashy.ui.LocalBlurOn
import com.qashyapp.qashy.ui.Plus
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.qashyapp.qashy.theme.lit
import com.qashyapp.qashy.ui.frosted
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** What the + does on the screen in front. */
internal class Add(@StringRes val label: Int, val run: () -> Unit)

/** How far a tab's name may shrink to fit, before it is left out. */
private const val SMALLEST_NAME = 0.7f

/** The pill keeps this far from the sides, and at least this far from the bottom. */
private val PILL_MARGIN = 16.dp

/** Room inside the pill's ends, so that the mark does not crowd them. */
private val PILL_ENDS = 4.dp

/** How fast, in tabs a second, the drop of glass must be going to lift into a lens. */
private const val LIFTING_SPEED = 1.5f

/** How far the dock and the pill, and everything that goes with them, take to change places. */
private val GLIDE = spring(0.8f, Spring.StiffnessMediumLow, Dp.VisibilityThreshold)

/** What the bar comes to for a look. */
internal class BarFit(
    /** Above whatever the system keeps at the bottom. */
    val height: Dp,
    /** Whether the names are under the icons: they are on and can be fitted. */
    val named: Boolean,
    /** How large the names are, against their usual size. */
    val scale: Float,
    /** The widest name, as drawn. */
    val widest: Dp,
)

/** The bar for [look] on a screen [screen] wide. */
@Composable
internal fun fitBar(look: Look, screen: Dp): BarFit {
    val pill = look.bar == BarStyle.Pill
    val density = LocalDensity.current
    // Large text makes it taller.
    val tall = (if (pill) 66.dp else 84.dp) + (with(density) { 16.sp.toDp() } - 16.dp).coerceAtLeast(0.dp)

    val names = Tab.entries.map { stringResource(it.label) }
    val style = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val widest = remember(names, style, density) {
        val bold = style.copy(fontWeight = FontWeight.Bold)
        with(density) { names.maxOf { measurer.measure(it, bold, softWrap = false).size.width }.toDp() }
    }
    // Fitted as if the + were always there, so that the names do not come and go from tab to tab.
    var row = min(screen, 600.dp)
    if (pill) row -= (PILL_MARGIN + PILL_ENDS) * 2
    if (look.plusAt == PlusPlace.Beside) row -= tall + 10.dp
    val slot = row / (Tab.entries.size + if (look.plusAt == PlusPlace.Middle) 1 else 0)
    // Large text in a narrow bar: a little smaller, and past that better no names than cut ones.
    val scale = ((slot - 4.dp) / widest).coerceAtMost(1f)
    val named = look.names && scale >= SMALLEST_NAME
    return BarFit(
        height = if (named) tall else if (pill) 54.dp else 66.dp,
        named = named,
        scale = scale.coerceAtLeast(SMALLEST_NAME),
        widest = widest * scale.coerceAtLeast(SMALLEST_NAME),
    )
}

/** How far above the screen's edge the pill floats, clear of the system's bar or handle. */
internal fun pillBottom(inset: Dp) = max(inset + 4.dp, PILL_MARGIN)

/** A measure on its way to where the look now puts it. */
@Composable
internal fun glide(to: Dp): Dp {
    val value by animateDpAsState(to, GLIDE, label = "bar")
    // A spring can swing a hair past zero, which no size or padding may be.
    return value.coerceAtLeast(0.dp)
}

/**
 * The bar and the +, over the screens. Each is drawn once, here, so that it travels to its new place
 * when the look changes rather than being swapped.
 */
@Composable
internal fun Floats(
    look: Look,
    selected: Tab,
    fit: BarFit,
    /** The bar's height, on its way to [BarFit.height]. */
    height: Dp,
    /** 0 while docked, 1 while floating, and between the two as it changes. */
    floating: Float,
    /** What the system keeps at the bottom. It takes hold at once: only what the look changes glides. */
    inset: Dp,
    add: Add?,
    /** 1 while the bar is up, down to 0 as it slides away below the screen. */
    shown: () -> Float,
    /** Null where the bar is only shown, and nothing on it can be pressed. */
    onSelect: ((Tab) -> Unit)?,
    /** What the screens have drawn, for glass to look through. Null under Flat. */
    behind: LayerBackdrop?,
    /** Told where the + is as it is tapped, for the sheet to grow out of it. */
    grow: ((Plus) -> Unit)?,
) {
    val glass = Qashy.glass
    // With blur off the bar is solid and leaves no picture of itself for a lens to look through.
    val blurred = behind != null && LocalBlurOn.current
    // The bar's glass as it was drawn, for the drop on it and for the + where it sits on the bar.
    val pane = rememberLayerBackdrop()
    val floor = behind?.let { rememberCombinedBackdrop(it, pane) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pill = look.bar == BarStyle.Pill
        val place = look.plusAt
        // On a wide screen the pill and the + stay with the column of content.
        val column = min(maxWidth, 600.dp)
        val edge = (maxWidth - column) / 2

        val left = if (pill) edge + PILL_MARGIN else 0.dp
        // Without a + it is a plain bar: the pill takes the whole column, and the middle closes up.
        val plus = add != null
        val width = when {
            !pill -> maxWidth
            place == PlusPlace.Beside && plus -> column - PILL_MARGIN * 2 - fit.height - 10.dp
            else -> column - PILL_MARGIN * 2
        }
        val barBottom = pillBottom(inset) * floating
        val barTall = height + inset * (1f - floating)

        val size = when (place) {
            PlusPlace.Corner -> 68.dp
            PlusPlace.Beside -> fit.height
            // Never smaller than a finger: the bar around it would take the touch.
            PlusPlace.Middle -> if (pill) max(fit.height - 12.dp, 48.dp) else 52.dp
        }
        // Measured from the right, as the screens measure what lines up with it.
        val end = when (place) {
            PlusPlace.Corner -> edge + Qashy.room.side
            PlusPlace.Beside -> edge + PILL_MARGIN
            PlusPlace.Middle -> maxWidth - left - (width + size) / 2
        }
        // From where the bar's row stands: on the system's bar when docked, at the pill's foot when not.
        val above = when (place) {
            PlusPlace.Corner -> fit.height + 18.dp
            PlusPlace.Beside -> 0.dp
            // In the dock it stands a little high, level with the icons more than with the names.
            PlusPlace.Middle -> (fit.height - size) / 2 + if (!pill && fit.named) 6.dp else 0.dp
        }
        val foot = inset * (1f - floating) + barBottom

        val barLeft = glide(left)
        val barWidth = glide(width)
        val round = Qashy.corner(fit.height / 2)
        // Under glass the dock has its top corners rounded, so that it reads as a pane.
        val upper = glide(if (pill) round else if (glass != null) Qashy.corner(28.dp) else 0.dp)
        val lower = glide(if (pill) round else 0.dp)
        val shape = RoundedCornerShape(topStart = upper, topEnd = upper, bottomEnd = lower, bottomStart = lower)
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset {
                    val down = (1f - shown()) * (barBottom + barTall).toPx()
                    IntOffset(barLeft.roundToPx(), (down - barBottom.toPx()).roundToInt())
                }
                .size(barWidth, barTall)
                .then(
                    if (behind != null && glass != null) {
                        Modifier.frosted(behind, glass, { shape }, into = pane)
                    } else {
                        Modifier.shadow(glide(if (pill) 10.dp else 0.dp), shape).background(Qashy.colors.nav, shape)
                    },
                )
                // A touch between the tabs stays on the bar, and reaches nothing under it.
                .pointerInput(Unit) {},
            contentAlignment = Alignment.TopCenter,
        ) {
            Tabs(look, selected, fit, height, plus && place == PlusPlace.Middle, onSelect, pane.takeIf { blurred })
        }

        val plusEnd = glide(end)
        val plusAbove = glide(above)
        val plusSize = glide(size)
        val corner = glide(Qashy.corner(if (place == PlusPlace.Corner) 24.dp else size / 2))
        // The last one is kept while it shrinks away.
        var last by remember { mutableStateOf(add) }
        if (add != null) last = add
        // On its way out it takes no more taps.
        val offered by rememberUpdatedState(plus)
        AnimatedVisibility(
            visible = plus,
            modifier = Modifier.align(Alignment.BottomEnd).offset {
                val down = (1f - shown()) * (barBottom + barTall).toPx()
                IntOffset(-plusEnd.roundToPx(), (down - (foot + plusAbove).toPx()).roundToInt())
            },
            enter = scaleIn(initialScale = 0.3f) + fadeIn(),
            exit = scaleOut(targetScale = 0.3f) + fadeOut(),
        ) {
            last?.let {
                val surface = if (floor != null && glass != null) {
                    Modifier.frosted(
                        floor,
                        glass,
                        { RoundedCornerShape(corner) },
                        tint = Qashy.colors.accent.copy(alpha = glass.button),
                        words = false,
                        // A smaller piece than the bar, so it bends a little less.
                        edge = glass.edge - 2.dp,
                        bend = glass.bend * 0.75f,
                        blur = glass.blur * 0.8f,
                    )
                } else {
                    null
                }
                val bounds = remember { Ref<Rect>() }
                val rounded = with(LocalDensity.current) { corner.toPx() }
                val icon = with(LocalDensity.current) { (plusSize * 0.44f).toPx() }
                val tap = {
                    bounds.value?.let { at -> grow?.invoke(Plus(at, rounded, icon)) }
                    it.run()
                }
                AddButton(
                    stringResource(it.label),
                    tap.takeIf { offered && onSelect != null },
                    corner,
                    plusSize * 0.44f,
                    Modifier.size(plusSize).onGloballyPositioned { at -> bounds.value = at.boundsInRoot() },
                    surface,
                )
            }
        }
    }
}

/**
 * The tabs, with a mark that springs to the chosen one. Under glass the mark is a drop: held, it lifts
 * into a lens that follows the finger along the bar and lands on the tab it is let go on.
 */
@Composable
private fun Tabs(
    look: Look,
    selected: Tab,
    fit: BarFit,
    height: Dp,
    /** Whether the + is in the middle of the bar just now. */
    middle: Boolean,
    onSelect: ((Tab) -> Unit)?,
    /** The bar's glass, for the lens to look through. Null without glass to bend. */
    pane: LayerBackdrop?,
) {
    val glass = Qashy.glass
    val ends = glide(if (look.bar == BarStyle.Pill) PILL_ENDS else 0.dp)
    BoxWithConstraints(Modifier.widthIn(max = 600.dp).fillMaxWidth().height(height).padding(horizontal = ends)) {
        val pill = look.bar == BarStyle.Pill
        // The room the + takes in the middle, as a part of a tab's.
        val gap by animateFloatAsState(if (middle) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "gap")
        val at = remember { Animatable(selected.ordinal.toFloat()) }
        var held by remember { mutableStateOf(false) }
        LaunchedEffect(selected, held) {
            // Bouncier than this and a jump across the bar carries the mark past the screen's edge.
            if (!held) at.animateTo(selected.ordinal.toFloat(), spring(dampingRatio = 0.75f, stiffness = 500f, visibilityThreshold = 0.001f))
        }
        val slot = maxWidth / (Tab.entries.size + gap)
        val settled = maxWidth / (Tab.entries.size + if (middle) 1 else 0)

        val named = fit.named
        val names = Tab.entries.map { stringResource(it.label) }
        val style = MaterialTheme.typography.labelSmall

        // A drop of glass takes in the name as well as the icon.
        val follows = glass?.follows == true
        val markWidth = glide(
            when {
                // A name that takes its color from the drop has to fit inside it.
                follows -> min(settled - 2.dp, max(74.dp, fit.widest + 16.dp))
                glass != null -> min(settled - 10.dp, 74.dp)
                pill -> min(settled - 4.dp, 76.dp)
                else -> 64.dp
            },
        )
        val markHeight = glide(
            when {
                pill -> height - if (glass != null) 10.dp else 12.dp
                // Tall enough for the name, which large text makes taller, and the bar with it.
                glass != null -> if (named) fit.height - 28.dp else 46.dp
                else -> 34.dp
            },
        )
        val markTop = glide(
            when {
                pill -> if (glass != null) 5.dp else 6.dp
                glass != null -> if (named) 12.dp else (height - 46.dp) / 2
                named -> 12.dp
                else -> (height - 34.dp) / 2
            },
        )
        val markShape = RoundedCornerShape(
            glide(
                Qashy.corner(
                    when {
                        glass != null -> markHeight / 2
                        pill -> (height - 12.dp) / 2
                        else -> 17.dp
                    },
                ),
            ),
        )

        // The names and icons as drawn, for the lens to bend.
        val labels = rememberLayerBackdrop()
        val glassy = glass != null
        val lifted by remember(glassy) {
            derivedStateOf {
                // Read, so that this is worked out again on every step: the speed alone is not watched.
                at.value
                glassy && (held || at.isRunning && abs(at.velocity) > LIFTING_SPEED)
            }
        }
        val lift by animateFloatAsState(if (lifted) 1f else 0f, spring(0.7f, 600f), label = "lift")
        val up by remember { derivedStateOf { lift > 0.01f } }
        val lensOn = pane != null && up
        val slotWidth = slot
        val ridges = rememberRidges(follows)
        val confirm = rememberConfirm()
        val pick = onSelect?.let { select ->
            { tab: Tab ->
                if (follows && tab != selected) confirm()
                select(tab)
            }
        }
        // Where the mark is drawn just now, for the names and icons to take its color there.
        var markAt by remember { mutableStateOf<Rect?>(null) }
        // Past the second tab the mark steps over the middle. A lens swells, and stretches as it goes.
        val placed = Modifier.layout { measurable, _ ->
            val tab = at.value
            val wide = slotWidth.toPx()
            val stretch = minOf(abs(at.velocity) * slotWidth.value / 2600f, 0.28f) * lift
            val swell = 1f + 0.14f * lift
            val w = (markWidth.toPx() * swell * (1 + stretch)).roundToInt().coerceAtLeast(0)
            val h = (markHeight.toPx() * swell * (1 - stretch * 0.45f)).roundToInt().coerceAtLeast(0)
            val drop = measurable.measure(Constraints.fixed(w, h))
            val past = gap.coerceAtLeast(0f) * (tab - 1f).coerceIn(0f, 1f)
            val x = wide * (tab + past) + wide / 2
            val y = markTop.toPx() + markHeight.toPx() / 2
            val left = (x - w / 2f).roundToInt()
            val top = (y - h / 2f).roundToInt()
            val now = Rect(left.toFloat(), top.toFloat(), (left + w).toFloat(), (top + h).toFloat())
            markAt = now
            ridges?.under(now)
            layout(0, 0) { drop.place(left, top) }
        }
        val mark = if (glass == null) {
            Modifier.background(Qashy.colors.pill, markShape)
        } else {
            Modifier.background(glass.mark, markShape).lit(markShape, glass)
        }
        if (!lensOn) Box(placed.then(mark))

        // Under a dock with names the icons keep one height, chosen or not; otherwise they are centred.
        val hung = !pill && named
        val head = glide(if (hung) 17.dp else 0.dp)
        val bias by animateFloatAsState(if (hung) -1f else 0f, label = "bias")
        val between = glide(if (pill) 3.dp else 6.dp)
        val drag = if (glass == null || pick == null) {
            Modifier
        } else {
            dragging(at, { gap }, selected, pick, ridges) { held = it }
        }
        // Inside what the lens looks at, so that it bends them as they are colored.
        val inked = if (follows) Modifier.inked(Qashy.colors.accentInk, markShape) { markAt } else Modifier
        Row(
            Modifier
                .fillMaxSize()
                .then(drag)
                .then(if (pane != null) Modifier.layerBackdrop(labels) else Modifier)
                .then(inked)
                .onPlaced { ridges?.room = it }
                .selectableGroup(),
        ) {
            Tab.entries.forEachIndexed { index, tab ->
                if (index == Tab.entries.size / 2 && gap > 0f) Spacer(Modifier.weight(gap))
                val chosen = tab == selected
                // The icon takes the accent under glass. The name doesn't, as small letters are lost in it there,
                // unless both are set to follow the glass.
                val tint = if (chosen && glass != null && !follows) Qashy.colors.accentInk else Qashy.colors.ink
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(if (onSelect != null) Modifier.selectable(chosen, role = Role.Tab) { pick?.invoke(tab) } else Modifier)
                        .padding(top = head),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(0.dp, BiasAlignment.Vertical(bias)),
                ) {
                    val icon = rememberRidge(ridges)
                    val word = rememberRidge(ridges)
                    Icon(
                        tab.icon,
                        contentDescription = names[index].takeUnless { named },
                        modifier = Modifier.onGloballyPositioned { icon.at = it },
                        tint = tint,
                    )
                    AnimatedVisibility(named) {
                        Text(
                            names[index],
                            Modifier.padding(top = between).onGloballyPositioned { word.at = it },
                            onTextLayout = { word.text = it },
                            color = Qashy.colors.ink,
                            style = style,
                            fontSize = style.fontSize * fit.scale,
                            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        if (lensOn && glass != null && pane != null) {
            val through = rememberCombinedBackdrop(pane, labels)
            val lensShape = rememberLiveShape { markShape }
            // It bends, shines and casts its shadow as far as it has lifted, while the mark it was fades.
            fun raised() = lift.coerceIn(0f, 1f)
            Box(
                placed.drawBackdrop(
                    backdrop = through,
                    shape = lensShape,
                    effects = {
                        val up = raised()
                        colorControls(brightness = 0.03f * up, saturation = 1f + 0.5f * up)
                        lens(12.dp.toPx() * up, glass.bend.toPx() / 4 * up, depthEffect = true)
                    },
                    highlight = { Highlight.Default.copy(alpha = raised() * glass.shine) },
                    shadow = { Shadow(radius = 16.dp, offset = DpOffset(0.dp, 6.dp), color = glass.shade, alpha = raised()) },
                    onDrawSurface = { drawRect(Color.White.copy(alpha = 0.04f * raised())) },
                ),
            ) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - raised() }.then(mark))
            }
        }
    }
}

/**
 * A finger on the bar picks up the drop. It follows along, and letting go on another tab chooses it.
 * A plain tap is left to the tab under it.
 */
@Composable
private fun dragging(
    at: Animatable<Float, AnimationVector1D>,
    gap: () -> Float,
    selected: Tab,
    onSelect: (Tab) -> Unit,
    /** Set when letters follow the glass: they are felt one by one, in place of one tick a tab. */
    ridges: Ridges?,
    onHeld: (Boolean) -> Unit,
): Modifier {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val chosen by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val hold by rememberUpdatedState(onHeld)
    val felt by rememberUpdatedState(ridges)
    return Modifier
        // A drag that starts at the screen's edge is the bar's, not a step back.
        .systemGestureExclusion()
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                fun tabAt(x: Float): Float {
                    // In tabs from the first one's middle, leaving out the room in the middle. Worked
                    // out each time: the bar may still be changing shape under the finger.
                    val room = gap()
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val along = x / (width / (Tab.entries.size + room)) - 0.5f
                    val tab = when {
                        along <= 1f -> along
                        along >= 2f + room -> along - room
                        else -> 1f + (along - 1f) / (1f + room)
                    }
                    return tab.coerceIn(0f, Tab.entries.lastIndex.toFloat())
                }
                var over = chosen.ordinal
                fun follow(x: Float) {
                    val to = tabAt(x)
                    scope.launch { at.animateTo(to, spring(dampingRatio = 0.87f, stiffness = 900f)) }
                    val under = to.roundToInt()
                    if (under != over) {
                        over = under
                        if (felt == null) view.performHapticFeedback(Haptics.step)
                    }
                }
                var dragged = false
                var cancelled = false
                var last = down.position.x
                hold(true)
                try {
                    follow(last)
                    do {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        // A gesture the system takes away arrives as a release that is already taken.
                        if (!change.pressed && change.isConsumed) cancelled = true
                        last = change.position.x
                        if (abs(last - down.position.x) > viewConfiguration.touchSlop) dragged = true
                        if (dragged) {
                            felt?.live = true
                            // Taken, so that the tab first touched is not chosen too.
                            change.consume()
                            if (change.pressed) follow(last)
                        }
                    } while (change.pressed)
                    if (dragged && !cancelled) select(Tab.entries[tabAt(last).roundToInt()])
                } finally {
                    felt?.live = false
                    hold(false)
                }
            }
        }
}
