package com.qashyapp.qashy.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.cast
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun SheetTitle(text: String, modifier: Modifier = Modifier, size: TextUnit = 24.sp) {
    Text(
        text,
        modifier.semantics { heading() },
        style = QashyText.title.copy(fontSize = size, lineHeight = size * 1.25f),
    )
}

/** Runs [then] once the sheet has slid away, so that whatever takes it down doesn't cut it off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberSheetCloser(state: SheetState): (then: () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    return { then ->
        // Once only: a second tap on the way out must not add the same thing twice.
        if (!closing) {
            closing = true
            scope.launch { state.hide() }.invokeOnCompletion { then() }
        }
    }
}

/** A one line field on a sheet. */
@Composable
fun SheetField(
    state: TextFieldState,
    hint: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    maxLength: Int = 60,
) {
    BasicTextField(
        state = state,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = hint },
        inputTransformation = InputTransformation.maxLengthTrim(maxLength),
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Qashy.colors.ink, fontSize = 16.sp),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            keyboardType = keyboard,
        ),
        cursorBrush = SolidColor(Qashy.colors.mark),
        decorator = { field ->
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .pane(Qashy.colors.well, rounded(16.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.text.isEmpty()) Text(hint, color = Qashy.colors.muted, fontSize = 16.sp, maxLines = 1)
                field()
            }
        },
    )
}

/** Lets a sideways list reach the edges of a sheet that pads everything else by [by]. */
fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val wide = constraints.maxWidth + 2 * by.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-by.roundToPx(), 0) }
}

