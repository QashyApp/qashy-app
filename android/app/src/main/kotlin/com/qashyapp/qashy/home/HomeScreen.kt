package com.qashyapp.qashy.home

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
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
import com.qashyapp.qashy.budget.beforeBudget
import com.qashyapp.qashy.budget.budgetInSentence
import com.qashyapp.qashy.budget.budgetTitle
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.HomeBlock
import com.qashyapp.qashy.data.HomeLayout
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.subs.DueCard
import com.qashyapp.qashy.subs.SubItem
import com.qashyapp.qashy.subs.SubsViewModel
import com.qashyapp.qashy.subs.title
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.LocalFloating
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.SwipeRow
import com.qashyapp.qashy.ui.fadedTop
import com.qashyapp.qashy.ui.largeText
import com.qashyapp.qashy.ui.regionWeekStart
import com.qashyapp.qashy.ui.rolling
import com.qashyapp.qashy.ui.shortDate
import com.qashyapp.qashy.ui.swipeAction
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
private val monthShort = DateTimeFormatter.ofPattern("LLL", Locale.ENGLISH)
private val monthShortAndYear = DateTimeFormatter.ofPattern("LLL yyyy", Locale.ENGLISH)
private val weekday = DateTimeFormatter.ofPattern("EEEE d", Locale.ENGLISH)

/** How many days of expenses are listed when a block sits under them. */
private const val DAYS_ABOVE = 2

/** A month's name, with its year when that is not this one. */
internal fun monthTitle(month: YearMonth, today: LocalDate): String =
    month.format(if (month.year == today.year) monthName else monthAndYear)

/** The page [month] lies on, counting back from [current], and never after it. */
internal fun monthPage(month: YearMonth, current: YearMonth): Int =
    ChronoUnit.MONTHS.between(month, current).toInt().coerceAtLeast(0)

/** The month [page] shows, counting back from [current]. */
internal fun pageMonth(page: Int, current: YearMonth): YearMonth =
    current.minusMonths(page.toLong())

/** The page to restore from a remembered month, or this month when none was kept. */
internal fun restoredPage(remembered: String?, current: YearMonth, back: Int): Int {
    val month = remembered?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: return 0
    return monthPage(month, current).coerceIn(0, back)
}

/** The month to remember for [page]: none for this month, so it follows a new one. */
internal fun rememberedMonth(page: Int, current: YearMonth): String? =
    if (page == 0) null else pageMonth(page, current).toString()

