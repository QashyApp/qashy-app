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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.money.currencySymbol
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.CurrencySheet
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.currencyName

private val featured = listOf(
    "ILS" to R.string.currency_ils,
    "USD" to R.string.currency_usd,
    "EUR" to R.string.currency_eur,
    "GBP" to R.string.currency_gbp,
)

@Composable
internal fun CurrencyStep(setup: SetupViewModel, onNext: () -> Unit) {
    SetupPage(
        title = stringResource(R.string.currency_title),
        detail = stringResource(R.string.currency_detail),
        actions = { PrimaryButton(stringResource(R.string.next), onNext) },
    ) {
        CurrencyChoice(setup.currency) { setup.currency = it }
    }
}

/** The four usual currencies, and every other one behind a button. */
@Composable
internal fun CurrencyChoice(chosen: String, onChoose: (String) -> Unit) {
    var browsing by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // A currency picked from the full list sits above the usual four.
        if (featured.none { it.first == chosen }) {
            CurrencyCard(chosen, currencyName(chosen), selected = true, onClick = {})
        }
        featured.forEach { (code, name) ->
            CurrencyCard(code, stringResource(name), selected = chosen == code, onClick = { onChoose(code) })
        }
    }
    QuietButton(stringResource(R.string.currency_more), onClick = { browsing = true })

    if (browsing) {
        CurrencySheet(
            selected = chosen,
            onSelect = {
                onChoose(it)
                browsing = false
            },
            onDismiss = { browsing = false },
        )
    }
}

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
