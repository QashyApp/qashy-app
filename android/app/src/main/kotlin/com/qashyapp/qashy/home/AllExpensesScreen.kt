package com.qashyapp.qashy.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.LocalFloating
import com.qashyapp.qashy.ui.fadedEdges
import com.qashyapp.qashy.ui.regionWeekStart
import java.time.YearMonth

/** A month's expenses on their own, while Home has them put away. */
@Composable
fun AllExpensesScreen(model: HomeViewModel, month: YearMonth, swipes: Swipes, onBack: () -> Unit) {
    // This screen can be the one that is come back to, on another day.
    LifecycleResumeEffect(Unit) {
        model.resume()
        onPauseOrDispose {}
    }
    val today = model.today
    val weekStart = remember { regionWeekStart() }
    val state by remember(month, today) { model.month(month, today, weekStart) }.collectAsStateWithLifecycle(null)
    val name = monthTitle(month, today)

    Box(Modifier.fillMaxSize()) {
        val shown = state ?: return@Box
        val list = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().fadedEdges(list, Qashy.colors.background, bottom = false),
            list,
            contentPadding = PaddingValues(start = Qashy.room.side, end = Qashy.room.side, top = Qashy.room.top, bottom = LocalFloating.current.listEnd),
        ) {
            item(key = "header") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundButton(Icons.back, stringResource(R.string.back), onClick = onBack)
                    Text(name, Modifier.weight(1f).semantics { heading() }, style = QashyText.title)
                }
            }
            if (shown.days.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.empty_past, name),
                        Modifier.fillMaxWidth().padding(top = 32.dp, start = 68.dp, end = 68.dp),
                        color = Qashy.colors.muted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            dayItems(model, shown.days, shown.categories, today, swipes)
        }
    }
}
