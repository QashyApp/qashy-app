package com.qashyapp.qashy.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.LOOK_NAME_LENGTH
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.SavedLook
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.wears
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Sheet
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SheetField
import com.qashyapp.qashy.ui.rememberConfirm
import kotlin.math.min

/**
 * Whole looks to put on in one tap: the two ready-made ones, then those saved on this phone, and below
 * them the two ways to a new one. Holding a saved one renames or deletes it.
 */
@Composable
internal fun LookChoices(settings: Settings, model: LooksViewModel, onLook: ((Look) -> Look) -> Unit) {
    var held by rememberSaveable { mutableStateOf<String?>(null) }
    val inside = Qashy.room.inside
    val look = settings.look
    val saved = settings.savedLooks
    val worn = saved.firstOrNull(settings::wears)
    val scroll = rememberScrollState()
    Column(
        // No room at the sides: the looks run on to the card's own edges.
        Modifier.fillMaxWidth().pane(Qashy.colors.card, rounded(28.dp)).padding(vertical = inside),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(R.string.looks),
            Modifier.padding(horizontal = inside).semantics { heading() },
            fontWeight = FontWeight.SemiBold,
        )
        BoxWithConstraints(Modifier.fillMaxWidth().shadedSides(scroll)) {
            TwoRows(maxWidth - inside * 2, Modifier.horizontalScroll(scroll).padding(horizontal = inside)) {
                val flat = look.inFlat(Look())
                val glass = look.inGlass()
                LookChip(stringResource(R.string.style_flat), worn == null && look.looksLike(flat), { onLook { it.inFlat(Look()) } })
                LookChip(stringResource(R.string.style_glass), worn == null && look.looksLike(glass), { onLook { it.inGlass() } })
                saved.forEach { one ->
                    key(one.id) {
                        LookChip(
                            one.name,
                            one == worn,
                            onClick = { model.wear(one) },
                            onHold = { held = one.id },
                            modifier = if (one.id == model.added) Modifier.comingIntoView(inside) { model.added = null } else Modifier,
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = inside, top = 4.dp, end = inside),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val resources = LocalResources.current
            SaveButton(enabled = worn == null, Modifier.weight(1f)) {
                val taken = saved.mapTo(HashSet()) { it.name }
                model.save(generateSequence(1) { it + 1 }.map { resources.getString(R.string.my_look, it) }.first { it !in taken })
            }
            SheetButton(stringResource(R.string.random_mix), model::mix, Modifier.weight(1f))
        }
    }
    saved.firstOrNull { it.id == held }?.let { one -> LookSheet(one, model) { held = null } }
}

@Composable
private fun LookChip(
    name: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onHold: (() -> Unit)? = null,
) {
    val fill by animateColorAsState(if (on) Qashy.colors.ink else Qashy.colors.well, label = "chip")
    val ink by animateColorAsState(if (on) Qashy.colors.background else Qashy.colors.ink, label = "chip ink")
    Box(
        modifier
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = onHold?.let { stringResource(R.string.rename_or_delete) },
                onLongClick = onHold,
                onClick = onClick,
            )
            .semantics { selected = on }
            // Room to touch above and below, which is also what parts the two rows.
            .padding(vertical = 4.dp)
            .pane(fill, rounded(20.dp))
            .heightIn(min = 40.dp)
            .widthIn(max = 260.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(name, color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Scrolls what it is on into sight, clear of the shaded edge, and then says so. */
@Composable
private fun Modifier.comingIntoView(clear: Dp, done: () -> Unit): Modifier {
    val into = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val side = with(LocalDensity.current) { clear.toPx() }
    LaunchedEffect(Unit) {
        // Once it has been placed.
        withFrameNanos {}
        into.bringIntoView(Rect(-side, 0f, size.width + side, size.height.toFloat()))
        done()
    }
    return bringIntoViewRequester(into).onSizeChanged { size = it }
}

/**
 * The row of each of the [widths]. They fill [room] in the first row, then in the second. Past that
 * each joins the shorter row, so that both run on to the side together and none already there moves.
 */
internal fun twoRows(widths: List<Int>, room: Int, gap: Int): List<Int> {
    val ends = intArrayOf(0, 0)
    var filling = 0
    return widths.map { width ->
        if (filling < 2 && ends[filling] > 0 && ends[filling] + gap + width > room) filling++
        val row = when {
            filling < 2 -> filling
            ends[0] <= ends[1] -> 0
            else -> 1
        }
        ends[row] += (if (ends[row] > 0) gap else 0) + width
        row
    }
}

/** Lays [content] out in the one or two rows that [twoRows] gives it. */
@Composable
private fun TwoRows(room: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, _ ->
        val chips = measurables.map { it.measure(Constraints()) }
        val gap = 8.dp.roundToPx()
        val rows = twoRows(chips.map { it.width }, room.roundToPx(), gap)
        val tall = chips.maxOfOrNull { it.height } ?: 0
        val ends = intArrayOf(0, 0)
        val at = chips.mapIndexed { i, chip ->
            val row = rows[i]
            val x = if (ends[row] > 0) ends[row] + gap else 0
            ends[row] = x + chip.width
            IntOffset(x, row * tall)
        }
        layout(maxOf(ends[0], ends[1]), if (1 in rows) tall * 2 else tall) {
            chips.forEachIndexed { i, chip -> chip.placeRelative(at[i]) }
        }
    }
}

/** A soft shadow at each side that has more past it. */
@Composable
private fun Modifier.shadedSides(scroll: ScrollState): Modifier {
    val start by animateFloatAsState(if (scroll.canScrollBackward) 1f else 0f, label = "start shade")
    val end by animateFloatAsState(if (scroll.canScrollForward) 1f else 0f, label = "end shade")
    val shade = if (Qashy.colors.isDark) 0.32f else 0.12f
    return drawWithContent {
        drawContent()
        val wide = min(30.dp.toPx(), size.width)
        fun side(edge: Float, inner: Float, strength: Float) {
            if (strength <= 0f) return
            val dark = Color.Black.copy(alpha = shade * strength)
            val brush = Brush.horizontalGradient(
                0f to dark,
                0.45f to dark.copy(alpha = dark.alpha / 3),
                1f to Color.Transparent,
                startX = edge,
                endX = inner,
            )
            // Stops just past the looks, not out in the room left for touching them.
            drawRect(brush, Offset(minOf(edge, inner), 2.dp.toPx()), Size(wide, size.height - 4.dp.toPx()))
        }
        side(0f, wide, start)
        side(size.width, size.width - wide, end)
    }
}

/** A button in a dashed line: a place for one more. It rests while what is on is saved already. */
@Composable
private fun SaveButton(enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val line = Qashy.colors.muted
    val corner = Qashy.corner(28.dp)
    val there by animateFloatAsState(if (enabled) 1f else 0.45f, label = "save")
    Box(
        modifier
            .heightIn(min = 48.dp)
            .alpha(there)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .drawBehind {
                val width = 1.5.dp.toPx()
                val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                drawRoundRect(
                    line,
                    Offset(width / 2, width / 2),
                    Size(size.width - width, size.height - width),
                    CornerRadius(min(corner.toPx(), size.height / 2)),
                    Stroke(width, pathEffect = dashes),
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.save_look), fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

/** Renames or deletes one saved look. */
@Composable
private fun LookSheet(saved: SavedLook, model: LooksViewModel, onDismiss: () -> Unit) {
    Sheet(stringResource(R.string.saved_look), onDismiss) { close ->
        val name = rememberTextFieldState(saved.name)
        val confirm = rememberConfirm()
        SheetField(name, stringResource(R.string.look_name), maxLength = LOOK_NAME_LENGTH)
        SheetButton(
            stringResource(R.string.save_name),
            onClick = {
                val typed = name.text.toString().trim()
                close {
                    onDismiss()
                    if (typed.isNotEmpty() && typed != saved.name) model.rename(saved, typed)
                }
            },
            Modifier.fillMaxWidth(),
            filled = true,
        )
        SheetButton(
            stringResource(R.string.delete_look),
            onClick = {
                confirm()
                close {
                    onDismiss()
                    model.delete(saved)
                }
            },
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            color = Qashy.colors.over,
        )
    }
}
