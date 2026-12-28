package com.qashyapp.qashy.budget

import com.qashyapp.qashy.theme.held
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.category.CategorySheet
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Swipe
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.LocalFloating
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.SwipeAction
import com.qashyapp.qashy.ui.SwipeRow
import com.qashyapp.qashy.ui.fadedTop
import com.qashyapp.qashy.ui.regionWeekStart
import com.qashyapp.qashy.ui.rolling
import com.qashyapp.qashy.ui.shortDate
import com.qashyapp.qashy.ui.swipeAction
import java.time.LocalDate
import kotlin.math.abs

private val CARD: Shape
    @Composable get() = rounded(24.dp)

/** Every budget, how it stands now, and the way to change them. */
@Composable
fun BudgetScreen(model: BudgetViewModel, categories: CategoriesViewModel, look: BudgetLook, swipes: Swipes) {
    LifecycleResumeEffect(Unit) {
        model.resume()
        onPauseOrDispose {}
    }
    val today = model.today
    val weekStart = remember { regionWeekStart() }
    val rows by remember(today) { model.rows(today, weekStart) }.collectAsStateWithLifecycle(null)
    val names by categories.categories.collectAsStateWithLifecycle(null)

    Box(Modifier.fillMaxSize()) {
        // Nothing is drawn until it is all here, so that nothing slides into place and the list
        // comes back where it was left.
        val shown = rows
        val all = names
        if (shown != null && all != null) {
            val list = rememberLazyListState()
            LazyColumn(
                Modifier.fillMaxSize().statusBarsPadding().fadedTop(list),
                list,
                contentPadding = PaddingValues(start = Qashy.room.side, end = Qashy.room.side, top = Qashy.room.top, bottom = 32.dp + LocalFloating.current.bar),
                verticalArrangement = Arrangement.spacedBy(Qashy.room.gap),
            ) {
                item(key = "header") {
                    Column(Modifier.padding(bottom = Qashy.room.between)) {
                        Text(
                            stringResource(R.string.tab_budget),
                            style = QashyText.title,
                            modifier = Modifier.semantics { heading() },
                        )
                        val hint = if (shown.isEmpty()) stringResource(R.string.no_budget) else swipeHint(swipes)
                        Text(hint, color = Qashy.colors.muted)
                    }
                }
                items(shown, key = { it.plan.budget.id }) { row ->
                    BudgetItem(model, row, all, look, swipes, today, Modifier.animateItem())
                }
                item(key = "new") {
                    PrimaryButton(
                        stringResource(R.string.new_budget),
                        onClick = model::add,
                        Modifier.animateItem().padding(top = 6.dp),
                    )
                }
            }
        }
    }
    BudgetEditor(model, categories)
}

/** The budget sheet, while there is a budget being added or changed. */
@Composable
fun BudgetEditor(model: BudgetViewModel, categories: CategoriesViewModel) {
    // Read ahead of any sheet: it opens scrolled to the chosen category.
    val all by categories.categories.collectAsStateWithLifecycle(emptyList())
    val running by model.anyRunning.collectAsStateWithLifecycle(false)
    val draft = model.draft ?: return
    var making by rememberSaveable { mutableStateOf(false) }
    // What a delete will say was deleted: the name it had, whatever has been typed over it.
    val named = draft.editing?.let { budgetTitle(it, all) }.orEmpty()
    // A sheet that comes back after a failed save is a new one, ready to be tapped.
    key(draft.failures) {
        BudgetSheet(
            draft,
            all,
            model.today,
            // A first budget is on Home whatever is chosen here.
            offerHome = draft.editing != null || running,
            onNewCategory = { making = true },
            onSave = { model.save(draft) },
            onDelete = {
                draft.editing?.let { plan ->
                    model.close()
                    model.delete(plan, named)
                }
            },
            onDismiss = model::close,
        )
    }
    if (making) {
        CategorySheet(
            category = null,
            others = all,
            expenses = 0,
            onSave = { name, logo, picture ->
                draft.toggle(
                    categories.save(null, name, logo, picture) { id ->
                        draft.categories -= id
                        draft.failures++
                    },
                )
                making = false
            },
            onDelete = {},
            onDismiss = { making = false },
        )
    }
}

/** What a tap and each swipe on a budget do, as chosen under Appearance. */
@Composable
private fun swipeHint(swipes: Swipes): String {
    @Composable
    fun phrase(swipe: Swipe): String? = when (swipe) {
        Swipe.Delete -> stringResource(R.string.to_delete)
        Swipe.Edit -> stringResource(R.string.to_edit)
        Swipe.Duplicate -> stringResource(R.string.to_duplicate)
        Swipe.Own -> stringResource(R.string.for_home)
        Swipe.Off -> null
    }
    val right = phrase(swipes.right)
    val left = phrase(swipes.left)
    return when {
        right != null && right == left -> stringResource(R.string.hint_swipe_either, right)
        right != null && left != null -> stringResource(R.string.hint_swipes, right, left)
        right != null -> stringResource(R.string.hint_swipe_right, right)
        left != null -> stringResource(R.string.hint_swipe_left, left)
        else -> stringResource(R.string.tap_to_edit)
    }
}

