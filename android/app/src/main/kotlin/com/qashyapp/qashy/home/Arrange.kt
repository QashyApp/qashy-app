package com.qashyapp.qashy.home

import androidx.compose.ui.graphics.compositeOver
import com.qashyapp.qashy.theme.held
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.HomeBlock
import com.qashyapp.qashy.data.HomeLayout
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.PrimaryButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A block's name, and what it holds. */
private val HomeBlock.label: Int
    get() = when (this) {
        HomeBlock.Budget -> R.string.block_budget
        HomeBlock.Due -> R.string.due_now
        HomeBlock.Upcoming -> R.string.coming_up
        HomeBlock.Categories -> R.string.by_category
        HomeBlock.Budgets -> R.string.all_budgets
        HomeBlock.Expenses -> R.string.block_expenses
    }

private val HomeBlock.detail: Int
    get() = when (this) {
        HomeBlock.Budget -> R.string.block_budget_detail
        HomeBlock.Due -> R.string.block_due_detail
        HomeBlock.Upcoming -> R.string.coming_up_detail
        HomeBlock.Categories -> R.string.by_category_detail
        HomeBlock.Budgets -> R.string.all_budgets_detail
        HomeBlock.Expenses -> R.string.block_expenses_detail
    }

/**
 * Where a block dragged [lift] pixels from its place at [at] ends up: past half of a neighbor, the two
 * trade places. Returns the new order, and how far the block still is from its place in it, which at
 * either end is no further than [give].
 */
internal fun <T> traded(order: List<T>, at: Int, lift: Float, give: Float, height: (T) -> Int): Pair<List<T>, Float> {
    val next = order.toMutableList()
    var here = at
    var left = lift
    while (here < next.lastIndex && left > height(next[here + 1]) / 2f) {
        left -= height(next[here + 1])
        next.add(here, next.removeAt(here + 1))
        here++
    }
    while (here > 0 && left < -height(next[here - 1]) / 2f) {
        left += height(next[here - 1])
        next.add(here, next.removeAt(here - 1))
        here--
    }
    if (here == 0) left = left.coerceAtLeast(-give)
    if (here == next.lastIndex) left = left.coerceAtMost(give)
    return next to left
}

/** Home's blocks while they are moved about: which one is held, and how far it is from its place. */
@Stable
internal class Arranger(
    private val view: View,
    private val scope: CoroutineScope,
    private val onChange: () -> (HomeLayout) -> Unit,
) {
    /** The order as dragged, over the layout it was dragged from. It lapses once another is saved. */
    private class Held(val from: HomeLayout, val order: List<HomeBlock>)

    private var held by mutableStateOf<Held?>(null)

    /** How far past the first and last places a block can be pulled. */
    private val give = 8 * view.resources.displayMetrics.density
    private var settling: Job? = null

    /** Whether a finger is on [dragged]. It isn't while the block settles. */
    private var grabbed = false
    val heights = mutableMapOf<HomeBlock, Int>()

    var dragged by mutableStateOf<HomeBlock?>(null)
        private set

    /** Read while drawing only, so that a drag moves its block without composing anything. */
    var lift by mutableFloatStateOf(0f)
        private set

    fun order(layout: HomeLayout): List<HomeBlock> = held?.takeIf { it.from == layout }?.order ?: layout.shown

    fun grab(block: HomeBlock) {
        // One block at a time: a second finger takes hold of nothing.
        if (grabbed) return
        settling?.cancel()
        // One caught while settling stays where it is.
        if (dragged != block) lift = 0f
        grabbed = true
        dragged = block
        view.performHapticFeedback(HapticFeedbackConstants.DRAG_START)
    }

    fun holds(block: HomeBlock) = grabbed && dragged == block

    /** True if the block traded places. */
    fun drag(layout: HomeLayout, block: HomeBlock, by: Float): Boolean {
        if (!holds(block)) return false
        val order = order(layout)
        val (next, left) = traded(order, order.indexOf(block), lift + by, give) { heights[it] ?: Int.MAX_VALUE }
        lift = left
        if (next == order) return false
        held = Held(layout, next)
        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        return true
    }

    fun drop(layout: HomeLayout, block: HomeBlock) {
        if (!holds(block)) return
        grabbed = false
        val order = order(layout)
        if (order != layout.shown) onChange()(layout.ordered(order))
        settling = scope.launch {
            animate(lift, 0f) { value, _ -> lift = value }
            dragged = null
        }
    }

    /** One place up or down, for those who can't drag. */
    fun step(layout: HomeLayout, block: HomeBlock, down: Boolean) {
        val order = order(layout).toMutableList()
        val at = order.indexOf(block)
        val to = (at + if (down) 1 else -1).coerceIn(0, order.lastIndex)
        if (at == to) return
        order.add(to, order.removeAt(at))
        held = Held(layout, order)
        onChange()(layout.ordered(order))
    }

    fun put(layout: HomeLayout, block: HomeBlock, away: Boolean) {
        val order = order(layout)
        held = null
        val arranged = layout.ordered(order)
        onChange()(arranged.copy(hidden = if (away) arranged.hidden + block else arranged.hidden - block))
    }
}

@Composable
internal fun rememberArranger(onChange: (HomeLayout) -> Unit): Arranger {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val change by rememberUpdatedState(onChange)
    return remember(view, scope) { Arranger(view, scope) { change } }
}

