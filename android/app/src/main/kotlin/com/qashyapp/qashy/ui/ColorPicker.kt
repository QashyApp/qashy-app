package com.qashyapp.qashy.ui

import android.graphics.Color.HSVToColor
import android.graphics.Color.colorToHSV
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rgb
import com.qashyapp.qashy.theme.rgbColor
import com.qashyapp.qashy.theme.rounded
import kotlin.math.roundToInt

/** A color in the square and strip's own terms. */
private data class Hsv(val hue: Float, val strength: Float, val light: Float) {
    val color: Color get() = Color(HSVToColor(floatArrayOf(hue, strength, light)))
}

private fun hsv(color: Color): Hsv {
    val values = FloatArray(3)
    colorToHSV(color.rgb or OPAQUE, values)
    return Hsv(values[0], values[1], values[2])
}

private const val OPAQUE = 0xFF000000.toInt()

/** The least a ready color's touch target may be. */
internal const val READY_TARGET = 44f

/** How many ready colors share a row when one row cannot hold them all at a finger's width. */
private const val READY_ROW = 6

/** The columns and size of the ready colors: one row while each reaches a finger, else a grid. */
internal data class ReadyLayout(val columns: Int, val size: Float, val single: Boolean)

internal fun readyLayout(count: Int, width: Float, gap: Float = 8f): ReadyLayout {
    if (count == 0) return ReadyLayout(0, 0f, true)
    val one = (width - gap * (count - 1)) / count
    if (one >= READY_TARGET) return ReadyLayout(count, one, true)
    val columns = ((width + gap) / (READY_TARGET + gap)).toInt().coerceIn(1, minOf(READY_ROW, count))
    val size = minOf(48f, (width - gap * (columns - 1)) / columns)
    return ReadyLayout(columns, size, false)
}

private val HUES = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

/**
 * A ready color in the picker, and what a screen reader calls it. One that stands for no color of
 * one's own says so itself, with [none], which is told in place of the color.
 */
data class Ready(val color: Color, val name: Int, val none: (() -> Unit)? = null)

/**
 * Picking a color by hand: a square of how strong and how light, a strip of hues, ready ones and its
 * code. [onPick] is told once a choice is made, and [onDrag] while a finger is still moving. [note]
 * says what to know about a color.
 */
@Composable
fun ColorPickerSheet(
    title: String,
    color: Color,
    ready: List<Ready>,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    onDrag: (Int) -> Unit = {},
    note: @Composable (Color) -> String? = { null },
) = Sheet(title, onDismiss) { close -> Picker(color, ready, onPick, onDrag, note) { close(onDismiss) } }

@Composable
private fun ColumnScope.Picker(
    color: Color,
    ready: List<Ready>,
    onPick: (Int) -> Unit,
    onDrag: (Int) -> Unit,
    note: @Composable (Color) -> String?,
    onDone: () -> Unit,
) {
    var hue by remember { mutableFloatStateOf(hsv(color).hue) }
    var strength by remember { mutableFloatStateOf(hsv(color).strength) }
    var light by remember { mutableFloatStateOf(hsv(color).light) }
    // Kept as it was given until something is touched, so that a round trip through HSV can't nudge it.
    var chosen by remember { mutableStateOf(rgbColor(color.rgb)) }
    val picked by rememberUpdatedState(onPick)

    fun set(next: Color) {
        val values = hsv(next)
        hue = values.hue
        strength = values.strength
        light = values.light
        chosen = next
    }

    fun drawn() {
        chosen = Hsv(hue, strength, light).color
        onDrag(chosen.rgb)
    }

    val done = { picked(chosen.rgb) }
    // Left in the code field, the cursor would hold on to the code of the color before.
    val focus = LocalFocusManager.current
    fun nudge(more: Float, lighter: Float): Boolean {
        strength = (strength + more).coerceIn(0f, 1f)
        light = (light + lighter).coerceIn(0f, 1f)
        drawn()
        done()
        return true
    }
    val squareName = stringResource(R.string.color_shade)
    val squareState = stringResource(R.string.color_shade_state, (strength * 100).roundToInt(), (light * 100).roundToInt())
    val moves = listOf(
        stringResource(R.string.color_lighter) to { nudge(0f, 0.1f) },
        stringResource(R.string.color_darker) to { nudge(0f, -0.1f) },
        stringResource(R.string.color_stronger) to { nudge(0.1f, 0f) },
        stringResource(R.string.color_weaker) to { nudge(-0.1f, 0f) },
    )
    Knobbed(
        Modifier.fillMaxWidth().height(170.dp).semantics {
            contentDescription = squareName
            stateDescription = squareState
            customActions = moves.map { (name, move) -> CustomAccessibilityAction(name, move) }
        },
        corner = 18,
        knob = { Offset(strength * size.width, (1f - light) * size.height) to chosen },
        onAt = { x, y ->
            focus.clearFocus()
            strength = x
            light = 1f - y
            drawn()
        },
        onDone = done,
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, Hsv(hue, 1f, 1f).color)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
    }
    val hueName = stringResource(R.string.color_hue)
    Knobbed(
        Modifier.fillMaxWidth().height(28.dp).semantics {
            contentDescription = hueName
            progressBarRangeInfo = ProgressBarRangeInfo(hue, 0f..359f)
            setProgress { to ->
                hue = to.coerceIn(0f, 359f)
                // A hue of no strength or no light would look like nothing happened.
                if (strength == 0f) strength = 0.6f
                if (light == 0f) light = 1f
                drawn()
                done()
                true
            }
        },
        corner = 14,
        knob = { Offset(hue / 360f * size.width, size.height / 2) to Hsv(hue, 1f, 1f).color },
        onAt = { x, _ ->
            focus.clearFocus()
            hue = (x * 360f).coerceAtMost(359f)
            if (strength == 0f) strength = 0.6f
            if (light == 0f) light = 1f
            drawn()
        },
        onDone = done,
    ) {
        drawRect(Brush.horizontalGradient(HUES))
    }

    val choose = { one: Ready ->
        focus.clearFocus()
        set(one.color)
        val none = one.none
        if (none != null) none() else picked(one.color.rgb)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val layout = readyLayout(ready.size, maxWidth.value)
        if (layout.single) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ready.forEach { one ->
                    ReadySwatch(one, Modifier.weight(1f).aspectRatio(1f), chosen) { choose(one) }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ready.chunked(layout.columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { one ->
                            ReadySwatch(one, Modifier.size(layout.size.dp), chosen) { choose(one) }
                        }
                        repeat(layout.columns - row.size) { Spacer(Modifier.size(layout.size.dp)) }
                    }
                }
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(48.dp).clip(rounded(24.dp)).background(chosen))
        CodeField(chosen, Modifier.weight(1f)) {
            set(it)
            picked(it.rgb)
        }
        SheetButton(stringResource(R.string.done), onDone, filled = true)
    }
    note(chosen)?.let { Text(it, color = Qashy.colors.muted, fontSize = 13.sp, lineHeight = 18.sp) }
}