/** One month at a time: what is left, then the expenses by day. */
@Composable
fun HomeScreen(
    model: HomeViewModel,
    categories: CategoriesViewModel,
    budgets: BudgetViewModel,
    subs: SubsViewModel,
    look: BudgetLook,
    swipes: Swipes,
    layout: HomeLayout,
    onLayout: (HomeLayout) -> Unit,
    /** Opens a month's expenses, or one category's. */
    onSeeAll: (YearMonth, String?) -> Unit,
    onSearch: () -> Unit,
    addFirst: () -> Boolean,
) {
    LifecycleResumeEffect(model) {
        model.resume()
        onPauseOrDispose {}
    }
    LaunchedEffect(model) { if (addFirst()) model.add() }

    val today = model.today
    val current = YearMonth.from(today)
    val weekStart = remember { regionWeekStart() }
    val first by model.firstDay.collectAsStateWithLifecycle(null)
    val subscriptions by remember(subs, today) { subs.state(today) }.collectAsStateWithLifecycle(null)
    // Pages count back from this month, so a new older month never moves the one on screen.
    val back = first?.day
        ?.let { ChronoUnit.MONTHS.between(YearMonth.from(LocalDate.ofEpochDay(it)), current).toInt() }
        ?.coerceAtLeast(0) ?: 0
    val ready = first != null
    // The month looked at: null is this month, which follows a new one; a past one is kept by name.
    var remembered by rememberSaveable { mutableStateOf<String?>(null) }
    val pages = rememberUpdatedState(back + 1)
    val now = rememberUpdatedState(current)
    val pager = remember(ready) {
        PagerState(
            currentPage = restoredPage(remembered, current, back),
            pageCount = { pages.value },
        )
    }
    val scope = rememberCoroutineScope()

    val arranger = rememberArranger(onLayout)
    BackHandler(model.arranging) { model.arranging = false }

    LaunchedEffect(pager, ready) {
        if (!ready) return@LaunchedEffect
        snapshotFlow { pager.settledPage }.collect { page -> remembered = rememberedMonth(page, now.value) }
    }

    fun go(page: Int) {
        scope.launch { pager.animateScrollToPage(page.coerceIn(0, back)) }
    }

    LaunchedEffect(model, model.shown, back, current, pager, ready) {
        if (!ready) return@LaunchedEffect
        val month = model.shown ?: return@LaunchedEffect
        val page = monthPage(month, current)
        // An expense older than any before it: wait to hear that the pages go that far back.
        if (page > back) return@LaunchedEffect
        try {
            if (page != pager.currentPage) pager.animateScrollToPage(page)
        } finally {
            // Also when a finger stops it on the way, or it would go there on the next visit.
            if (model.shown == month) model.shown = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (first != null) {
            HorizontalPager(
                pager,
                Modifier.fillMaxSize().statusBarsPadding(),
                // The older month lies to the left, as on a timeline.
                reverseLayout = true,
                userScrollEnabled = !model.arranging,
                // A new month leaves a past one on screen, while this month moves on with it.
                key = { page -> if (page == 0) "current" else pageMonth(page, current).toString() },
            ) { page ->
                val month = pageMonth(page, current)
                MonthPage(
                    model,
                    month,
                    current,
                    today,
                    weekStart,
                    look,
                    swipes,
                    layout,
                    arranger,
                    // Charges waiting, and those to come, show under this month only.
                    due = if (page == 0) subscriptions?.due(today) else emptyList(),
                    upcoming = if (page == 0) subscriptions?.upcoming(today) else emptyList(),
                    subs = subs,
                    onSeeAll = { category -> onSeeAll(month, category) },
                    onSearch = onSearch,
                    onNewBudget = budgets::add,
                    onBudget = { plan, standing, onHome -> budgets.edit(BudgetRow(plan, standing, onHome)) },
                    older = if (page < back) ({ go(page + 1) }) else null,
                    newer = if (page > 0) ({ go(page - 1) }) else null,
                    thisMonth = if (page > 0) ({ go(0) }) else null,
                )
            }
        }
    }

    // It waits while an expense is typed, which can be asked for from the widget: that sheet would
    // open under this one.
    if (model.draft == null) BudgetEditor(budgets, categories)
}

@Composable
private fun MonthPage(
    model: HomeViewModel,
    month: YearMonth,
    current: YearMonth,
    today: LocalDate,
    weekStart: DayOfWeek,
    look: BudgetLook,
    swipes: Swipes,
    layout: HomeLayout,
    arranger: Arranger,
    /** Null until they are read, as [upcoming] is. */
    due: List<SubItem>?,
    upcoming: List<SubItem>?,
    subs: SubsViewModel,
    onSeeAll: (category: String?) -> Unit,
    onSearch: () -> Unit,
    onNewBudget: () -> Unit,
    onBudget: (Plan, Standing, onHome: Boolean) -> Unit,
    older: (() -> Unit)?,
    newer: (() -> Unit)?,
    thisMonth: (() -> Unit)?,
) {
    val state by remember(model, month, today) { model.month(month, today, weekStart) }.collectAsStateWithLifecycle(null)
    val past = month != current
    val name = monthTitle(month, today)

    // Nothing is drawn until it is all here, so that nothing slides into place and the list comes
    // back where it was left.
    val shown = state
    if (shown == null || due == null || upcoming == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    val list = rememberLazyListState()
    // The tiles are read from the top.
    LaunchedEffect(model, model.arranging) { if (model.arranging) list.requestScrollToItem(0) }
    LazyColumn(
        Modifier.fillMaxSize().fadedTop(list),
        list,
        contentPadding = PaddingValues(start = Qashy.room.side, end = Qashy.room.side, top = 8.dp, bottom = LocalFloating.current.listEnd),
    ) {
        item(key = "header") {
            // Short beside the way back to this month, where a long name would break in the middle.
            val title = if (past) month.format(if (month.year == today.year) monthShort else monthShortAndYear) else name
            val measurer = rememberTextMeasurer()
            val style = LocalTextStyle.current.merge(TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp))
            // The name shrinks to this and no further: with less room, the buttons go under it.
            val least = with(LocalDensity.current) { measurer.measure(title, style, maxLines = 1).size.width.toDp() }
            FlowRow(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    Modifier.weight(1f).widthIn(min = least).semantics {
                        heading()
                        contentDescription = name
                    },
                    color = Qashy.colors.muted,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = LocalTextStyle.current.fontSize),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (thisMonth != null && !model.arranging) {
                        Box(
                            Modifier
                                .height(44.dp)
                                .held(rounded(22.dp))
                                .clickable(role = Role.Button, onClick = thisMonth)
                                .pane(Qashy.colors.well, rounded(22.dp))
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(R.string.this_month), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    // On a past month the way back takes its place: both don't fit a narrow phone.
                    if (thisMonth == null) {
                        RoundButton(Icons.search, stringResource(R.string.search_expenses), onSearch.takeUnless { model.arranging })
                    }
                    RoundButton(
                        Icons.pencil,
                        stringResource(R.string.arrange_home),
                        onClick = { model.arranging = !model.arranging },
                        on = model.arranging,
                    )
                    RoundButton(Icons.back, stringResource(R.string.previous_month), older.takeUnless { model.arranging })
                    RoundButton(Icons.forward, stringResource(R.string.next_month), newer.takeUnless { model.arranging })
                }
            }
        }
        item(key = "figure") {
            Figure(shown.summary.spent, model.home, name, shown.unpriced)
        }

        if (model.arranging) {
            arrangeItems(arranger, layout, list) { model.arranging = false }
            return@LazyColumn
        }

        // A block with nothing to say is left out. Put away, the expenses still say where they went.
        val drawn = layout.order.filter { block ->
            block == HomeBlock.Expenses || block !in layout.hidden && when (block) {
                HomeBlock.Budget -> shown.summary.standing != null || !past
                HomeBlock.Due -> due.isNotEmpty()
                HomeBlock.Upcoming -> upcoming.isNotEmpty()
                HomeBlock.Categories -> shown.spending.isNotEmpty()
                HomeBlock.Budgets -> shown.budgets.isNotEmpty()
                HomeBlock.Expenses -> true
            }
        }
        drawn.forEachIndexed { index, block ->
            when (block) {
                HomeBlock.Budget -> item(key = "budget") {
                    val title = shown.plan?.let { budgetTitle(it, shown.categories).beforeBudget() }.orEmpty()
                    // The card is about the budget that is on Home.
                    val open = shown.plan?.let { plan -> shown.summary.standing?.let { { onBudget(plan, it, true) } } }
                    BudgetBlock(
                        shown.summary.standing,
                        title,
                        model.home,
                        today,
                        past,
                        look,
                        onNewBudget,
                        open,
                        // Under the figure it has more room than under another block.
                        Modifier.animateItem().padding(
                            top = if (index == 0) Qashy.room.between + 8.dp else Qashy.room.section,
                        ),
                    )
                }

                HomeBlock.Due -> {
                    item(key = "due") { Heading(stringResource(R.string.due_now), Modifier.animateItem()) }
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
                            onEdit = { subs.edit(item.sub) },
                            Modifier.animateItem(),
                        )
                    }
                }

                HomeBlock.Upcoming -> {
                    item(key = "upcoming") { Heading(stringResource(R.string.coming_up), Modifier.animateItem()) }
                    items(upcoming, key = { "upcoming ${it.sub.id}" }) { item ->
                        UpcomingRow(
                            item,
                            shown.categories.firstOrNull { it.id == item.sub.categoryId },
                            today,
                            model.home,
                            { subs.edit(item.sub) },
                            Modifier.animateItem(),
                        )
                    }
                }

                HomeBlock.Categories -> item(key = "categories") {
                    Column(Modifier.animateItem()) {
                        Heading(stringResource(R.string.by_category))
                        CategoryCard(shown.spending, model.home, onSeeAll)
                    }
                }

                HomeBlock.Budgets -> item(key = "budgets") {
                    Column(Modifier.animateItem()) {
                        Heading(stringResource(R.string.all_budgets))
                        BudgetTiles(shown.budgets, shown.categories, model.home) { plan, standing ->
                            onBudget(plan, standing, plan.budget.id == shown.plan?.budget?.id)
                        }
                    }
                }

                HomeBlock.Expenses -> {
                    val away = block in layout.hidden
                    // With something under them, only the last few days are listed, so that it stays in reach.
                    val days = when {
                        away -> emptyList()
                        index < drawn.lastIndex -> shown.days.take(DAYS_ABOVE)
                        else -> shown.days
                    }
                    if (!away && shown.days.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                if (past) stringResource(R.string.empty_past, name) else stringResource(R.string.empty_now),
                                // Narrow enough that the add button never lies over it.
                                Modifier.animateItem().fillMaxWidth().padding(top = 32.dp, start = 68.dp, end = 68.dp),
                                color = Qashy.colors.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    dayItems(model, days, shown.categories, today, swipes)
                    if (days.size < shown.days.size) {
                        item(key = "all") {
                            SeeAllRow({ onSeeAll(null) }, Modifier.animateItem().padding(top = if (away) Qashy.room.section else 0.dp))
                        }
                    }
                }
            }
        }
    }
}

