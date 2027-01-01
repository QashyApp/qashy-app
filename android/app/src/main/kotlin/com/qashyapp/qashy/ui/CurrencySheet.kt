package com.qashyapp.qashy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.qashyapp.qashy.theme.Qashy
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

fun currencyName(code: String): String = Currency.getInstance(code).getDisplayName(Locale.ENGLISH)

/** The currencies of what was written down last, newest first. */
val LocalRecentCurrencies = staticCompositionLocalOf<Flow<List<String>>> { flowOf(emptyList()) }

/** Every currency a country uses today, by name. Kept, as looking them up holds up a sheet that opens. */
private val allCurrencies: List<String> by lazy {
    Locale.getAvailableLocales()
        .filter { it.country.length == 2 }
        .mapNotNull { runCatching { Currency.getInstance(it)?.currencyCode }.getOrNull() }
        .distinct()
        .map { it to currencyName(it) }
        .sortedBy { it.second }
        .map { it.first }
}

/** Every currency a country uses today, with the chosen one and recent ones on top, and a search. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencySheet(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val recent by LocalRecentCurrencies.current.collectAsStateWithLifecycle(emptyList())
    val currencies by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.Default) { allCurrencies }
    }
    val search = rememberTextFieldState()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    // The sheet slides away before the choice closes it.
    fun choose(code: String) {
        scope.launch { sheet.hide() }.invokeOnCompletion { onSelect(code) }
    }

    BottomSheet(onDismiss, sheet) {
        // A fixed height, so that the field stays put as the matches thin out.
        Column(Modifier.fillMaxHeight(0.92f).imePadding()) {
            SheetField(search, stringResource(R.string.search_currencies), Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp))
            val words = search.text.toString().trim()
            LazyColumn(Modifier.selectableGroup()) {
                if (words.isEmpty()) {
                    val top = (listOf(selected) + recent).distinct()
                    item { Heading(stringResource(R.string.recent_currencies)) }
                    items(top, key = { "recent $it" }) { CurrencyRow(it, it == selected) { choose(it) } }
                    item { Heading(stringResource(R.string.all_currencies)) }
                }
                val found = matching(currencies, words)
                items(found, key = { it }) { CurrencyRow(it, it == selected) { choose(it) } }
                if (found.isEmpty()) {
                    item { Heading(stringResource(R.string.no_currencies)) }
                }
            }
        }
    }
}

/** By any part of the name, or the start of the code. */
internal fun matching(codes: List<String>, words: String): List<String> =
    codes.filter { it.startsWith(words, ignoreCase = true) || currencyName(it).contains(words, ignoreCase = true) }

@Composable
private fun Heading(text: String) {
    Text(
        text,
        Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
        color = Qashy.colors.muted,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
    )
}

@Composable
private fun CurrencyRow(code: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            currencyName(code),
            Modifier.weight(1f),
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // In ink, which reads on the light theme with any accent.
        if (on) Icon(Icons.check, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.ink)
        Text(code, color = Qashy.colors.muted)
    }
}