@Composable
private fun BudgetItem(
    model: BudgetViewModel,
    row: BudgetRow,
    categories: List<Category>,
    look: BudgetLook,
    swipes: Swipes,
    today: LocalDate,
    modifier: Modifier,
) {
    val plan = row.plan
    val budget = plan.budget
    val standing = row.standing
    val currency = model.currency
    val finished = budget.isOver(today)
    val title = budgetTitle(plan, categories)

    val scope = if (plan.categories.isEmpty()) {
        stringResource(R.string.all_spending)
    } else {
        categories.filter { it.id in plan.categories }.joinToString(", ") { it.name }
    }
    val amount = formatMoney(budget.amountMinor, currency)
    val every = when (standing.kind) {
        BudgetKind.Week -> stringResource(R.string.summary_week, amount)
        BudgetKind.Month -> stringResource(R.string.summary_month, amount)
        BudgetKind.Custom -> stringResource(
            if (budget.repeats) R.string.summary_repeats else R.string.summary_days,
            amount,
            shortDate(standing.period.first, today),
            shortDate(standing.period.last, today),
        )
    }
    val carried = when {
        standing.carried > 0 -> stringResource(R.string.carried_over, formatRounded(standing.carried, currency))
        standing.carried < 0 -> stringResource(R.string.carried_short, formatRounded(-standing.carried, currency))
        else -> null
    }
    val detail = listOfNotNull(scope, every, carried).joinToString(", ")

    val left = rolling(standing.left)
    val margin = formatRounded(abs(left), currency)
    val note = when {
        finished -> stringResource(if (left >= 0) R.string.note_under else R.string.note_over, margin)
        else -> stringResource(if (left >= 0) R.string.note_left else R.string.note_over, margin)
    }
    val tag = when {
        row.onHome -> stringResource(R.string.on_home)
        finished -> stringResource(R.string.finished)
        standing.gone == 0 -> stringResource(R.string.starts, shortDate(standing.period.first, today))
        else -> null
    }

    val room = Qashy.room
    val delete = { model.delete(plan, title) }
    val edit = { model.edit(row) }
    val duplicate = { model.duplicate(row) }
    // A finished budget has nothing left to say on Home.
    val home = if (finished) null else SwipeAction(stringResource(R.string.show_on_home)) { model.showOnHome(plan, title) }
    SwipeRow(
        toLeft = swipeAction(swipes.left, delete, edit, duplicate, home),
        toRight = swipeAction(swipes.right, delete, edit, duplicate, home),
        modifier = modifier,
        shape = CARD,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .held(CARD)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.edit)) { model.edit(row) }
                .pane(Qashy.colors.card, CARD)
                .heightIn(min = room.row + 28.dp)
                .padding(horizontal = room.rowSide, vertical = room.rowPad + 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val fill = if (standing.left < 0) Qashy.colors.over else Qashy.colors.mark
            if (look == BudgetLook.Ring) SmallRing(standing.share, fill, room.logo + 10.dp)
            Column(Modifier.weight(1f)) {
                // Where the name won't fit beside the amount, the amount goes under it.
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.padding(end = 8.dp).alignByBaseline(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            title,
                            Modifier.weight(1f, fill = false).alignByBaseline(),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (tag != null) {
                            Text(
                                tag,
                                Modifier.alignByBaseline(),
                                color = Qashy.colors.muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        note,
                        Modifier.alignByBaseline(),
                        style = QashyText.number,
                        fontSize = 17.sp,
                        color = if (left < 0) Qashy.colors.over else Qashy.colors.ink,
                        maxLines = 1,
                    )
                }
                Text(detail, color = Qashy.colors.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (look != BudgetLook.Ring) Bar(standing, fill, striped = look == BudgetLook.Days)
            }
        }
    }
}

@Composable
private fun SmallRing(share: Float, fill: Color, size: Dp) {
    val track = Qashy.colors.track
    Canvas(Modifier.size(size)) {
        // Drawn on a grid of 44.
        val unit = this.size.width / 44f
        val box = Size(36 * unit, 36 * unit)
        val corner = Offset(4 * unit, 4 * unit)
        drawArc(track, 0f, 360f, false, corner, box, style = Stroke(7 * unit))
        val part = share.coerceIn(0f, 1f)
        if (part > 0f) drawArc(fill, -90f, part * 360, false, corner, box, style = Stroke(7 * unit, cap = StrokeCap.Round))
    }
}

/** How much is spent, along a line, with a mark where even spending would be. */
@Composable
private fun Bar(standing: Standing, fill: Color, striped: Boolean) {
    val track = Qashy.colors.well
    val ink = Qashy.colors.ink
    Canvas(Modifier.padding(top = 10.dp, bottom = 4.dp).fillMaxWidth().height(14.dp)) {
        val spent = size.width * standing.share.coerceIn(0f, 1f)
        fun draw(width: Float, color: Color) = if (striped) dashes(width, color) else pill(width, color)
        draw(size.width, track)
        if (spent > 0f) draw(spent, fill)
        standing.elapsed?.takeIf { it > 0f }?.let { elapsed ->
            val x = (size.width * elapsed).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
            drawLine(ink.copy(alpha = 0.65f), Offset(x, -3.dp.toPx()), Offset(x, size.height + 3.dp.toPx()), 2.dp.toPx())
        }
    }
}

private fun DrawScope.pill(width: Float, color: Color) {
    // Never narrower than its round ends.
    drawRoundRect(color, size = Size(maxOf(width, size.height), size.height), cornerRadius = CornerRadius(size.height / 2))
}

/** Blocks of 7 with gaps of 3, cut off at [width]. */
private fun DrawScope.dashes(width: Float, color: Color) {
    var x = 0f
    while (x < width) {
        drawRect(color, Offset(x, 0f), Size(minOf(7.dp.toPx(), width - x), size.height))
        x += 10.dp.toPx()
    }
}
