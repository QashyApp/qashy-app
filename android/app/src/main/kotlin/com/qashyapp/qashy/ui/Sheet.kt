package com.qashyapp.qashy.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.theme.Glass
import com.qashyapp.qashy.theme.OnSheet
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText

/**
 * A titled sheet from the bottom, fully open, that stays above the keyboard. While [held] it can't
 * be swiped or tapped away, for work that shouldn't stop halfway.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    held: Boolean = false,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) {
    val holding by rememberUpdatedState(held)
    // Set by close(), so a sheet that is held can still be slid away by its own button.
    val closing = remember { mutableStateOf(false) }
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !holding || closing.value },
    )
    val hide = rememberSheetCloser(state)
    val close: (then: () -> Unit) -> Unit = { then ->
        closing.value = true
        hide(then)
    }
    BottomSheet(
        onDismiss = onDismiss,
        state = state,
        gestures = !held,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !held),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                // What comes and goes grows the sheet rather than jumping it.
                .animateContentSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = QashyText.title.copy(fontSize = 24.sp, lineHeight = 30.sp), modifier = Modifier.semantics { heading() })
            content(close)
        }
    }
}

/**
 * The sheet from the bottom that every sheet is. Under glass it is a frosted pane with a lit top
 * edge: what lies under it blurs, and it lets that through.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheet(
    onDismiss: () -> Unit,
    state: SheetState,
    gestures: Boolean = true,
    properties: ModalBottomSheetProperties = ModalBottomSheetProperties(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = Qashy.glass
    // In battery saver nothing blurs, and the screen would show sharp through, so the sheet stays solid.
    val frosted = glass != null && LocalBlurOn.current
    val sheets = LocalSheets.current
    val under = remember { sheets.intValue }
    // Counted while it is up or on its way, so that the blur below leaves as it does.
    if (state.targetValue != SheetValue.Hidden) {
        DisposableEffect(sheets) {
            sheets.intValue++
            onDispose { sheets.intValue-- }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        sheetGesturesEnabled = gestures,
        containerColor = if (frosted) Qashy.colors.sheet.copy(alpha = glass.sheet) else Qashy.colors.sheet,
        dragHandle = { if (glass == null) BottomSheetDefaults.DragHandle() else LitHandle(glass) },
        properties = properties,
    ) {
        // Under a sheet that opens over this one, this one's own words blur too.
        Box {
            Column(Modifier.behindSheets(under + 1)) { OnSheet { content() } }
            // What is saved is read once the sheet has gone: no key may still change it on the way.
            if (state.targetValue == SheetValue.Hidden) TouchShield(Modifier.matchParentSize())
        }
    }
}

/** Lies over what is on its way out, and takes the touches meant for it. */
@Composable
internal fun TouchShield(modifier: Modifier) = Box(modifier.pointerInput(Unit) {})

/** How many sheets are up. */
internal val LocalSheets = staticCompositionLocalOf { mutableIntStateOf(0) }

/**
 * Blurs this while more than [under] sheets are up, under glass. It is the app's own drawing that
 * blurs, so it comes out the same on every phone.
 */
@Composable
internal fun Modifier.behindSheets(under: Int): Modifier = blurredWhen(LocalSheets.current.intValue > under)

/** Blurs this under glass while something is up over it. */
@Composable
internal fun Modifier.blurredWhen(covered: Boolean): Modifier {
    if (Qashy.glass == null) return this
    val blurred = LocalBlurOn.current && covered
    val here by animateFloatAsState(if (blurred) 1f else 0f, tween(260), label = "behind")
    return graphicsLayer {
        val radius = 20.dp.toPx() * here
        renderEffect = if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
    }
}

/** The handle, with the light along the sheet's top edge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LitHandle(glass: Glass) {
    val shape = BottomSheetDefaults.ExpandedShape
    Box(
        Modifier.fillMaxWidth().drawWithCache {
            val line = 1.dp.toPx()
            // Taller than the handle and cut off at its foot, so that only the top edge and its corners show.
            val outline = shape.createOutline(
                Size((size.width - line).coerceAtLeast(0f), (size.height * 3).coerceAtLeast(0f)),
                layoutDirection,
                this,
            )
            val rim = Brush.verticalGradient(listOf(glass.rim, glass.rimFaint), 0f, size.height)
            onDrawBehind {
                clipRect { translate(line / 2, line / 2) { drawOutline(outline, rim, style = Stroke(line)) } }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        BottomSheetDefaults.DragHandle()
    }
}
