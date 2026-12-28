package com.qashyapp.qashy.ui

import android.view.WindowManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import com.qashyapp.qashy.theme.Glass
import com.qashyapp.qashy.theme.OnSheet
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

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
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !holding },
    )
    val close = rememberSheetCloser(state)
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
 * edge: the screen behind it blurs, and it lets that through.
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
    // Where Android won't blur, the screen behind would show sharp through it, so the sheet stays solid.
    val frosted = glass != null && rememberBlurOn()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        sheetGesturesEnabled = gestures,
        containerColor = if (frosted) Qashy.colors.sheet.copy(alpha = glass.sheet) else Qashy.colors.sheet,
        dragHandle = { if (glass == null) BottomSheetDefaults.DragHandle() else LitHandle(glass) },
        properties = properties,
    ) {
        if (frosted) BlurBehind(state)
        OnSheet { content() }
    }
}

/** Blurs the screen behind a sheet, coming and going with it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlurBehind(state: SheetState) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val full = with(LocalDensity.current) { 24.dp.roundToPx() }
    val here = remember { Animatable(0f) }
    LaunchedEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        launch { snapshotFlow { state.targetValue == SheetValue.Hidden }.collectLatest { here.animateTo(if (it) 0f else 1f, tween(220)) } }
        // A few steps, as each one lays the window out again.
        snapshotFlow { (here.value * BLUR_STEPS).roundToInt() }.distinctUntilChanged().collect { step ->
            window.attributes = window.attributes.also { it.blurBehindRadius = full * step / BLUR_STEPS }
        }
    }
}

private const val BLUR_STEPS = 6

/** The handle, with the light along the sheet's top edge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LitHandle(glass: Glass) {
    val shape = BottomSheetDefaults.ExpandedShape
    Box(
        Modifier.fillMaxWidth().drawWithCache {
            val line = 1.dp.toPx()
            // Taller than the handle and cut off at its foot, so that only the top edge and its corners show.
            val outline = shape.createOutline(Size(size.width - line, size.height * 3), layoutDirection, this)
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
