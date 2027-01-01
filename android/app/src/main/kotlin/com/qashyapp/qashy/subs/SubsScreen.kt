package com.qashyapp.qashy.subs

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.category.CategorySheet
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.db.uncategorized
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.LocalFloating
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SwipeAction
import com.qashyapp.qashy.ui.SwipeRow
import com.qashyapp.qashy.ui.fadedTop
import com.qashyapp.qashy.ui.largeText
import com.qashyapp.qashy.ui.rememberConfirm
import com.qashyapp.qashy.ui.rolling
import com.qashyapp.qashy.ui.swipeAction
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val monthName = DateTimeFormatter.ofPattern("LLLL", Locale.ENGLISH)
private val monthShort = DateTimeFormatter.ofPattern("LLL", Locale.ENGLISH)
private val CARD: Shape
    @Composable get() = rounded(22.dp)

/** What subscriptions come to, then each charge down a line of dates, soonest first. */
@Composable
fun SubsScreen(model: SubsViewModel, swipes: Swipes) {
    LifecycleResumeEffect(model) {
        model.resume()
        onPauseOrDispose {}
    }
    val today = model.today
    val state by remember(model, today) { model.state(today) }.collectAsStateWithLifecycle(null)
    var yearly by rememberSaveable { mutableStateOf(false) }
    // How many months back is compared with this one.
    var back by rememberSaveable { mutableIntStateOf(1) }

    Box(Modifier.fillMaxSize()) {
        // Nothing is drawn until it is all here, so that nothing slides into place and the list
        // comes back where it was left.
        state?.let { shown ->
            val list = rememberLazyListState()
            LazyColumn(
                Modifier.fillMaxSize().statusBarsPadding().fadedTop(list),
                list,
                contentPadding = PaddingValues(start = Qashy.room.side, end = Qashy.room.side, top = Qashy.room.top, bottom = LocalFloating.current.listEnd),
            ) {
                item(key = "header") { Header(yearly) { yearly = it } }
                if (shown.items.isNotEmpty() || shown.months.any { it.second != 0L }) {
                    item(key = "total") { Total(shown, yearly, model.home, today) }
                    item(key = "months") { Months(shown.months, back, model.home) { back = it } }
                }
                if (shown.items.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.subs_empty),
                            Modifier.fillMaxWidth().padding(top = 32.dp, start = 24.dp, end = 24.dp),
                            color = Qashy.colors.muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                fun category(item: SubItem) = shown.categories.firstOrNull { it.id == item.sub.categoryId }
                val due = shown.due(today)
                if (due.isNotEmpty()) {
                    item(key = "due") { Heading(stringResource(R.string.due_now), Modifier.animateItem()) }
                    items(due, key = { "due ${it.sub.id} ${it.sub.settled}" }) {
                        DueEntry(model, it, category(it), Modifier.animateItem())
                    }
                }
                val byId = shown.items.associateBy { it.sub.id }
                shown.items.map { it.sub }.timeline(today).forEach { (group, subscriptions) ->
                    if (group == Group.Due) return@forEach
                    item(key = group.name) { Heading(groupName(group, today), Modifier.animateItem()) }
                    items(subscriptions, key = { it.id }) {
                        val item = byId.getValue(it.id)
                        SubRow(model, item, category(item), swipes, today, Modifier.animateItem())
                    }
                }
            }
        }
    }}

/**
 * The subscription sheet, while there is a subscription being added or changed. [all] is the
 * categories, read before it opens.
 */
