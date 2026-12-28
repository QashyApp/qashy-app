package com.qashyapp.qashy.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.BudgetEditor
import com.qashyapp.qashy.budget.BudgetKind
import com.qashyapp.qashy.budget.BudgetRow
import com.qashyapp.qashy.budget.BudgetViewModel
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.budget.budgetTitle
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.category.CategorySheet
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.expense.ExpenseSheet
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.subs.DueCard
import com.qashyapp.qashy.subs.SubItem
import com.qashyapp.qashy.subs.SubsViewModel
import com.qashyapp.qashy.subs.title
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.AddButton
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.NoticeBar
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.SwipeAction
import com.qashyapp.qashy.ui.SwipeRow
import com.qashyapp.qashy.ui.fadedEdges
import com.qashyapp.qashy.ui.regionWeekStart
import com.qashyapp.qashy.ui.rolling
import com.qashyapp.qashy.ui.shortDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch

private val monthName = DateTimeFormatter.ofPattern("LLLL", Locale.ENGLISH)
private val monthAndYear = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ENGLISH)
private val weekday = DateTimeFormatter.ofPattern("EEEE d", Locale.ENGLISH)

/** One month at a time: what is left, then the expenses by day. */
@Composable
fun HomeScreen(
    model: HomeViewModel,
    categories: CategoriesViewModel,
    rates: Rates,
    budgets: BudgetViewModel,
    subs: SubsViewModel,
    look: BudgetLook,
    addFirst: () -> Boolean,
) {
    LifecycleResumeEffect(Unit) {
        model.resume()
        onPauseOrDispose {}
    }
    LaunchedEffect(Unit) { if (addFirst()) model.add() }

    val today = model.today
    val current = YearMonth.from(today)
    val weekStart = remember { regionWeekStart() }
    val first by model.firstDay.collectAsStateWithLifecycle(null)
    val all by model.categories.collectAsStateWithLifecycle(emptyList())
    val subscriptions by remember(today) { subs.state(today) }.collectAsStateWithLifecycle(null)
    // Pages count back from this month, so a new older month never moves the one on screen.
    val back = first?.day
        ?.let { ChronoUnit.MONTHS.between(YearMonth.from(LocalDate.ofEpochDay(it)), current).toInt() }
        ?.coerceAtLeast(0) ?: 0
    val pager = rememberPagerState { back + 1 }
    val scope = rememberCoroutineScope()

    fun go(page: Int) {
        scope.launch { pager.animateScrollToPage(page.coerceIn(0, back)) }
    }

    LaunchedEffect(model.shown, back) {
        val month = model.shown ?: return@LaunchedEffect
        val page = ChronoUnit.MONTHS.between(month, current).toInt().coerceAtLeast(0)
        // An expense older than any before it: wait to hear that the pages go that far back.
        if (page > back) return@LaunchedEffect
        if (page != pager.currentPage) pager.animateScrollToPage(page)
        model.shown = null
    }

    Box(Modifier.fillMaxSize()) {
        if (first != null) {
            HorizontalPager(
                pager,
                Modifier.fillMaxSize().statusBarsPadding(),
                // The older month lies to the left, as on a timeline.
                reverseLayout = true,
            ) { page ->
                val month = current.minusMonths(page.toLong())
                MonthPage(
                    model,
                    month,
                    current,
                    today,
                    weekStart,
                    look,
                    // Charges waiting show under this month only.
                    due = if (page == 0) subscriptions?.due(today) else emptyList(),
                    subs = subs,
                    onNewBudget = budgets::add,
                    // The card is about the budget that is on Home.
                    onBudget = { plan, standing -> budgets.edit(BudgetRow(plan, standing, onHome = true)) },
                    older = if (page < back) ({ go(page + 1) }) else null,
                    newer = if (page > 0) ({ go(page - 1) }) else null,
                    thisMonth = if (page > 0) ({ go(0) }) else null,
                )
            }
        }
        NoticeBar(
            model.notices,
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 100.dp, bottom = 24.dp),
        )

        AddButton(stringResource(R.string.add_expense), model::add, Modifier.align(Alignment.BottomEnd))
    }

    BudgetEditor(budgets, categories)

    model.draft?.let { draft ->
        var making by rememberSaveable { mutableStateOf(false) }
        // A sheet that comes back after a failed save is a new one, ready to be tapped.
        key(draft.failures) {
            ExpenseSheet(
                draft,
                all,
                today,
                rates,
                onNewCategory = { making = true },
                onSave = { model.save(draft, it) },
                onDismiss = model::close,
            )
        }
        if (making) {
            CategorySheet(
                category = null,
                others = all,
                expenses = 0,
                onSave = { name, logo, picture ->
                    val before = draft.category
                    draft.category = categories.save(null, name, logo, picture) {
                        draft.category = before
                        draft.failures++
                    }
                    making = false
                },
                onDelete = {},
                onDismiss = { making = false },
            )
        }
    }
}

