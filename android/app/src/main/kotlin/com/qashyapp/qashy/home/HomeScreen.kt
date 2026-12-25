package com.qashyapp.qashy.home

import android.icu.util.Calendar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.category.CategorySheet
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.expense.ExpenseSheet
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.Icons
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

/** The first day of the week where the phone is. */
private fun regionWeekStart(): DayOfWeek {
    // Calendar counts from Sunday as 1.
    val first = Calendar.getInstance(Locale.getDefault()).firstDayOfWeek
    return DayOfWeek.SUNDAY.plus((first - 1).toLong())
}

/** One month at a time: what is left, then the expenses by day. */
@Composable
fun HomeScreen(model: HomeViewModel, categories: CategoriesViewModel, rates: Rates, addFirst: () -> Boolean) {
    LifecycleResumeEffect(Unit) {
        model.resume()
        onPauseOrDispose {}
    }
    LaunchedEffect(Unit) { if (addFirst()) model.add() }

    val today = model.today
    val current = YearMonth.from(today)
    val weekStart = remember { regionWeekStart() }
    val firstDay by model.firstDay.collectAsStateWithLifecycle(null)
    val all by model.categories.collectAsStateWithLifecycle(emptyList())
    // Pages count back from this month, so a new older month never moves the one on screen.
    val back = firstDay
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
                older = if (page < back) ({ go(page + 1) }) else null,
                newer = if (page > 0) ({ go(page - 1) }) else null,
                thisMonth = if (page > 0) ({ go(0) }) else null,
            )
        }

        val notice = model.notice
        AnimatedVisibility(
            visible = notice != null,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 100.dp, bottom = 24.dp),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            // The last one stays while it slides away.
            var last by remember { mutableStateOf(notice) }
            if (notice != null) last = notice
            last?.let { Toast(it, model.home, onUndo = model::undo) }
        }

        val add = stringResource(R.string.add_expense)
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 18.dp)
                .size(68.dp)
                .shadow(10.dp, RoundedCornerShape(24.dp))
                .clickable(role = Role.Button, onClick = model::add)
                .background(Qashy.colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.plus, contentDescription = add, Modifier.size(30.dp), tint = Qashy.colors.onAccent)
        }
    }

    model.draft?.let { draft ->
        var making by rememberSaveable { mutableStateOf(false) }
        ExpenseSheet(
            draft,
            all,
            today,
            rates,
            onNewCategory = { making = true },
            onSave = { model.save(draft, it) },
            onDismiss = model::close,
        )
        if (making) {
            CategorySheet(
                category = null,
                others = all,
                expenses = 0,
                onSave = { name, logo, picture ->
                    draft.category = categories.save(null, name, logo, picture)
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
    older: (() -> Unit)?,
    newer: (() -> Unit)?,
    thisMonth: (() -> Unit)?,
) {
    val state by remember(month, today) { model.month(month, today, weekStart) }.collectAsStateWithLifecycle(null)
    val past = month != current
    val name = month.format(if (month.year == today.year) monthName else monthAndYear)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 104.dp),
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
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = thisMonth)
                            .background(Qashy.colors.well)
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
        val shown = state ?: return@LazyColumn
        item(key = "summary") { Summary(shown.summary, model.home, name, past) }

        if (shown.days.isEmpty()) {
            item(key = "empty") {
                Text(
                    if (past) stringResource(R.string.empty_past, name) else stringResource(R.string.empty_now),
                    Modifier.fillMaxWidth().padding(top = 32.dp, start = 24.dp, end = 24.dp),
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
                        .padding(start = 4.dp, end = 4.dp, top = 22.dp, bottom = 8.dp)
                        .semantics { heading() },
                    color = Qashy.colors.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(expenses, key = { it.id }) { expense ->
                ExpenseRow(model, expense, shown.categories[expense.categoryId], Modifier.animateItem())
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
            .clip(CircleShape)
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
            .background(Qashy.colors.well),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, Modifier.size(20.dp))
    }
}

/** The big figure, the line that explains it, and the budget's ring. */
@Composable
private fun Summary(summary: MonthSummary, home: String, month: String, past: Boolean) {
    val standing = summary.standing
    val left = standing?.takeIf { !past }?.left
    val figure = formatRounded(abs(left ?: summary.spent), home)
    Column(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val size = if (figure.length > 8) 46.sp else 62.sp
            Text(figure, Modifier.alignByBaseline(), style = QashyText.number, fontSize = size, lineHeight = size * 1.1f)
            Text(
                stringResource(
                    when {
                        left == null -> R.string.hero_spent
                        left < 0 -> R.string.hero_over
                        else -> R.string.hero_left
                    },
                ),
                Modifier.alignByBaseline(),
                style = QashyText.number,
                fontSize = 24.sp,
                color = Qashy.colors.muted,
            )
        }
        Text(explain(standing, home, month, past), Modifier.padding(top = 4.dp), color = Qashy.colors.muted)

        Spacer(Modifier.height(20.dp))
        if (standing != null) {
            val title = stringResource(if (standing.weekly) R.string.budget_weekly else R.string.budget_monthly)
            val (note, spoken) = verdict(standing, home, past)
            RingCard(standing, title, note, spoken)
        } else if (!past) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Qashy.colors.well, RoundedCornerShape(32.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(stringResource(R.string.no_budget), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.no_budget_detail), color = Qashy.colors.muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun explain(standing: Standing?, home: String, month: String, past: Boolean): String {
    if (standing == null) return stringResource(R.string.spent_in, month)
    val limit = formatRounded(standing.limit, home)
    if (past) {
        val margin = formatRounded(abs(standing.left), home)
        return stringResource(if (standing.left >= 0) R.string.ended_under else R.string.ended_over, margin, limit)
    }
    val of = stringResource(if (standing.weekly) R.string.of_weekly else R.string.of_monthly, limit)
    val days = standing.daysLeft ?: 0
    val perDay = formatRounded(standing.perDay, home)
    val tail = when {
        standing.left < 0 && days == 0 -> stringResource(R.string.over_today)
        standing.left < 0 -> pluralStringResource(R.plurals.over_with_days, days, days)
        days > 1 -> stringResource(R.string.a_day, perDay, days)
        days == 1 -> stringResource(R.string.last_day, perDay)
        else -> stringResource(R.string.this_is_last_day)
    }
    return "$of $tail"
}

/** The words beside the ring, and the same as a screen reader should hear it. */
@Composable
private fun verdict(standing: Standing, home: String, past: Boolean): Pair<String, String> {
    val spent = stringResource(
        R.string.spent_of,
        formatRounded(standing.spent, home),
        formatRounded(standing.limit, home),
    )
    if (past) {
        val margin = formatRounded(abs(standing.left), home)
        val text = stringResource(if (standing.left >= 0) R.string.finished_under else R.string.finished_over, margin)
        return text to "$spent $text"
    }
    val pace = stringResource(
        if (standing.ahead >= 0) R.string.under_pace else R.string.over_pace,
        formatRounded(abs(standing.ahead), home),
    )
    return stringResource(R.string.pace_note, pace) to "$spent $pace."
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

    SwipeRow(
        onDelete = { model.delete(expense, title) },
        onEdit = { model.edit(expense) },
        modifier = modifier.padding(bottom = 8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.edit)) { model.edit(expense) }
                .background(Qashy.colors.card)
                .heightIn(min = 68.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LogoTile(expense.logo ?: category?.logo, title, 42.dp, radius = 15.dp)
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotEmpty()) {
                    Text(detail, color = Qashy.colors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                if (waiting) original.orEmpty() else formatMoney(expense.amountMinor, home),
                style = QashyText.number,
                fontSize = 18.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Toast(notice: Notice, home: String, onUndo: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Qashy.colors.ink, RoundedCornerShape(18.dp))
            .heightIn(min = 52.dp)
            .padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            when (notice) {
                is Notice.Added -> stringResource(R.string.added_to, formatMoney(notice.amount, home), notice.category)
                is Notice.Deleted -> stringResource(R.string.deleted, notice.name)
            },
            Modifier.weight(1f),
            color = Qashy.colors.background,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onUndo)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.undo),
                color = Qashy.colors.background,
                fontWeight = FontWeight.ExtraBold,
                textDecoration = TextDecoration.Underline,
            )
        }
    }
}
