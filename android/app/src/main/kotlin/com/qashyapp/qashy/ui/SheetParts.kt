package com.qashyapp.qashy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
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
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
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
        cursorBrush = SolidColor(Qashy.colors.accent),
        decorator = { field ->
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .background(Qashy.colors.well, RoundedCornerShape(16.dp))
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
            .background(Qashy.colors.over, RoundedCornerShape(28.dp))
            .padding(horizontal = 20.dp, vertical = 17.dp),
        color = Qashy.colors.background,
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
    Box(
        modifier
            .heightIn(min = if (filled) 56.dp else 48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .background(if (filled) Qashy.colors.accent else Qashy.colors.well, RoundedCornerShape(28.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (filled) Qashy.colors.onAccent else color,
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

/** Said above the button of a sheet that came back because saving didn't work. */
@Composable
fun SaveFailed(failed: Boolean) {
    if (!failed) return
    Text(
        stringResource(R.string.failed),
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = Qashy.colors.over,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
}

