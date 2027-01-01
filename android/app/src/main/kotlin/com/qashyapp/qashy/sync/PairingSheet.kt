package com.qashyapp.qashy.sync

import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import android.icu.text.ListFormatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.expense.Calculator
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.DangerButton
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.Sheet
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.Warning
import java.util.Locale
import kotlinx.coroutines.delay

/** How "Save a backup first" goes, where there is anything to save. */
class SaveFirst(val saved: Boolean, val save: () -> Unit)

/** Adding a device, from looking for it to the same records on both. */
@Composable
fun PairingSheet(flow: PairingFlow, onClose: () -> Unit, saveFirst: SaveFirst? = null, onDone: () -> Unit = onClose) {
    val state by flow.state.collectAsStateWithLifecycle()
    val title = when (val now = state) {
        is PairState.Searching -> stringResource(R.string.sync_add)
        is PairState.Comparing -> stringResource(R.string.pair_same)
        is PairState.Choosing -> stringResource(R.string.pair_keep)
        is PairState.Joining -> stringResource(if (now.group.isEmpty()) R.string.pair_replace else R.string.pair_join)
        is PairState.Waiting -> stringResource(R.string.pair_waiting, now.name)
        is PairState.Copying -> stringResource(R.string.pair_copying)
        is PairState.Done -> stringResource(if (now.formed) R.string.pair_paired else R.string.pair_joined)
        is PairState.Failed -> stringResource(
            if (now.problem == PairProblem.Unconfirmed) R.string.pair_unconfirmed else R.string.pair_failed,
        )
    }
    Sheet(title, onClose, held = state is PairState.Copying) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val cancel = { if (flow.cancel()) close(onClose) }
            when (val now = state) {
                is PairState.Searching -> Searching(now.found, flow::pick)
                is PairState.Comparing -> Comparing(now, flow::match, cancel)
                is PairState.Choosing -> Choosing(now, flow::keep, cancel)
                is PairState.Joining -> Joining(now, saveFirst, flow::join, cancel)
                is PairState.Waiting -> {
                    Note(stringResource(R.string.pair_copying_note))
                    QuietButton(stringResource(R.string.cancel), cancel)
                }

                is PairState.Copying -> {
                    Note(stringResource(R.string.pair_copying_note))
                    Filling()
                    if (!now.finishing) {
                        QuietButton(stringResource(R.string.cancel), onClick = {
                            if (flow.cancel()) close(onClose)
                        })
                    }
                }

                is PairState.Done -> {
                    Note(stringResource(if (now.formed) R.string.pair_paired_note else R.string.pair_joined_note))
                    SheetButton(stringResource(R.string.done), { close(onDone) }, Modifier.fillMaxWidth(), filled = true)
                }

                is PairState.Failed -> {
                    Note(
                        when (now.problem) {
                            PairProblem.Lost -> stringResource(R.string.pair_lost)
                            PairProblem.Unconfirmed -> stringResource(R.string.pair_unconfirmed_note, now.name)
                            PairProblem.Together -> stringResource(R.string.pair_together, now.name)
                            PairProblem.Apart -> stringResource(R.string.pair_apart, now.name)
                            PairProblem.Empty -> stringResource(R.string.pair_empty)
                            PairProblem.Network -> stringResource(R.string.pair_network)
                        },
                    )
                    SheetButton(stringResource(R.string.pair_again), flow::again, Modifier.fillMaxWidth(), filled = true)
                    QuietButton(stringResource(R.string.cancel), cancel)
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, color = Qashy.colors.muted)

@Composable
private fun Searching(found: List<Found>, onPick: (Found) -> Unit) {
    Note(stringResource(R.string.pair_find_note))
    Radar()
    found.forEach { phone ->
        key(phone.id) {
            val shown = remember { MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(shown, enter = fadeIn() + slideInVertically { it / 3 }) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .held(rounded(22.dp))
                        .clickable(role = Role.Button) { onPick(phone) }
                        .pane(Qashy.colors.well, rounded(22.dp))
                        .heightIn(min = 68.dp)
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.device, contentDescription = null, Modifier.size(24.dp))
                    Text(phone.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Icon(Icons.forward, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.muted)
                }
            }
        }
    }
    if (found.isEmpty()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 68.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.pair_looking), color = Qashy.colors.muted, fontWeight = FontWeight.SemiBold)
        }
    }
}

private val ripple = CubicBezierEasing(0.2f, 0.6f, 0.4f, 1f)

/** Rings going out from this phone while it looks. */
@Composable
private fun Radar() {
    val accent = Qashy.colors.accent
    val mark = Qashy.colors.mark
    val time by rememberInfiniteTransition(label = "radar").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "ring",
    )
    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(180.dp)) {
            repeat(3) { ring ->
                val out = ripple.transform((time + ring / 3f) % 1f)
                drawCircle(
                    mark,
                    radius = (size.minDimension / 2 - 2.dp.toPx()) * (0.35f + 0.65f * out),
                    alpha = 0.8f * (1 - out),
                    style = Stroke(3.dp.toPx()),
                )
            }
        }
        Box(Modifier.size(64.dp).background(accent, rounded(32.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.device, contentDescription = null, Modifier.size(28.dp), tint = Qashy.colors.onAccent)
        }
    }
}

