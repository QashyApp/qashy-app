package com.qashyapp.qashy.ui

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.theme.cast
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = rounded(28.dp)
    val fill = if (enabled) Qashy.colors.accent else Qashy.colors.well
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (enabled) Modifier.cast(fill, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .pane(fill, shape, filled = enabled)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (enabled) Qashy.colors.onAccent else Qashy.colors.muted
        Text(text, color = ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Qashy.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** A dialog's answer. */
@Composable
fun DialogButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(onClick, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = Qashy.colors.accentInk)) {
        Text(text)
    }
}

/** A row of choices in one well, one of them selected. */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** How much of the width each takes, against the others. */
    weight: (T) -> Float = { 1f },
    /** Which can be chosen as things stand. */
    enabled: (T) -> Boolean = { true },
    /** How many share a row. The rest run on to further rows of the same well. */
    perRow: Int = options.size,
) {
    // Under glass one drop runs between the choices, and can be dragged; flat, each fills itself.
    val glass = Qashy.glass
    val choices = remember { Choices<T>() }
    // The places of choices no longer offered would lie over the ones that are.
    remember(options) { choices.places.keys.retainAll(options) }
    val follows = glass?.follows == true
    val ridges = rememberRidges(follows)
    // Following letters end with a firmer click where the drop lands.
    val confirm = rememberConfirm()
    // Only once it is chosen: some choices just open a question.
    var picked by remember { mutableStateOf<T?>(null) }
    LaunchedEffect(selected) {
        if (picked == selected) confirm()
        picked = null
    }
    val pick = { option: T ->
        if (follows && option != selected) picked = option
        onSelect(option)
    }
    Box(
        modifier
            .fillMaxWidth()
            .pane(Qashy.colors.well, rounded(24.dp))
            .padding(4.dp),
    ) {
        if (glass != null) {
            choices.places[selected]?.let { Drop(choices, it, Qashy.colors.accent, rounded(20.dp), ridges) }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (glass != null) {
                        Modifier
                            .onPlaced {
                                choices.room = it
                                ridges?.room = it
                            }
                            .draggedOver(choices, selected, enabled, pick)
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (follows) {
                        Modifier.inked(Qashy.colors.onAccent, rounded(20.dp)) { choices.drop.takeIf { selected in choices.places } }
                    } else {
                        Modifier
                    },
                )
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.chunked(perRow.coerceAtLeast(1)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { option ->
                        val on = option == selected
                        // What the drop is on, or is being dragged over. Before it is measured there is no drop.
                        // When letters follow the glass, its drawing colors them instead.
                        val covered = if (glass == null) {
                            on
                        } else {
                            !follows && option == (choices.over ?: selected) && selected in choices.places
                        }
                        val fill by animateColorAsState(if (on && glass == null) Qashy.colors.accent else Color.Transparent, label = "segment")
                        Box(
                            Modifier
                                .weight(weight(option))
                                .heightIn(min = 44.dp)
                                .then(if (glass != null) choices.place(option) else Modifier)
                                .selectable(on, enabled = enabled(option), role = Role.RadioButton) { pick(option) }
                                .alpha(if (enabled(option)) 1f else 0.4f)
                                .background(fill, rounded(20.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            // A long word in large text shrinks to fit: it never breaks in the middle.
                            val ridge = rememberRidge(ridges)
                            Text(
                                label(option),
                                Modifier.padding(horizontal = 2.dp).onGloballyPositioned { ridge.at = it },
                                onTextLayout = { ridge.text = it },
                                color = if (covered) Qashy.colors.onAccent else Qashy.colors.ink,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = LocalTextStyle.current.fontSize),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A setting with a title, a line of explanation and a switch. The whole row toggles it. */
@Composable
fun SwitchRow(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val glass = Qashy.glass
    val touches = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .held(rounded(16.dp))
            .toggleable(checked, touches, LocalIndication.current, enabled, Role.Switch, onChange)
            .alpha(if (enabled) 1f else 0.6f)
            // Compact closes up around the switch, but not below a finger's width.
            .heightIn(min = 48.dp)
            .padding(vertical = if (detail.isEmpty()) Qashy.room.rowPad else Qashy.room.inside - 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (detail.isNotEmpty()) {
                Text(detail, color = Qashy.colors.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
        }
        if (glass != null) {
            GlassSwitch(checked, touches)
        } else {
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Qashy.colors.accent,
                    uncheckedThumbColor = Qashy.colors.muted,
                    uncheckedTrackColor = Qashy.colors.line,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

/** The frame shared by the four tabs: a large title above scrolling content. */
@Composable
fun TabScreen(title: String, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            // Below the status bar, with a fade where content leaves the top.
            .statusBarsPadding()
            .fadedTop(scroll)
            .verticalScroll(scroll)
            .padding(start = Qashy.room.side, end = Qashy.room.side, top = Qashy.room.top, bottom = 32.dp + LocalFloating.current.bar),
    ) {
        Text(title, style = QashyText.title, modifier = Modifier.padding(bottom = Qashy.room.inside).semantics { heading() })
        content()
    }
}

/** Text so large that a name and an amount no longer fit side by side. */
@Composable
@ReadOnlyComposable
fun largeText(): Boolean = LocalDensity.current.fontScale > 1.3f

/** On a tablet or an unfolded phone, what would stretch from edge to edge stays in a column. */
fun Modifier.centered() = fillMaxWidth().wrapContentWidth().widthIn(max = 600.dp).fillMaxWidth()

/** Stands where a tab's content will be. */
@Composable
fun ComingSoon(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .pane(Qashy.colors.well, rounded(32.dp))
            .padding(22.dp),
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

/** What floats over the bottom of the screens: a list ends clear of it. */
data class Floating(
    /** How much of the bottom a floating bar covers. A docked one covers none: screens end above it. */
    val bar: Dp = 0.dp,
    /** Whether the + has the screen's corner, where it covers what is under it. */
    val plus: Boolean = true,
) {
    /** What a tab that adds things leaves free below its last one. */
    val listEnd: Dp get() = bar + if (plus) 104.dp else 32.dp
}

val LocalFloating = compositionLocalOf { Floating() }

/** The big button that adds something. Its size comes from [modifier]. */
@Composable
fun AddButton(
    label: String,
    /** Null while it is on its way out: it then takes no touch, and what slides under it can be tapped. */
    onClick: (() -> Unit)?,
    corner: Dp,
    icon: Dp,
    modifier: Modifier = Modifier,
    /** A piece of glass to be drawn on, in place of the solid accent. */
    surface: Modifier? = null,
) {
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    Box(
        // The shadow comes after the tap, so that it dips with the button.
        modifier
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .then(surface ?: Modifier.shadow(10.dp, shape).background(Qashy.colors.accent)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.plus, contentDescription = label, Modifier.size(icon), tint = Qashy.colors.onAccent)
    }
}