/** The expenses, under the day each was on. A list that spans [months] names the month with the day. */
internal fun LazyListScope.dayItems(
    model: HomeViewModel,
    days: List<Pair<LocalDate, List<Expense>>>,
    categories: List<Category>,
    today: LocalDate,
    swipes: Swipes,
    months: Boolean = false,
) {
    days.forEach { (day, expenses) ->
        item(key = "day${day.toEpochDay()}") {
            Heading(
                when (day) {
                    today -> stringResource(R.string.today)
                    today.minusDays(1) -> stringResource(R.string.yesterday)
                    else -> if (months) shortDate(day, today) else day.format(weekday)
                },
                Modifier.animateItem(),
            )
        }
        items(expenses, key = { it.id }) { expense ->
            val category = categories.firstOrNull { it.id == expense.categoryId }
            ExpenseRow(model, expense, category, swipes, Modifier.animateItem())
        }
    }
}

/** A round button in a header. [on] fills it, for one that stays pressed. */
@Composable
internal fun RoundButton(icon: ImageVector, label: String, onClick: (() -> Unit)?, on: Boolean? = null) {
    val press = if (on == null) {
        Modifier.clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
    } else {
        Modifier.toggleable(on, role = Role.Switch) { onClick?.invoke() }
    }
    Box(
        Modifier
            .size(44.dp)
            .alpha(if (onClick != null) 1f else 0.35f)
            .held(rounded(22.dp))
            .then(press)
            .pane(if (on == true) Qashy.colors.accent else Qashy.colors.well, rounded(22.dp), filled = on == true),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            Modifier.size(20.dp),
            tint = if (on == true) Qashy.colors.onAccent else LocalContentColor.current,
        )
    }
}