@Composable
fun SubEditor(
    model: SubsViewModel,
    categories: CategoriesViewModel,
    all: List<Category>,
    rates: Rates,
    lockedReminders: Boolean,
) {
    val draft = model.draft ?: return
    val passwordOn by model.passwordOn.collectAsStateWithLifecycle()
    var making by rememberSaveable { mutableStateOf(false) }
    // A sheet that comes back after a failed save is a new one, ready to be tapped.
    key(draft.failures) {
        SubSheet(
            draft,
            all,
            model.today,
            rates,
            model.home,
            when {
                !passwordOn -> LockedReminders.Open
                lockedReminders -> LockedReminders.Kept
                else -> LockedReminders.Off
            },
            onNewCategory = { making = true },
            onSave = { model.save(draft) },
            onPause = {
                val named = draft.name.text.trim().toString()
                model.togglePause(draft, named.ifEmpty { all.firstOrNull { it.id == (draft.category ?: UNCATEGORIZED) }?.name ?: uncategorized.name })
            },
            onDelete = {
                draft.editing?.let { sub ->
                    model.close()
                    model.delete(sub, sub.name.ifEmpty { all.firstOrNull { it.id == sub.categoryId }?.name ?: uncategorized.name })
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
            model = categories,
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

/** The title, with the choice of seeing the total by the month or by the year. */
@Composable
private fun Header(yearly: Boolean, onChoose: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.tab_subs), Modifier.weight(1f).semantics { heading() }, style = QashyText.title)
        Segmented(
            listOf(false, true),
            yearly,
            label = { year -> stringResource(if (year) R.string.view_year else R.string.view_month) },
            onSelect = onChoose,
            Modifier.width(if (largeText()) 200.dp else 168.dp),
        )
    }
}

/** The big figure, then how much of this month's charges are behind. */
@Composable
private fun Total(state: SubsState, yearly: Boolean, home: String, today: LocalDate) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        // Switching between a month and a year shows the other figure at once.
        val total = key(yearly) { rolling(if (yearly) state.yearly else state.monthly) }
        val figure = formatRounded(total, home)
        val size = Qashy.room.totalFor(figure)
        // The word goes under a long or large figure that leaves it no room, and the figure shrinks only to fit.
        FlowRow(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                figure,
                Modifier.alignByBaseline(),
                style = QashyText.number,
                fontSize = size,
                lineHeight = size * (50f / 46f),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size),
            )
            Text(
                stringResource(if (yearly) R.string.a_year else R.string.a_month),
                Modifier.alignByBaseline(),
                color = Qashy.colors.muted,
                fontWeight = FontWeight.SemiBold,
            )
        }
        val whole = state.paid + state.toPay
        val share by animateFloatAsState(if (whole > 0) state.paid.toFloat() / whole else 0f, label = "paid")
        Box(
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (Qashy.colors.isDark) Qashy.colors.pill else Qashy.colors.well),
        ) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(Qashy.colors.mark, RoundedCornerShape(4.dp)))
        }
        // One under the other where large text leaves no room side by side.
        FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val month = today.format(monthName)
            Text(stringResource(R.string.paid_in, formatRounded(state.paid, home), month), color = Qashy.colors.muted, fontSize = 13.sp)
            Text(stringResource(R.string.to_go, formatRounded(state.toPay, home)), color = Qashy.colors.muted, fontSize = 13.sp)
        }
        if (state.unpriced > 0) {
            Text(
                pluralStringResource(R.plurals.not_counted, state.unpriced, state.unpriced),
                Modifier.padding(top = 6.dp),
                color = Qashy.colors.muted,
                fontSize = 13.sp,
            )
        }
    }
}

