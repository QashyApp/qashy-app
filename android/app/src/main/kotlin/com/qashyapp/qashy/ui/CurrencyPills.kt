package com.qashyapp.qashy.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.qashyapp.qashy.theme.pane
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.money.currencySymbol
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.rounded

/** The currencies an amount is most often typed in, and the way to the rest. */
@Composable
fun CurrencyPills(home: String, selected: String, onSelect: (String) -> Unit, onMore: () -> Unit) {
    val codes = remember(home, selected) { listOf(home, "USD", "EUR", selected).distinct() }
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        codes.forEach { code ->
            val on = code == selected
            val fill by animateColorAsState(if (on) Qashy.colors.accent else Qashy.colors.well, label = "pill")
            Pill(
                currencySymbol(code),
                fill,
                if (on) Qashy.colors.onAccent else Qashy.colors.ink,
                Modifier.selectable(on, role = Role.RadioButton) { onSelect(code) }.semantics { contentDescription = currencyName(code) },
                filled = on,
            )
        }
        Pill(
            stringResource(R.string.more_currencies),
            Qashy.colors.well,
            Qashy.colors.ink,
            Modifier.clickable(role = Role.Button, onClick = onMore),
        )
    }
}

@Composable
private fun Pill(text: String, fill: Color, ink: Color, modifier: Modifier, filled: Boolean = false) {
    Box(
        modifier
            .widthIn(min = 56.dp)
            .heightIn(min = 40.dp)
            .pane(fill, rounded(20.dp), filled)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = ink, fontWeight = FontWeight.Bold)
    }
}
