package com.qashyapp.qashy.home

import com.qashyapp.qashy.theme.held
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.budget.budgetTitle
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.subs.SubItem
import com.qashyapp.qashy.subs.amount
import com.qashyapp.qashy.subs.daysUntil
import com.qashyapp.qashy.subs.due
import com.qashyapp.qashy.subs.title
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.largeText
import com.qashyapp.qashy.ui.shortDate
import java.time.LocalDate
import kotlin.math.abs

/** The small heading over a block. */
@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(start = 4.dp, end = 4.dp, top = Qashy.room.section, bottom = Qashy.room.gap).semantics { heading() },
        color = Qashy.colors.muted,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** A charge to come: what, when and how much. */
@Composable
internal fun UpcomingRow(
    item: SubItem,
    category: Category?,
    today: LocalDate,
    home: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val due = item.sub.due
    val days = daysUntil(today, due)
    val detail = when {
        days == 1 -> stringResource(R.string.tomorrow)
        days <= 14 -> pluralStringResource(R.plurals.in_days, days, days)
        else -> shortDate(due, today)
    }
    ExpenseCard(
        item.sub.logo ?: category?.logo,
        item.title(category),
        detail,
        item.amount(home),
        modifier
            .padding(bottom = Qashy.room.gap)
            .held(rounded(22.dp))
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.edit), onClick = onClick),
    )
}

/** The categories that took the most this month, each against the largest. A tap lists its expenses. */
@Composable
internal fun CategoryCard(spending: List<Pair<Category, Long>>, home: String, onCategory: (String) -> Unit) {
    val amounts = spending.map { formatRounded(it.second, home) }
    val largest = spending.first().second.toFloat()
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontSize = 13.sp)
    val bold = style.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    // One width for all the names and one for all the amounts, so that the bars line up.
    val names = remember(spending, style, density) {
        with(density) { spending.maxOf { measurer.measure(it.first.name, style, maxLines = 1).size.width }.toDp() }
    }
    val figures = remember(amounts, bold, density) {
        with(density) { amounts.maxOf { measurer.measure(it, bold, maxLines = 1).size.width }.toDp() }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .pane(Qashy.colors.card, rounded(24.dp))
            // Each row takes half the space between two, so that all of it can be tapped.
            .padding(horizontal = Qashy.room.rowSide + 2.dp, vertical = Qashy.room.inside - 2.dp - Qashy.room.gap / 2),
    ) {
        val open = stringResource(R.string.see_expenses)
        spending.forEachIndexed { index, (category, amount) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = open) { onCategory(category.id) }
                    .padding(vertical = Qashy.room.gap / 2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(category.name, Modifier.width(minOf(names, 112.dp * density.fontScale.coerceAtMost(1.3f))), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .fillMaxWidth((amount / largest).coerceAtLeast(0.04f))
                            .height(8.dp)
                            .background(Qashy.colors.mark, rounded(4.dp)),
                    )
                }
                Box(Modifier.width(figures), contentAlignment = Alignment.CenterEnd) {
                    Text(amounts[index], style = bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Every running budget as a small ring and what is left of it, two to a row. A tap edits it. */
@Composable
internal fun BudgetTiles(
    budgets: List<Pair<Plan, Standing>>,
    categories: List<Category>,
    home: String,
    onOpen: (Plan, Standing) -> Unit,
) {
    // Large text needs the whole width.
    val across = if (largeText()) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(Qashy.room.gap)) {
        budgets.chunked(across).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Qashy.room.gap)) {
                row.forEach { (plan, standing) ->
                    BudgetTile(standing, budgetTitle(plan, categories), home, Modifier.weight(1f)) { onOpen(plan, standing) }
                }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BudgetTile(standing: Standing, title: String, home: String, modifier: Modifier, onClick: () -> Unit) {
    val left = standing.left
    val margin = formatRounded(abs(left), home)
    val word = stringResource(if (left >= 0) R.string.tile_left else R.string.tile_over)
    val track = Qashy.colors.track
    val fill = if (left < 0) Qashy.colors.over else Qashy.colors.mark
    val edit = stringResource(R.string.edit)
    val shape = rounded(22.dp)
    Row(
        modifier
            .held(shape)
            .clickable(role = Role.Button, onClickLabel = edit, onClick = onClick)
            .pane(Qashy.colors.card, shape)
            .heightIn(min = Qashy.room.row)
            .padding(14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(Modifier.size(38.dp)) {
            // The ring on Home's card, on the same grid of 200.
            val unit = size.width / 200f
            val inset = 16 * unit
            val box = Size(size.width - 2 * inset, size.height - 2 * inset)
            val corner = Offset(inset, inset)
            drawArc(track, 0f, 360f, false, corner, box, style = Stroke(28 * unit))
            val share = standing.share.coerceIn(0f, 1f)
            if (share > 0f) drawArc(fill, -90f, share * 360, false, corner, box, style = Stroke(28 * unit, cap = StrokeCap.Round))
        }
        Column(Modifier.weight(1f)) {
            Text(margin, style = QashyText.number, fontSize = 17.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            // A long name gives way, and the word that says which way the figure goes stays.
            Row {
                Text(title, Modifier.weight(1f, fill = false), color = Qashy.colors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(word, color = Qashy.colors.muted, fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Stands where the expenses would be while they are put away, and opens them. */
@Composable
internal fun SeeAllRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = rounded(22.dp)
    Row(
        modifier
            .fillMaxWidth()
            .held(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .pane(Qashy.colors.card, shape)
            .heightIn(min = Qashy.room.row - 12.dp)
            .padding(horizontal = Qashy.room.rowSide + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.see_all_expenses), Modifier.weight(1f), fontWeight = FontWeight.Bold)
        Icon(Icons.forward, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.muted)
    }
}