/** What the month spent, budget or none. It heads the month whatever else moves. */
@Composable
private fun Figure(spent: Long, home: String, month: String, unpriced: Int) {
    // Only a change to the same month's figure is counted through: another month's simply shows.
    val shown = key(month) { rolling(spent) }
    Column(Modifier.fillMaxWidth()) {
        // The word goes under a figure that leaves it no room. Read as one: "₪1,200 spent".
        FlowRow(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val size = if (formatRounded(spent, home).length > 8) Qashy.room.longFigure else Qashy.room.figure
            Text(formatRounded(shown, home), Modifier.alignByBaseline(), style = QashyText.number, fontSize = size, lineHeight = size * 1.1f)
            Text(
                stringResource(R.string.hero_spent),
                Modifier.alignByBaseline(),
                style = QashyText.number,
                fontSize = 24.sp,
                color = Qashy.colors.muted,
            )
        }
        Text(stringResource(R.string.spent_in, month), Modifier.padding(top = 4.dp), color = Qashy.colors.muted)
        if (unpriced > 0) Text(pluralStringResource(R.plurals.not_counted, unpriced, unpriced), color = Qashy.colors.muted)
    }
}

/** The budget drawn the chosen way, or the way to make one. */
@Composable
private fun BudgetBlock(
    standing: Standing?,
    title: String,
    home: String,
    today: LocalDate,
    past: Boolean,
    look: BudgetLook,
    onNewBudget: () -> Unit,
    onOpen: (() -> Unit)?,
    modifier: Modifier,
) {
    if (standing != null) {
        val name = stringResource(R.string.budget_named, title)
        val words = verdict(standing, title, home, today, past)
        val spoken = "$name. ${words.spoken}"
        val edit = stringResource(R.string.edit)
        Box(
            modifier.then(
                if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = edit, onClick = onOpen),
            ),
        ) {
            when (look) {
                BudgetLook.Ring -> RingCard(standing, name, words.note, spoken)
                BudgetLook.Tank -> TankCard(standing, words.line, spoken)
                BudgetLook.Days -> DaysCard(standing, today, past, words.line, spoken)
            }
        }
    } else if (!past) {
        Column(
            modifier
                .fillMaxWidth()
                .pane(Qashy.colors.well, rounded(32.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.no_budget), fontWeight = FontWeight.SemiBold)
            PrimaryButton(stringResource(R.string.new_budget), onClick = onNewBudget)
        }
    }
}

