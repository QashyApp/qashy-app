package com.qashyapp.qashy.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText

/**
 * A titled sheet from the bottom, fully open, that stays above the keyboard. While [held] it can't
 * be swiped or tapped away, for work that shouldn't stop halfway.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    held: Boolean = false,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) {
    val holding by rememberUpdatedState(held)
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !holding },
    )
    val close = rememberSheetCloser(state)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        sheetGesturesEnabled = !held,
        containerColor = Qashy.colors.sheet,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !held),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                // What comes and goes grows the sheet rather than jumping it.
                .animateContentSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = QashyText.title.copy(fontSize = 24.sp, lineHeight = 30.sp), modifier = Modifier.semantics { heading() })
            content(close)
        }
    }
}
