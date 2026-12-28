package com.qashyapp.qashy.category

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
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
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.NoticeBar
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.fadedEdges

@Composable
fun CategoriesScreen(model: CategoriesViewModel, onDone: () -> Unit) {
    val stored by model.categories.collectAsStateWithLifecycle(null)
    val counts by model.counts.collectAsStateWithLifecycle(null)
    val categories = stored.orEmpty()
    val used = counts.orEmpty().associate { it.categoryId to it.count }
    val subscribed by model.subscriptionCounts.collectAsStateWithLifecycle(emptyMap())
    // The id of the category being changed, or "" for a new one.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        if (stored != null && counts != null) {
            val list = rememberLazyListState()
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .fadedEdges(list, Qashy.colors.background, bottom = false)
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
                    Row(
                        Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clip(rounded(22.dp))
                            .clickable(role = Role.Button) { editing = category.id }
                            .background(Qashy.colors.card, rounded(22.dp))
                            .heightIn(min = Qashy.room.row)
                            .padding(horizontal = Qashy.room.rowSide),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        LogoTile(category.logo, category.name, Qashy.room.logo, radius = 15.dp)
                        Column {
                            Text(category.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (count == 0) {
                                    stringResource(R.string.expenses_none)
                                } else {
                                    pluralStringResource(R.plurals.expenses, count, count)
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
        NoticeBar(model.notices, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }

    editing?.let { id ->
        val category = categories.firstOrNull { it.id == id }
        // Still loading, or deleted a moment ago.
        if (id.isNotEmpty() && category == null) return@let
        CategorySheet(
            category = category,
            others = categories.filter { it.id != id },
            expenses = used[id] ?: 0,
            subscriptions = subscribed[id] ?: 0,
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