@Composable
private fun Comparing(state: PairState.Comparing, onMatch: () -> Unit, onCancel: () -> Unit) {
    Note(stringResource(R.string.pair_with, state.name))
    // A digit at a time, as they are compared.
    val spoken = stringResource(R.string.pair_code, state.code.toList().joinToString(" "))
    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 320.dp).fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            state.code.forEachIndexed { index, digit ->
                if (index == 3) Spacer(Modifier.width(2.dp))
                val drop = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(index * 50L)
                    drop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f))
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(68.dp)
                        .graphicsLayer {
                            alpha = drop.value.coerceIn(0f, 1f)
                            translationY = (1 - drop.value) * 14.dp.toPx()
                        }
                        .background(Qashy.colors.well, rounded(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        digit.toString(),
                        style = QashyText.title.copy(fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold),
                    )
                }
            }
        }
    }
    if (state.weaker) Warning(stringResource(R.string.pair_weaker, state.name))
    SheetButton(
        if (state.matched) stringResource(R.string.pair_waiting, state.name) else stringResource(R.string.pair_match),
        onMatch,
        Modifier.fillMaxWidth(),
        filled = true,
        enabled = !state.matched,
    )
    QuietButton(stringResource(R.string.pair_differ), onCancel)
}

@Composable
private fun Choosing(state: PairState.Choosing, onKeep: (mine: Boolean) -> Unit, onCancel: () -> Unit) {
    var mine by rememberSaveable { mutableStateOf(true) }
    Note(stringResource(R.string.pair_keep_note))
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Side(stringResource(R.string.pair_this), state.mine, mine, { mine = true }, Modifier.weight(1f).fillMaxHeight())
        Side(state.name, state.theirs, !mine, { mine = false }, Modifier.weight(1f).fillMaxHeight())
    }
    val here = stringResource(R.string.pair_this_lower)
    Warning(stringResource(R.string.pair_replaced, if (mine) state.name else here))
    DangerButton(stringResource(R.string.pair_keep_winner, if (mine) here else state.name), { onKeep(mine) })
    QuietButton(stringResource(R.string.cancel), onCancel)
}

/** What one of the two phones holds, to be picked. */
@Composable
private fun Side(name: String, records: Standing, on: Boolean, onPick: () -> Unit, modifier: Modifier) {
    val shape = rounded(22.dp)
    val ring by animateDpAsState(if (on) 3.dp else 0.dp, label = "ring")
    Column(
        modifier
            .clip(shape)
            .selectable(on, role = Role.RadioButton, onClick = onPick)
            .background(Qashy.colors.well, shape)
            .then(if (ring > 0.dp) Modifier.border(ring, Qashy.colors.mark, shape) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(name, fontWeight = FontWeight.Bold)
        Text(
            Calculator.grouped(records.expenses.toString()),
            Modifier.padding(top = 6.dp),
            style = QashyText.title.copy(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold),
        )
        Text(pluralStringResource(R.plurals.pair_expenses, records.expenses), color = Qashy.colors.muted, fontSize = 13.sp)
        Text(
            stringResource(
                R.string.pair_counts,
                pluralStringResource(R.plurals.pair_budgets, records.budgets, records.budgets),
                pluralStringResource(R.plurals.pair_subs, records.subscriptions, records.subscriptions),
            ),
            color = Qashy.colors.muted,
            fontSize = 13.sp,
        )
    }
}

/** The last look before this phone's records make way for the others'. */
@Composable
private fun Joining(state: PairState.Joining, saveFirst: SaveFirst?, onJoin: () -> Unit, onCancel: () -> Unit) {
    val forming = state.group.isEmpty()
    Note(
        if (forming) {
            stringResource(R.string.pair_replace_note, state.name)
        } else {
            stringResource(R.string.pair_join_note, listed(state.group))
        },
    )
    Warning(stringResource(if (forming) R.string.pair_replace_warning else R.string.pair_join_warning))
    if (saveFirst != null) {
        SheetButton(
            stringResource(if (saveFirst.saved) R.string.pair_backup_saved else R.string.pair_backup_first),
            saveFirst.save,
            Modifier.fillMaxWidth(),
        )
    }
    DangerButton(stringResource(if (forming) R.string.pair_replace_confirm else R.string.pair_join_confirm), onJoin)
    QuietButton(stringResource(R.string.cancel), onCancel)
}

/** "Pixel 8 and Tablet", "A, B and C". */
fun listed(names: List<String>): String = ListFormatter.getInstance(Locale.UK).format(names)

/** How far along can't be told, so the bar fills once and waits near the end. */
@Composable
private fun Filling() {
    val fill = remember { Animatable(0.04f) }
    LaunchedEffect(Unit) { fill.animateTo(0.92f, tween(2200, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))) }
    val accent = Qashy.colors.mark
    val well = Qashy.colors.well
    Canvas(Modifier.fillMaxWidth().padding(vertical = 18.dp).height(14.dp)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(well, cornerRadius = round)
        drawRoundRect(accent, size = size.copy(width = size.width * fill.value), cornerRadius = round)
    }
}