@Composable
private fun MonthPage(
    model: HomeViewModel,
    month: YearMonth,
    current: YearMonth,
    today: LocalDate,
    weekStart: DayOfWeek,
    look: BudgetLook,
    /** Null until they are read. */
    due: List<SubItem>?,
    subs: SubsViewModel,
    onNewBudget: () -> Unit,
    onBudget: (Plan, Standing) -> Unit,
    older: (() -> Unit)?,
    newer: (() -> Unit)?,
    thisMonth: (() -> Unit)?,
) {
    val state by remember(month, today) { model.month(month, today, weekStart) }.collectAsStateWithLifecycle(null)
    val past = month != current
    val name = month.format(if (month.year == today.year) monthName else monthAndYear)

    // Nothing is drawn until it is all here, so that nothing slides into place and the list comes
    // back where it was left.
    val shown = state
    if (shown == null || due == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    val list = rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxSize().fadedEdges(list, Qashy.colors.background, bottom = false),
        list,
        contentPadding = PaddingValues(start = Qashy.room.side, end = Qashy.room.side, top = 8.dp, bottom = 104.dp),
    ) {
        item(key = "header") {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    name,
                    Modifier.weight(1f).semantics { heading() },
                    color = Qashy.colors.muted,
                    fontWeight = FontWeight.SemiBold,
                )
                if (thisMonth != null) {
                    Box(
                        Modifier
                            .height(44.dp)
                            .clip(rounded(22.dp))
                            .clickable(role = Role.Button, onClick = thisMonth)
                            .background(Qashy.colors.well, rounded(22.dp))
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.this_month), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                RoundButton(Icons.back, stringResource(R.string.previous_month), older)
                RoundButton(Icons.forward, stringResource(R.string.next_month), newer)
            }
        }
        item(key = "summary") {
            val title = shown.plan?.let { budgetTitle(it, shown.categories) }.orEmpty()
            val open = shown.plan?.let { plan -> shown.summary.standing?.let { { onBudget(plan, it) } } }
            Summary(shown.summary, title, model.home, name, today, past, look, onNewBudget, open)
        }

        if (due.isNotEmpty()) {
            item(key = "due") {
                Text(
                    stringResource(R.string.due_now),
                    Modifier.padding(start = 4.dp, top = Qashy.room.section, bottom = Qashy.room.gap).semantics { heading() },
                    color = Qashy.colors.muted,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
            }
            items(due, key = { "due ${it.sub.id} ${it.sub.settled}" }) { item ->
                val category = shown.categories.firstOrNull { it.id == item.sub.categoryId }
                val title = item.title(category)
                DueCard(
                    item,
                    category,
                    today,
                    model.home,
                    onPaid = { subs.pay(item.sub, title, into = model.notices) },
                    onSkip = { subs.skip(item.sub, title, into = model.notices) },
                    Modifier.animateItem(),
                )
            }
        }

        if (shown.days.isEmpty()) {
            item(key = "empty") {
                Text(
                    if (past) stringResource(R.string.empty_past, name) else stringResource(R.string.empty_now),
                    // Narrow enough that the add button never lies over it.
                    Modifier.fillMaxWidth().padding(top = 32.dp, start = 68.dp, end = 68.dp),
                    color = Qashy.colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
        shown.days.forEach { (day, expenses) ->
            item(key = "day${day.toEpochDay()}") {
                Text(
                    when (day) {
                        today -> stringResource(R.string.today)
                        today.minusDays(1) -> stringResource(R.string.yesterday)
                        else -> day.format(weekday)
                    },
                    Modifier
                        .animateItem()
                        .padding(start = 4.dp, end = 4.dp, top = Qashy.room.section, bottom = Qashy.room.gap)
                        .semantics { heading() },
                    color = Qashy.colors.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(expenses, key = { it.id }) { expense ->
                val category = shown.categories.firstOrNull { it.id == expense.categoryId }
                ExpenseRow(model, expense, category, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, onClick: (() -> Unit)?) {
    Box(
        Modifier
            .size(44.dp)
            .alpha(if (onClick != null) 1f else 0.35f)
            .clip(rounded(22.dp))
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
            .background(Qashy.colors.well, rounded(22.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, Modifier.size(20.dp))
    }
}

/** The big figure, the line that explains it, and the budget drawn the chosen way. */
@Composable
private fun Summary(
    summary: MonthSummary,
    title: String,
    home: String,
    month: String,
    today: LocalDate,
    past: Boolean,
    look: BudgetLook,
    onNewBudget: () -> Unit,
    onOpen: (() -> Unit)?,
) {
    val standing = summary.standing
    val left = standing?.takeIf { !past }?.left
    val amount = left ?: summary.spent
    // Only a change to the same figure is counted through: another month's simply shows.
    val shown = key(month, title, left == null) { rolling(amount) }
    val figure = formatRounded(abs(shown), home)
    Column(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val size = if (formatRounded(abs(amount), home).length > 8) Qashy.room.longFigure else Qashy.room.figure
            Text(figure, Modifier.alignByBaseline(), style = QashyText.number, fontSize = size, lineHeight = size * 1.1f)
            Text(
                stringResource(
                    when {
                        left == null -> R.string.hero_spent
                        shown < 0 -> R.string.hero_over
                        else -> R.string.hero_left
                    },
                ),
                Modifier.alignByBaseline(),
                style = QashyText.number,
                fontSize = 24.sp,
                color = Qashy.colors.muted,
            )
        }
        Text(explain(standing, title, home, month, today, past), Modifier.padding(top = 4.dp), color = Qashy.colors.muted)

        Spacer(Modifier.height(Qashy.room.between + 8.dp))
        if (standing != null) {
            val name = stringResource(R.string.budget_named, title)
            val words = verdict(standing, home, today, past)
            val spoken = "$name. ${words.spoken}"
            val edit = stringResource(R.string.edit)
            Box(
                Modifier.then(
                    if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = edit, onClick = onOpen),
                ),
            ) {
                when (look) {
                    BudgetLook.Ring -> RingCard(standing, name, words.note, spoken)
                    BudgetLook.Tank -> TankCard(standing, past, words.line, spoken)
                    BudgetLook.Days -> DaysCard(standing, today, past, words.line, spoken)
                }
            }
        } else if (!past) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Qashy.colors.well, rounded(32.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.no_budget), fontWeight = FontWeight.SemiBold)
                PrimaryButton(stringResource(R.string.new_budget), onClick = onNewBudget)
            }
        }
    }
}

@Composable
private fun explain(standing: Standing?, title: String, home: String, month: String, today: LocalDate, past: Boolean): String {
    if (standing == null) return stringResource(R.string.spent_in, month)
    val limit = formatRounded(standing.limit, home)
    if (past) {
        val margin = formatRounded(abs(standing.left), home)
        val ended = if (standing.left >= 0) R.string.ended_under else R.string.ended_over
        return stringResource(ended, margin, limit, title)
    }
    val of = when {
        standing.limit <= 0 -> stringResource(R.string.used_up, title)
        standing.kind == BudgetKind.Week -> stringResource(R.string.of_weekly, limit, title)
        standing.kind == BudgetKind.Month -> stringResource(R.string.of_monthly, limit, title)
        else -> stringResource(
            R.string.of_custom,
            limit,
            title,
            shortDate(standing.period.first, today),
            shortDate(standing.period.last, today),
        )
    }
    val carried = when {
        standing.limit <= 0 || standing.carried == 0L -> null
        standing.carried > 0 -> stringResource(R.string.with_carried, formatRounded(standing.carried, home))
        else -> stringResource(R.string.without_overspent, formatRounded(-standing.carried, home))
    }
    val days = standing.daysLeft ?: 0
    val perDay = formatRounded(standing.perDay, home)
    val tail = when {
        standing.left < 0 && days == 0 -> stringResource(R.string.over_today)
        standing.left < 0 -> pluralStringResource(R.plurals.over_with_days, days, days)
        standing.gone == 0 -> stringResource(R.string.not_started)
        days > 1 -> stringResource(R.string.a_day, perDay, days)
        days == 1 -> stringResource(R.string.last_day, perDay)
        else -> stringResource(R.string.this_is_last_day)
    }
    return listOfNotNull(of, carried, tail).joinToString(" ")
}

/** What is written on the budget's card, and the same as a screen reader should hear it. */
private class Words(val line: String, val note: String, val spoken: String)

@Composable
private fun verdict(standing: Standing, home: String, today: LocalDate, past: Boolean): Words {
    val spent = stringResource(
        R.string.spent_of,
        formatRounded(standing.spent, home),
        formatRounded(standing.limit, home),
    )
    if (past) {
        val margin = formatRounded(abs(standing.left), home)
        val line = stringResource(if (standing.left >= 0) R.string.finished_under else R.string.finished_over, margin)
        return Words(line, line, "$spent $line")
    }
    val line = if (standing.gone == 0) {
        stringResource(R.string.starts, shortDate(standing.period.first, today))
    } else {
        stringResource(
            if (standing.ahead >= 0) R.string.under_pace else R.string.over_pace,
            formatRounded(abs(standing.ahead), home),
        )
    }
    return Words(line, stringResource(R.string.pace_note, line), "$spent $line.")
}

@Composable
private fun ExpenseRow(model: HomeViewModel, expense: Expense, category: Category?, modifier: Modifier) {
    val home = model.home
    val title = expense.name.ifEmpty { category?.name.orEmpty() }
    val foreign = expense.currency != home
    val original = if (foreign) formatMoney(expense.originalMinor, expense.currency) else null
    // Without any rate yet there is no home figure, so the one paid shows.
    val waiting = expense.ratePending && expense.amountMinor == 0L
    val detail = listOfNotNull(
        category?.name?.takeIf { expense.name.isNotEmpty() },
        original?.takeIf { !waiting },
        stringResource(R.string.waiting_rate).takeIf { expense.ratePending },
    ).joinToString(", ")

    val room = Qashy.room
    SwipeRow(
        toLeft = SwipeAction(stringResource(R.string.delete), destructive = true) { model.delete(expense, title) },
        toRight = SwipeAction(stringResource(R.string.edit)) { model.edit(expense) },
        modifier = modifier.padding(bottom = room.gap),
    ) {
        ExpenseCard(
            expense.logo ?: category?.logo,
            title,
            detail,
            if (waiting) original.orEmpty() else formatMoney(expense.amountMinor, home),
            Modifier
                .clip(rounded(22.dp))
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.edit)) { model.edit(expense) },
        )
    }
}

/** An expense on its card. [modifier] comes ahead of what is drawn, so that a press dips the whole card. */
@Composable
internal fun ExpenseCard(logo: String?, title: String, detail: String, amount: String, modifier: Modifier = Modifier) {
    val room = Qashy.room
    Row(
        modifier
            .fillMaxWidth()
            .background(Qashy.colors.card, rounded(22.dp))
            .heightIn(min = room.row)
            .padding(horizontal = room.rowSide, vertical = room.rowPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LogoTile(logo, title, room.logo, radius = 15.dp)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) {
                Text(detail, color = Qashy.colors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(amount, style = QashyText.number, fontSize = 18.sp, maxLines = 1)
    }
}
