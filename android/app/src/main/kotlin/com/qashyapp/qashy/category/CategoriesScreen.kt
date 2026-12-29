package com.qashyapp.qashy.category

import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.theme.held
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.beforeBudget
import com.qashyapp.qashy.budget.budgetTitle
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.fadedTop

@Composable
fun CategoriesScreen(model: CategoriesViewModel, onDone: () -> Unit) {
    val stored by model.categories.collectAsStateWithLifecycle(null)
    val counts by model.counts.collectAsStateWithLifecycle(null)
    // Without the built-in one, which isn't anyone's to change.
    val categories = stored.orEmpty().filter { it.id != UNCATEGORIZED }
    val used = counts.orEmpty().associate { it.categoryId to it.count }
    val subscriptions by model.subscriptionCounts.collectAsStateWithLifecycle(null)
    val subscribed = subscriptions.orEmpty()
    val budgets by model.budgets.collectAsStateWithLifecycle(emptyList())
    // The id of the category being changed, or "" for a new one.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        if (stored != null && counts != null && subscriptions != null) {
            val list = rememberLazyListState()
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .fadedTop(list)
                    .padding(horizontal = Qashy.room.side),
                list,
                verticalArrangement = Arrangement.spacedBy(Qashy.room.gap),
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = Qashy.room.top, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.categories),
                            Modifier.weight(1f).semantics { heading() },
                            style = QashyText.title,
                        )
                        SheetButton(stringResource(R.string.done), onDone)
                    }
                }
                items(categories, key = { it.id }) { category ->
                    val count = used[category.id] ?: 0
                    val subs = subscribed[category.id] ?: 0
                    Row(
                        Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .held(rounded(22.dp))
                            .clickable(role = Role.Button) { editing = category.id }
                            .pane(Qashy.colors.card, rounded(22.dp))
                            .heightIn(min = Qashy.room.row)
                            .padding(horizontal = Qashy.room.rowSide, vertical = Qashy.room.rowPad),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        LogoTile(category.logo, category.name, Qashy.room.logo, radius = 15.dp)
                        Column {
                            Text(category.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                when {
                                    count > 0 -> pluralStringResource(R.plurals.expenses, count, count)
                                    subs > 0 -> pluralStringResource(R.plurals.pair_subs, subs, subs)
                                    else -> stringResource(R.string.expenses_none)
                                },
                                color = Qashy.colors.muted,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                item {
                    SheetButton(
                        stringResource(R.string.category_new),
                        onClick = { editing = "" },
                        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 24.dp),
                        filled = true,
                    )
                }
            }
        }
    }

    editing?.let { id ->
        val category = categories.firstOrNull { it.id == id }
        // Still loading, or deleted a moment ago.
        if (id.isNotEmpty() && category == null) return@let
        // A budget that counts only this one is left counting nothing in particular, which is everything.
        val widens = budgets.filter { it.categories == setOf(id) }
            .map { budgetTitle(it, categories).beforeBudget() }
        CategorySheet(
            category = category,
            others = categories.filter { it.id != id },
            expenses = used[id] ?: 0,
            model = model,
            subscriptions = subscribed[id] ?: 0,
            widens = widens,
            onSave = { name, logo, picture ->
                model.save(category, name, logo, picture)
                editing = null
            },
            onDelete = { moveTo ->
                model.delete(id, moveTo)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}
