package com.qashyapp.qashy.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.recalculateWindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.money.addCapped
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.LocalFloating
import com.qashyapp.qashy.ui.SheetField
import com.qashyapp.qashy.ui.fadedTop
import com.qashyapp.qashy.ui.regionWeekStart
import java.time.LocalDate
import java.time.YearMonth

/** [expenses] matching [query] by their name or their category's, never by the built-in Uncategorized name. */
internal fun searchExpenses(expenses: List<Expense>, categories: List<Category>, query: String): List<Expense> {
    val named = categories
        .filter { it.id != UNCATEGORIZED && it.name.contains(query, ignoreCase = true) }
        .mapTo(HashSet()) { it.id }
    return expenses.filter { query.isEmpty() || it.categoryId in named || it.name.contains(query, ignoreCase = true) }
}

/**
 * A month's expenses on their own, or those of one [category] in it. With no [month] it searches all
 * of them, by name and by category.
 */
@Composable
fun AllExpensesScreen(model: HomeViewModel, month: YearMonth?, category: String?, swipes: Swipes, onBack: () -> Unit) {
    // This screen can be the one that is come back to, on another day.
    LifecycleResumeEffect(model) {
        model.resume()
        onPauseOrDispose {}
    }
    if (month == null) Search(model, swipes, onBack) else Month(model, month, category, swipes, onBack)
}

@Composable
private fun Month(model: HomeViewModel, month: YearMonth, category: String?, swipes: Swipes, onBack: () -> Unit) {
    val today = model.today
    val weekStart = remember { regionWeekStart() }
    val state by remember(model, month, today) { model.month(month, today, weekStart) }.collectAsStateWithLifecycle(null)
    val name = monthTitle(month, today)

    val shown = state ?: return
    val days = if (category == null) {
        shown.days
    } else {
        shown.days.mapNotNull { (day, all) ->
            all.filter { it.categoryId == category }.takeIf { it.isNotEmpty() }?.let { day to it }
        }
    }
    val only = shown.categories.firstOrNull { it.id == category }
    val list = rememberLazyListState()
    Listed(list) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundButton(Icons.back, stringResource(R.string.back), onClick = onBack)
                Text(only?.name ?: name, Modifier.weight(1f).semantics { heading() }, style = QashyText.title)
            }
        }
        if (only != null && days.isNotEmpty()) {
            item(key = "total") {
                val total = days.sumOf { (_, all) -> all.fold(0L) { sum, one -> addCapped(sum, one.amountMinor) } }
                Text(
                    stringResource(R.string.category_in_month, formatRounded(total, model.home), name),
                    Modifier.padding(start = 56.dp),
                    color = Qashy.colors.muted,
                )
            }
        }
        if (days.isEmpty()) {
            item(key = "empty") {
                // A category with nothing left in it says nothing about the rest of the month.
                Nothing(if (only == null) stringResource(R.string.empty_past, name) else stringResource(R.string.expenses_none))
            }
        }
        dayItems(model, days, shown.categories, today, swipes)
    }
}

@Composable
private fun Search(model: HomeViewModel, swipes: Swipes, onBack: () -> Unit) {
    val expenses by model.everything.collectAsStateWithLifecycle(null)
    val categories by model.categories.collectAsStateWithLifecycle(emptyList())
    // Nothing is drawn until they are read, so that coming back finds the same place.
    val all = expenses ?: return
    val field = rememberTextFieldState()
    val query = field.text.toString().trim()
    val days by produceState(emptyList<Pair<LocalDate, List<Expense>>>(), all, categories, query) {
        value = withContext(Dispatchers.Default) {
            searchExpenses(all, categories, query)
                .groupBy { LocalDate.ofEpochDay(it.day) }
                .toList()
        }
    }
    val list = rememberLazyListState()
    // The keyboard is asked for once: coming back to the results must not raise it again.
    val focus = remember { FocusRequester() }
    var asked by rememberSaveable { mutableStateOf(false) }
    // Looking through what was found puts the keyboard out of the way.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) keyboard?.hide() }
    // What is typed changes what is listed, which starts at the newest again.
    var listed by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query == listed) return@LaunchedEffect
        listed = query
        list.scrollToItem(0)
    }

    // The screen may stop short of the bottom, above a docked bar: only what the keyboard covers is left.
    Listed(list, Modifier.recalculateWindowInsets().imePadding()) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundButton(Icons.back, stringResource(R.string.back), onClick = onBack)
                SheetField(field, stringResource(R.string.search_hint), Modifier.weight(1f).focusRequester(focus))
                // Asked here, once there is a field to take it.
                LaunchedEffect(Unit) {
                    if (!asked) focus.requestFocus()
                    asked = true
                }
            }
        }
        if (days.isEmpty()) {
            item(key = "empty") {
                Nothing(stringResource(if (query.isEmpty()) R.string.expenses_none else R.string.search_nothing))
            }
        }
        dayItems(model, days, categories, model.today, swipes, months = true)
    }
}

@Composable
private fun Listed(list: LazyListState, modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    LazyColumn(
        // The size is settled first: recalculating insets needs it fixed.
        Modifier.fillMaxSize().then(modifier).statusBarsPadding().fadedTop(list),
        list,
        contentPadding = PaddingValues(start = Qashy.room.side, end = Qashy.room.side, top = Qashy.room.top, bottom = LocalFloating.current.listEnd),
        content = content,
    )
}

@Composable
private fun Nothing(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(top = 32.dp, start = 68.dp, end = 68.dp),
        color = Qashy.colors.muted,
        textAlign = TextAlign.Center,
    )
}