/** The blocks as tiles to drag, then those put away, then the way out. */
internal fun LazyListScope.arrangeItems(arranger: Arranger, layout: HomeLayout, list: LazyListState, onDone: () -> Unit) {
    item(key = "arrange") { Heading(stringResource(R.string.drag_to_reorder)) }
    items(arranger.order(layout), key = { "tile $it" }) { block ->
        val held = arranger.dragged == block
        Tile(
            arranger,
            layout,
            block,
            list,
            if (held) {
                Modifier.zIndex(1f).graphicsLayer { translationY = arranger.lift }
            } else {
                Modifier.animateItem()
            },
        )
    }
    val away = layout.order.filter { it in layout.hidden }
    if (away.isNotEmpty()) {
        item(key = "hidden") { Heading(stringResource(R.string.hidden_blocks), Modifier.animateItem()) }
        items(away, key = { "away $it" }) { block ->
            AwayTile(block, { arranger.put(layout, block, away = false) }, Modifier.animateItem())
        }
    }
    item(key = "done") {
        PrimaryButton(stringResource(R.string.done), onDone, Modifier.animateItem().padding(top = 8.dp))
    }
}

@Composable
private fun Tile(
    arranger: Arranger,
    layout: HomeLayout,
    block: HomeBlock,
    list: LazyListState,
    modifier: Modifier,
) {
    val now by rememberUpdatedState(layout)
    val held = arranger.dragged == block
    val order = arranger.order(layout)
    val first = order.firstOrNull() == block
    val last = order.lastOrNull() == block
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    val shape = rounded(22.dp)

    // A drag ends with its tile, and the list must not let go of a tile that is held.
    DisposableEffect(block) { onDispose { arranger.drop(now, block) } }
    val pinnable = LocalPinnableContainer.current
    if (held) {
        DisposableEffect(pinnable) {
            val pin = pinnable?.pin()
            onDispose { pin?.release() }
        }
    }

    fun move(by: Float) {
        if (!arranger.holds(block)) return
        var pull = by
        // Past an edge of the screen the list comes along, no faster than the finger.
        val info = list.layoutInfo
        info.visibleItemsInfo.firstOrNull { it.key == "tile $block" }?.let { tile ->
            val top = tile.offset + arranger.lift + by
            val past = if (by < 0) {
                (top - info.viewportStartOffset).coerceIn(by, 0f)
            } else {
                (top + tile.size - (info.viewportEndOffset - info.afterContentPadding)).coerceIn(0f, by)
            }
            if (past != 0f) pull += list.dispatchRawDelta(past)
        }
        // The list keeps its place by number, not by the tile that was first in sight, which may be moving.
        if (arranger.drag(now, block, pull)) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
    }

    // A tile carried over another must not show it through, as glass would.
    val fill = if (held && Qashy.glass != null) Qashy.colors.card.compositeOver(Qashy.colors.background) else Qashy.colors.card
    Row(
        modifier
            .onSizeChanged { arranger.heights[block] = it.height }
            .padding(bottom = 8.dp)
            .fillMaxWidth()
            .shadow(if (held) 12.dp else 0.dp, shape)
            .pane(fill, shape)
            .heightIn(min = 64.dp)
            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // The grip takes hold at once. The words need a long press, so that the list can still be scrolled.
        Box(
            Modifier.size(48.dp).pointerInput(block) {
                detectVerticalDragGestures(
                    onDragStart = { arranger.grab(block) },
                    onDragEnd = { arranger.drop(now, block) },
                    onDragCancel = { arranger.drop(now, block) },
                ) { change, by ->
                    change.consume()
                    move(by)
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.grip, contentDescription = null, Modifier.size(20.dp), tint = Qashy.colors.muted)
        }
        Column(
            Modifier
                .weight(1f)
                .pointerInput(block) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { arranger.grab(block) },
                        onDragEnd = { arranger.drop(now, block) },
                        onDragCancel = { arranger.drop(now, block) },
                    ) { change, by ->
                        change.consume()
                        move(by.y)
                    }
                }
                .semantics(mergeDescendants = true) {
                    customActions = listOfNotNull(
                        CustomAccessibilityAction(up) {
                            arranger.step(now, block, down = false)
                            true
                        }.takeUnless { first },
                        CustomAccessibilityAction(down) {
                            arranger.step(now, block, down = true)
                            true
                        }.takeUnless { last },
                    )
                },
        ) {
            Text(stringResource(block.label), fontWeight = FontWeight.Bold)
            Text(stringResource(block.detail), color = Qashy.colors.muted, fontSize = 13.sp)
        }
        val hide = stringResource(R.string.hide_named, stringResource(block.label))
        Chip(stringResource(R.string.hide_block), hide) { arranger.put(now, block, away = true) }
    }
}

/** A block that is put away, drawn as an empty place for it. */
@Composable
private fun AwayTile(block: HomeBlock, onShow: () -> Unit, modifier: Modifier) {
    val line = Qashy.colors.line
    val corner = Qashy.corner(22.dp)
    Row(
        modifier
            .padding(bottom = 8.dp)
            .fillMaxWidth()
            .drawBehind {
                val width = 1.5.dp.toPx()
                val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                drawRoundRect(
                    line,
                    cornerRadius = CornerRadius(corner.toPx()),
                    style = Stroke(width, pathEffect = dashes),
                )
            }
            .heightIn(min = 64.dp)
            .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(stringResource(block.label), fontWeight = FontWeight.Bold)
            Text(stringResource(block.detail), color = Qashy.colors.muted, fontSize = 13.sp)
        }
        Chip(stringResource(R.string.show_block), stringResource(R.string.show_named, stringResource(block.label)), onShow)
    }
}

@Composable
private fun Chip(text: String, spoken: String, onClick: () -> Unit) {
    val shape = rounded(18.dp)
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .held(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .pane(Qashy.colors.well, shape)
            .padding(horizontal = 14.dp)
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}