/** One ready color, at whatever size its row gives it. */
@Composable
private fun ReadySwatch(one: Ready, modifier: Modifier, chosen: Color, onClick: () -> Unit) {
    val name = stringResource(one.name)
    Box(
        modifier
            .clip(rounded(24.dp))
            .pane(one.color, rounded(24.dp), filled = true)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = name
                selected = one.color.rgb == chosen.rgb
            },
    )
}

/**
 * A strip or a square that a finger sets by where it is: [onAt] hears where, as a share of its width
 * and height, and [onDone] that the finger has left. The knob is drawn over the corners.
 */
@Composable
private fun Knobbed(
    modifier: Modifier,
    corner: Int,
    knob: DrawScope.() -> Pair<Offset, Color>,
    onAt: (x: Float, y: Float) -> Unit,
    onDone: () -> Unit,
    face: DrawScope.() -> Unit,
) {
    val moved by rememberUpdatedState(onAt)
    val left by rememberUpdatedState(onDone)
    Box(
        modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun at(position: Offset) = moved(
                        (position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                        (position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
                    )
                    val down = awaitFirstDown()
                    // Taken at once, or the sheet would be dragged along.
                    down.consume()
                    at(down.position)
                    drag(down.id) {
                        it.consume()
                        at(it.position)
                    }
                    left()
                }
            }
            .drawWithContent {
                drawContent()
                val (center, color) = knob()
                val radius = 13.dp.toPx()
                drawCircle(Color.Black.copy(alpha = 0.3f), radius + 1.5.dp.toPx(), center, style = Stroke(2.dp.toPx()))
                drawCircle(color, radius, center)
                drawCircle(Color.White, radius - 1.5.dp.toPx(), center, style = Stroke(3.dp.toPx()))
            },
    ) {
        Box(
            Modifier.matchParentSize().clip(rounded(corner.dp)).drawWithContent { face() },
        )
    }
}

/** The color as "#8592FF", which can be typed over. */
@Composable
private fun CodeField(color: Color, modifier: Modifier, onColor: (Color) -> Unit) {
    fun code(of: Color) = "#%06X".format(java.util.Locale.ROOT, of.rgb)
    val state = rememberTextFieldState(code(color))
    var typing by remember { mutableStateOf(false) }
    val told by rememberUpdatedState(onColor)
    val shown by rememberUpdatedState(color)
    LaunchedEffect(color, typing) {
        if (!typing) state.setTextAndPlaceCursorAtEnd(code(color))
    }
    LaunchedEffect(Unit) {
        snapshotFlow { state.text.toString() }.collect { text ->
            val digits = text.trim().removePrefix("#")
            if (digits.length != 6) return@collect
            val value = digits.toIntOrNull(16) ?: return@collect
            if (value != shown.rgb) told(rgbColor(value))
        }
    }
    val name = stringResource(R.string.color_code)
    BasicTextField(
        state = state,
        modifier = modifier.onFocusChanged { typing = it.isFocused }.semantics { contentDescription = name },
        inputTransformation = InputTransformation.maxLengthTrim(7),
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Qashy.colors.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
        cursorBrush = SolidColor(Qashy.colors.mark),
        decorator = { field ->
            Box(
                Modifier.height(48.dp).pane(Qashy.colors.well, rounded(16.dp)).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) { field() }
        },
    )
}