/** The button that replaces or deletes what can't be got back. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Text(
        text,
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .pane(Qashy.colors.over, rounded(28.dp), filled = true)
            .padding(horizontal = 20.dp, vertical = 17.dp),
        color = Qashy.colors.onOver,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        textAlign = TextAlign.Center,
    )
}

/** A button on a sheet: filled when it is the thing to do, quiet on the well otherwise. */
@Composable
fun SheetButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    enabled: Boolean = true,
    color: Color = Qashy.colors.ink,
) {
    val shape = rounded(28.dp)
    val main = filled && enabled
    val fill = if (main) Qashy.colors.accent else Qashy.colors.well
    Box(
        modifier
            .heightIn(min = if (filled) 56.dp else 48.dp)
            // The main button says what's missing while it's off, so it has to stay readable.
            .alpha(if (enabled || filled) 1f else 0.4f)
            .then(if (main) Modifier.cast(fill, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .pane(fill, shape, filled = main)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = when {
                !filled -> color
                enabled -> Qashy.colors.onAccent
                else -> Qashy.colors.muted
            },
            fontWeight = FontWeight.Bold,
            fontSize = if (filled) 17.sp else 15.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** A sheet's fields, scrolling above its main button, which stays in reach. */
@Composable
fun SheetBody(button: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
        button()
    }
}

/**
 * A sheet built around the keypad. [amount], [keys] and the button stay in place, and what is between
 * them scrolls. [head], above the amount, stays too where there is height for it, and otherwise
 * scrolls. On a screen too short for any of that, all of it scrolls. The keys make way for the
 * phone's keyboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AmountSheetBody(
    button: @Composable () -> Unit,
    amount: @Composable () -> Unit,
    keys: @Composable (keyHeight: Dp) -> Unit,
    title: @Composable ColumnScope.() -> Unit = {},
    head: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.(short: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    // Large text takes room of its own.
    val room = height / density.fontScale
    val pinned = room >= SHORTEST_PINNED
    val roomy = room >= SHORTEST_WITH_HEAD
    val short = room < SHORTEST_WITH_KEYS
    val keyHeight = when {
        short -> 36.dp
        height < 760.dp -> 42.dp
        else -> 48.dp
    }
    val typing = WindowInsets.isImeVisible
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        title()
        if (roomy) head?.invoke(this)
        if (pinned) amount()
        // Under glass the fade clips to its own bounds, so there it takes the sheet's whole width.
        val glass = Qashy.glass != null
        Column(
            Modifier
                .weight(1f, fill = false)
                .then(if (glass) Modifier.bleed(20.dp) else Modifier)
                .fadedEdges(scroll, Qashy.colors.sheet)
                .verticalScroll(scroll)
                .then(if (glass) Modifier.padding(horizontal = 20.dp) else Modifier),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!roomy) head?.invoke(this)
            if (!pinned) amount()
            // A head that scrolls takes its share of what little height there is.
            content(short || head != null && !roomy)
            if (!pinned) Aside(!typing) { keys(keyHeight) }
        }
        if (pinned) Aside(!typing) { keys(keyHeight) }
        button()
    }
}

/** [now], or what it was last once it is null: what goes away goes on showing it on the way out. */
@Composable
fun <T : Any> lastOf(now: T?): T? {
    var last by remember { mutableStateOf(now) }
    if (now != null) last = now
    return now ?: last
}

/** What makes way for the phone's keyboard, and comes back after it, at the keyboard's pace. */
@Composable
fun ColumnScope.Aside(shown: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(shown, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        content()
    }
}

/** Below these heights, at the normal text size, a sheet keeps less in place. */
private val SHORTEST_PINNED = 440.dp
private val SHORTEST_WITH_HEAD = 700.dp
private val SHORTEST_WITH_KEYS = 560.dp

/**
 * For a field that should have the keyboard as soon as it shows. [instead] can do something else
 * first, and keeps the keyboard away when it returns true.
 */
@Composable
fun openingFocus(instead: suspend () -> Boolean = { false }): FocusRequester {
    val field = remember { FocusRequester() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val window = LocalWindowInfo.current
    LaunchedEffect(Unit) {
        lifecycle.withResumed {}
        if (instead()) return@LaunchedEffect
        // The keyboard only opens for a window that has focus.
        snapshotFlow { window.isWindowFocused }.first { it }
        field.requestFocus()
    }
    return field
}

/**
 * Softens an edge that content scrolls past, on a side where there is more, into [color]. Under glass
 * the content itself fades, as what lies behind it is not one color to fade into.
 */
@Composable
fun Modifier.fadedEdges(state: ScrollableState, color: Color, bottom: Boolean = true): Modifier {
    val glass = Qashy.glass != null
    return drawWithContent {
        val above = state.canScrollBackward
        val below = bottom && state.canScrollForward
        // Under glass a band takes away from what is drawn, so that needs a layer of its own. Not a
        // compositing layer: one stays blank if it is first drawn while a sheet growing out of the +
        // still clips it away.
        val layered = glass && (above || below)
        if (layered) drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint())
        drawContent()
        val edge = 16.dp.toPx()
        // Flat, the band paints over what is drawn instead.
        val solid = if (glass) Color.Black else color
        val clear = solid.copy(alpha = 0f)
        fun band(from: Color, to: Color, top: Float) {
            val brush = Brush.verticalGradient(listOf(from, to), top, top + edge)
            val mode = if (glass) BlendMode.DstIn else BlendMode.SrcOver
            drawRect(brush, Offset(0f, top), Size(size.width, edge), blendMode = mode)
        }
        if (above) band(if (glass) clear else solid, if (glass) solid else clear, 0f)
        if (below) band(if (glass) solid else clear, if (glass) clear else solid, size.height - edge)
        if (layered) drawContext.canvas.restore()
    }
}

/** The top of a screen, where what scrolls up fades out. */
@Composable
fun Modifier.fadedTop(state: ScrollableState): Modifier = fadedEdges(state, Qashy.colors.background, bottom = false)

/** At the foot of a sheet that changes something. It doesn't ask first: Undo follows. */
@Composable
fun DeleteButton(onClick: () -> Unit) {
    val confirm = rememberConfirm()
    SheetButton(
        stringResource(R.string.delete),
        onClick = {
            confirm()
            onClick()
        },
        Modifier.fillMaxWidth(),
        color = Qashy.colors.over,
    )
}

/** Said above the button of a sheet that came back because saving didn't work. */
@Composable
fun SaveFailed(failed: Boolean) {
    if (failed) Problem(stringResource(R.string.failed), Modifier.fillMaxWidth(), TextAlign.Center)
}

/** What went wrong, in red, and read out as it comes up. */
@Composable
fun Problem(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(
        text,
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = Qashy.colors.over,
        fontWeight = FontWeight.SemiBold,
        textAlign = align,
    )
}

