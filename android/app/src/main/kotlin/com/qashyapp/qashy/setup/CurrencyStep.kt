package com.qashyapp.qashy.setup

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.currencySymbol
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.launch

private val featured = listOf(
    "ILS" to R.string.currency_ils,
    "USD" to R.string.currency_usd,
    "EUR" to R.string.currency_eur,
    "GBP" to R.string.currency_gbp,
)

@Composable
internal fun CurrencyStep(setup: SetupViewModel, onNext: () -> Unit) {
    var browsing by rememberSaveable { mutableStateOf(false) }

    SetupPage(
        title = stringResource(R.string.currency_title),
        detail = stringResource(R.string.currency_detail),
        actions = { PrimaryButton(stringResource(R.string.next), onNext) },
    ) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // A currency picked from the full list sits above the usual four.
            val chosen = setup.currency
            if (featured.none { it.first == chosen }) {
                CurrencyCard(chosen, currencyName(chosen), selected = true, onClick = {})
            }
            featured.forEach { (code, name) ->
                CurrencyCard(code, stringResource(name), selected = chosen == code, onClick = { setup.currency = code })
            }
        }
        QuietButton(stringResource(R.string.currency_more), onClick = { browsing = true })
    }

    if (browsing) {
        CurrencySheet(
            selected = setup.currency,
            onSelect = {
                setup.currency = it
                browsing = false
            },
            onDismiss = { browsing = false },
        )
    }
}

private fun currencyName(code: String): String = Currency.getInstance(code).getDisplayName(Locale.ENGLISH)

@Composable
private fun CurrencyCard(code: String, name: String, selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(if (selected) Qashy.colors.accent else Color.Transparent, label = "ring")
    val tile by animateColorAsState(if (selected) Qashy.colors.accent else Qashy.colors.well, label = "tile")
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .background(Qashy.colors.card, shape)
            .border(2.dp, ring, shape)
            .padding(start = 12.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(44.dp).background(tile, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val symbol = currencySymbol(code)
            Text(
                symbol,
                style = QashyText.number,
                fontSize = if (symbol.length > 2) 14.sp else 22.sp,
                color = if (selected) Qashy.colors.onAccent else Qashy.colors.ink,
                maxLines = 1,
            )
        }
        Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(code, color = Qashy.colors.muted)
    }
}

/** Every currency a country uses today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencySheet(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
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