/** What is written on the budget's card, and the same as a screen reader should hear it. */
private class Words(val line: String, val note: String, val spoken: String)

/** How the budget stands: what it has left of its amount, or how far past it. [title] names it in a sentence. */
@Composable
private fun verdict(standing: Standing, title: String, home: String, today: LocalDate, past: Boolean): Words {
    val limit = formatRounded(standing.limit.coerceAtLeast(0), home)
    val margin = formatRounded(abs(standing.left), home)
    val usedUp = !past && standing.gone != 0 && standing.limit <= 0
    val note = when {
        past -> stringResource(if (standing.left >= 0) R.string.finished_under else R.string.finished_over, margin)
        standing.gone == 0 -> stringResource(R.string.starts, shortDate(standing.period.first, today))
        usedUp && standing.left < 0 -> stringResource(R.string.used_up_over, title, margin)
        usedUp -> stringResource(R.string.used_up, title)
        else -> {
            val left = stringResource(if (standing.left < 0) R.string.card_over else R.string.card_left, margin, limit)
            when (standing.kind) {
                BudgetKind.Week -> stringResource(R.string.card_this_week, left)
                BudgetKind.Custom -> stringResource(R.string.card_until, left, shortDate(standing.period.last, today))
                else -> left
            }
        }
    }
    // An amount that isn't the budget's own says why.
    val carried = when {
        past || standing.limit <= 0 || standing.carried == 0L -> null
        standing.carried > 0 -> stringResource(R.string.with_carried, formatRounded(standing.carried, home))
        else -> stringResource(R.string.without_overspent, formatRounded(-standing.carried, home))
    }
    val full = if (carried == null) note else "${note.removeSuffix(".")}. $carried"
    val line = if (usedUp) full else stringResource(R.string.card_line, stringResource(R.string.budget_named, title), full)
    val spent = stringResource(R.string.spent_of, formatRounded(standing.spent, home), limit)
    return Words(line, full, "$spent ${full.removeSuffix(".")}.")
}

@Composable
private fun ExpenseRow(model: HomeViewModel, expense: Expense, category: Category?, swipes: Swipes, modifier: Modifier) {
    val home = model.home
    val title = expense.name.ifEmpty { category?.name.orEmpty() }
    val foreign = expense.currency != home
    val original = if (foreign) formatMoney(expense.originalMinor, expense.currency) else null
    // Without any rate yet there is no home figure, so the one paid shows.
    val waiting = expense.ratePending && expense.amountMinor == 0L
    val detail = listOfNotNull(
        category?.takeIf { expense.name.isNotEmpty() && it.id != UNCATEGORIZED }?.name,
        original?.takeIf { !waiting },
        stringResource(R.string.waiting_rate).takeIf { expense.ratePending },
    ).joinToString(", ")

    val room = Qashy.room
    val delete = { model.delete(expense, title) }
    val edit = { model.edit(expense) }
    val duplicate = { model.duplicate(expense, category?.name.orEmpty()) }
    SwipeRow(
        toLeft = swipeAction(swipes.left, delete, edit, duplicate),
        toRight = swipeAction(swipes.right, delete, edit, duplicate),
        modifier = modifier.padding(bottom = room.gap),
    ) {
        ExpenseCard(
            expense.logo ?: category?.logo,
            title,
            detail,
            if (waiting) original.orEmpty() else formatMoney(expense.amountMinor, home),
            Modifier
                .held(rounded(22.dp))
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
            .pane(Qashy.colors.card, rounded(22.dp))
            .heightIn(min = room.row)
            .padding(horizontal = room.rowSide, vertical = room.rowPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LogoTile(logo, title, room.logo, radius = 15.dp)
        val figure = @Composable { Text(amount, style = QashyText.number, fontSize = 18.sp, maxLines = 1) }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) {
                Text(detail, color = Qashy.colors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (largeText()) figure()
        }
        if (!largeText()) figure()
    }
}