/** Six months side by side. Tapping an earlier one compares this month with it. */
@Composable
private fun Months(months: List<Pair<YearMonth, Long>>, back: Int, home: String, onCompare: (Int) -> Unit) {
    val compared = (months.lastIndex - back).coerceAtLeast(0)
    val top = months.maxOf { it.second }.coerceAtLeast(1)
    Column(
        Modifier
            .padding(top = Qashy.room.between + 2.dp)
            .fillMaxWidth()
            .pane(Qashy.colors.card, CARD)
            .padding(horizontal = 14.dp, vertical = Qashy.room.between),
    ) {
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // Months from before the app was used are left empty, so this one stays where it is.
            repeat(MONTHS - months.size) { Spacer(Modifier.weight(1f)) }
            months.forEachIndexed { index, (month, total) ->
                val current = index == months.lastIndex
                val picked = index == compared && !current
                val label = stringResource(R.string.compare_with, month.format(monthName))
                val height by animateDpAsState((total.toFloat() / top * 52).coerceAtLeast(6f).dp, label = "bar")
                val ink = if (current || picked) Qashy.colors.ink else Qashy.colors.muted
                val choose = if (current) {
                    Modifier
                } else {
                    Modifier
                        .selectable(picked, role = Role.RadioButton) { onCompare(months.lastIndex - index) }
                        .semantics { contentDescription = label }
                }
                Column(
                    Modifier.weight(1f).then(choose),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Smaller rather than cut off when the phone's text is large.
                    Text(
                        formatRounded(total, home),
                        color = ink,
                        style = QashyText.number,
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 11.sp),
                    )
                    val shape = rounded(8.dp)
                    Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(height)
                                .background(if (current) Qashy.colors.mark else Qashy.colors.pill, shape)
                                .then(if (picked) Modifier.border(2.dp, Qashy.colors.ink, shape) else Modifier),
                        )
                    }
                    Text(
                        month.format(monthShort),
                        color = ink,
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp),
                    )
                }
            }
        }

        // A first month has nothing to be compared with.
        if (months.size < 2) return@Column
        val (month, total) = months[compared]
        val difference = months.last().second - total
        val margin = formatRounded(abs(difference), home)
        val same = margin == formatRounded(0, home)
        val chip = if (same) "=" else if (difference > 0) "\u25b2 $margin" else "\u25bc $margin"
        // Spending more shows in amber, whatever the accent.
        val strong = if (!same && difference > 0) lerp(Qashy.colors.ink, Color(0xFFFFB627), if (Qashy.colors.isDark) 0.75f else 0.5f) else Qashy.colors.accentInk
        val words = stringResource(
            when {
                same -> R.string.cmp_same
                difference > 0 -> R.string.cmp_more
                else -> R.string.cmp_less
            },
            month.format(monthName),
            formatRounded(total, home),
        )
        val muted = Qashy.colors.muted
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = strong, fontWeight = FontWeight.ExtraBold)) { append(chip) }
                append(' ')
                withStyle(SpanStyle(color = muted)) { append(words) }
            },
            Modifier.padding(top = 8.dp),
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun Heading(text: String, modifier: Modifier) {
    Text(
        text,
        modifier.padding(start = 4.dp, end = 4.dp, top = Qashy.room.section - 4.dp, bottom = 6.dp).semantics { heading() },
        color = Qashy.colors.muted,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun groupName(group: Group, today: LocalDate): String = when (group) {
    Group.Due -> stringResource(R.string.due_now)
    Group.NextWeek -> stringResource(R.string.next_week)
    Group.ThisMonth -> stringResource(R.string.later_in, today.format(monthName))
    Group.NextMonth -> today.plusMonths(1).format(monthName)
    Group.Later -> stringResource(R.string.later)
    Group.Paused -> stringResource(R.string.paused)
}

/** A row of the timeline: its day, the line with its dot, and what happens then. */
@Composable
private fun Timeline(day: LocalDate, filled: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val line = Qashy.colors.line
    val accent = Qashy.colors.mark
    val hollow = Qashy.colors.background
    val room = Qashy.room
    // The dot sits level with the middle of a card's first line.
    val level = lerp(29.dp, 23.dp, room.compact)
    // Wider for large text, so that a date never stacks up letter by letter.
    val date = 38.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
    Row(
        modifier.fillMaxWidth().drawBehind {
            // Between the dates and the cards: the date, 8 of gap, then half of the line's 12.
            val from = (date + 14.dp).toPx()
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - from else from
            drawLine(line, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            val dot = Offset(x, level.toPx())
            drawCircle(if (filled) accent else hollow, 4.dp.toPx(), dot)
            drawCircle(accent, 4.dp.toPx(), dot, style = Stroke(2.dp.toPx()))
        },
    ) {
        Column(Modifier.width(date).padding(top = level - 15.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${day.dayOfMonth}", style = QashyText.number, fontSize = 20.sp, lineHeight = 22.sp, softWrap = false)
            Text(day.format(monthShort), color = Qashy.colors.muted, fontSize = 11.sp, softWrap = false)
        }
        Spacer(Modifier.width(28.dp))
        Box(Modifier.weight(1f).padding(bottom = room.gap)) { content() }
    }
}

/** What a card leaves free above and below, more of it around large text. */
@Composable
private fun cardPad(): Dp = if (largeText()) 8.dp else 0.dp

/** A charge that has come due, waiting for Mark paid or Skip. */
@Composable
private fun DueEntry(model: SubsViewModel, item: SubItem, category: Category?, modifier: Modifier) {
    val sub = item.sub
    val title = item.title(category)
    Timeline(sub.due, filled = true, modifier) {
        SlideAway(Modifier.clip(CARD)) { leave ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .pane(Qashy.colors.card, CARD)
                    .border(1.5.dp, Qashy.colors.mark, CARD)
                    .padding(horizontal = Qashy.room.rowSide - 4.dp, vertical = Qashy.room.rowSide - 4.dp + cardPad() / 2),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = stringResource(R.string.edit)) { model.edit(sub) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LogoTile(sub.logo ?: category?.logo, title, Qashy.room.logo, radius = 15.dp)
                    val amount = @Composable { Text(item.amount(model.home), style = QashyText.number, fontSize = 19.sp, maxLines = 1) }
                    if (largeText()) {
                        Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            amount()
                        }
                    } else {
                        Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        amount()
                    }
                }
                val skip = @Composable { modifier: Modifier ->
                    TextAction(stringResource(R.string.skip_charge), Qashy.colors.well, Qashy.colors.ink, 42.dp, 18.dp, modifier) {
                        leave(-1) { model.skip(sub, title) }
                    }
                }
                if (largeText()) {
                    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaidButton(42.dp, Modifier.fillMaxWidth()) { leave(1) { model.pay(sub, title) } }
                        skip(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaidButton(42.dp, Modifier.weight(1f)) { leave(1) { model.pay(sub, title) } }
                        skip(Modifier)
                    }
                }
            }
        }
    }
}

/** An upcoming or paused one. Swipe left deletes it, right pauses or resumes it, a tap edits. */
@Composable
private fun SubRow(
    model: SubsViewModel,
    item: SubItem,
    category: Category?,
    swipes: Swipes,
    today: LocalDate,
    modifier: Modifier,
) {
    val sub = item.sub
    val title = item.title(category)
    val days = daysUntil(today, sub.due)
    val detail = when {
        sub.paused -> stringResource(R.string.paused)
        days == 1 -> stringResource(R.string.tomorrow)
        days <= 14 -> pluralStringResource(R.plurals.in_days, days, days)
        else -> cycleName(sub.cycle, sub.every, sub.unit)
    }
    val original = if (sub.currency != model.home && item.home != null) formatMoney(sub.priceMinor, sub.currency) else null

    val delete = { model.delete(sub, title) }
    val edit = { model.edit(sub) }
    val duplicate = { model.duplicate(sub) }
    val pause = SwipeAction(stringResource(if (sub.paused) R.string.resume else R.string.pause)) {
        model.togglePause(sub, title)
    }

    Timeline(sub.due, filled = false, modifier) {
        SwipeRow(
            // The swipe stays in the card's own space, off the date and its line.
            inPlace = true,
            toLeft = swipeAction(swipes.left, delete, edit, duplicate, pause),
            toRight = swipeAction(swipes.right, delete, edit, duplicate, pause),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .held(CARD)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.edit)) { model.edit(sub) }
                    .pane(Qashy.colors.card, CARD)
                    .heightIn(min = Qashy.room.row)
                    .padding(horizontal = Qashy.room.rowSide - 4.dp, vertical = Qashy.room.rowPad + cardPad()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val dim = Modifier.alpha(if (sub.paused) 0.45f else 1f)
                LogoTile(sub.logo ?: category?.logo, title, Qashy.room.logo, dim, radius = 15.dp)
                val amount = @Composable {
                    Text(item.amount(model.home), style = QashyText.number, fontSize = 18.sp, maxLines = 1)
                    if (original != null) Text(original, color = Qashy.colors.muted, fontSize = 12.sp, maxLines = 1)
                }
                // Paying ahead of time.
                val check = @Composable {
                    val pay = stringResource(R.string.mark_paid_named, title)
                    val confirm = rememberConfirm()
                    Box(
                        Modifier
                            .size(40.dp)
                            .held(rounded(20.dp))
                            .clickable(role = Role.Button) {
                                confirm()
                                model.pay(sub, title)
                            }
                            .border(1.5.dp, Qashy.colors.line, rounded(20.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.check, contentDescription = pay, Modifier.size(18.dp), tint = Qashy.colors.accentInk)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(detail, color = Qashy.colors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // Under the name when the text is large, which otherwise has no room left.
                    if (largeText()) {
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { amount() }
                            if (!sub.paused) check()
                        }
                    }
                }
                if (!largeText()) {
                    Column(horizontalAlignment = Alignment.End) { amount() }
                    if (!sub.paused) check()
                }
            }
        }
    }
}

@Composable
private fun cycleName(cycle: Cycle, every: Int, unit: String): String = when (cycle) {
    Cycle.Week -> stringResource(R.string.weekly)
    Cycle.Month -> stringResource(R.string.monthly)
    Cycle.Year -> stringResource(R.string.yearly)
    Cycle.Custom -> pluralStringResource(if (unit == WEEK) R.plurals.every_weeks else R.plurals.every_months, every, every)
}
