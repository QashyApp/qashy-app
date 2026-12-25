package com.qashyapp.qashy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.theme.Qashy
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.launch

fun currencyName(code: String): String = Currency.getInstance(code).getDisplayName(Locale.ENGLISH)

/** Every currency a country uses today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencySheet(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val codes = remember {
        Locale.getAvailableLocales()
            .filter { it.country.length == 2 }
            .mapNotNull { runCatching { Currency.getInstance(it)?.currencyCode }.getOrNull() }
            .distinct()
            .sortedBy(::currencyName)
    }
    val sheet = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()

    // The sheet slides away before the choice closes it.
    fun choose(code: String) {
        scope.launch { sheet.hide() }.invokeOnCompletion { onSelect(code) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        LazyColumn(Modifier.selectableGroup()) {
            items(codes, key = { it }) { code ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(code == selected, role = Role.RadioButton) { choose(code) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        currencyName(code),
                        Modifier.weight(1f),
                        color = if (code == selected) Qashy.colors.accent else Qashy.colors.ink,
                        fontWeight = if (code == selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(code, color = Qashy.colors.muted)
                }
            }
        }
    }
}
