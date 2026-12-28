package com.qashyapp.qashy.expense

import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.DialogButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.category.CategoryChips
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.logo.LogoAndName
import com.qashyapp.qashy.logo.LogoPicker
import com.qashyapp.qashy.money.MOST_MINOR
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.fractionDigits
import com.qashyapp.qashy.money.fromMinor
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.CurrencyPills
import com.qashyapp.qashy.ui.CurrencySheet
import com.qashyapp.qashy.ui.DayPicker
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.SaveFailed
import com.qashyapp.qashy.ui.AmountSheetBody
import com.qashyapp.qashy.ui.DeleteButton
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SheetField
import com.qashyapp.qashy.ui.openingFocus
import com.qashyapp.qashy.ui.rememberConfirm
import com.qashyapp.qashy.ui.rememberSheetCloser
import com.qashyapp.qashy.ui.shortDate
import java.time.LocalDate

/**
 * Adds or edits an expense: the amount from the calculator, a category, and optionally a name, a
 * logo, another currency and another day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseSheet(
    draft: ExpenseDraft,
    categories: List<Category>,
    today: LocalDate,
    rates: Rates,
    onNewCategory: () -> Unit,
    onSave: (categoryName: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var currencies by rememberSaveable { mutableStateOf(false) }
    var dating by rememberSaveable { mutableStateOf(false) }
    var correcting by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val category = categories.firstOrNull { it.id == draft.category }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheet)
    val confirm = rememberConfirm()

    LaunchedEffect(draft, draft.currency, draft.day) {
        if (draft.currency == draft.home) return@LaunchedEffect
        draft.found = rates.kept(draft.currency, draft.home, draft.day)
        rates.rate(draft.currency, draft.home, draft.day)?.let { draft.found = it }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Qashy.colors.sheet,
    ) {
        AmountSheetBody(
            button = {
                val conversion = draft.conversion()
                val need = when {
                    draft.originalMinor <= 0 ->
                        if (draft.expression.isEmpty()) R.string.need_amount else R.string.need_positive
                    conversion.amount > MOST_MINOR -> R.string.too_much
                    category == null -> R.string.need_category
                    else -> null
                }
                val label = when {
                    need != null -> stringResource(need)
                    draft.editing != null -> stringResource(R.string.save)
                    else -> stringResource(
                        R.string.add_to,
                        formatMoney(
                            if (conversion.source == Source.Waiting) draft.originalMinor else conversion.amount,
                            if (conversion.source == Source.Waiting) draft.currency else draft.home,
                        ),
                        category!!.name,
                    )
                }
                SaveFailed(draft.failures > 0)
                SheetButton(
                    label,
                    onClick = {
                        confirm()
                        close { onSave(category?.name.orEmpty()) }
                    },
                    Modifier.fillMaxWidth(),
                    filled = true,
                    enabled = need == null,
                )
            },
            amount = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    TypedAmount(draft.expression, draft.currency, draft.originalMinor)
                }
            },
            keys = { keyHeight -> Keypad(fractionDigits(draft.currency), onKey = draft::press, keyHeight = keyHeight) },
            head = { CurrencyPills(draft.home, draft.currency, draft::chooseCurrency, onMore = { currencies = true }) },
        ) { short ->
            AmountDetails(draft, today, onDate = { dating = true }, onCorrect = { correcting = true })

            val chips = @Composable {
                CategoryChips(categories, setOfNotNull(draft.category), onPick = { draft.category = it }, onNew = onNewCategory)
            }
            // Where little fits, the categories come first: one has to be picked, a name doesn't.
            if (short) chips()
            LogoAndName(
                draft.logo ?: category?.logo,
                draft.name,
                category?.name ?: stringResource(R.string.name_optional),
                onPickLogo = { picking = true },
            )
            if (!short) chips()
            if (draft.editing != null) DeleteButton { close(onDelete) }
        }
    }

    if (currencies) {
        CurrencySheet(
            selected = draft.currency,
            onSelect = {
                draft.chooseCurrency(it)
                currencies = false
            },
            onDismiss = { currencies = false },
        )
    }
    if (dating) {
        DayPicker(
            draft.day,
            onPick = {
                draft.chooseDay(it)
                dating = false
            },
            onDismiss = { dating = false },
            last = today,
        )
    }
    if (correcting) {
        CorrectionDialog(draft, onDismiss = { correcting = false })
    }
    if (picking) {
        LogoPicker(
            onPick = {
                draft.logo = it
                picking = false
            },
            onPicture = {
                draft.picture = it
                draft.logo = it.id
                picking = false
            },
            onNone = {
                draft.logo = null
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/** What the amount comes to in the home currency, and the day it was spent. */
@Composable
private fun AmountDetails(draft: ExpenseDraft, today: LocalDate, onDate: () -> Unit, onCorrect: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (draft.currency != draft.home) {
            val conversion = draft.conversion()
            val figure = formatMoney(conversion.amount.coerceAtLeast(0), draft.home)
            val text = when {
                conversion.source == Source.Waiting -> stringResource(R.string.rate_waiting)
                conversion.source == Source.Typed -> stringResource(R.string.rate_typed, figure)
                conversion.pending -> stringResource(R.string.rate_old, figure)
                else -> stringResource(R.string.rate_about, figure)
            }
            Text(
                text,
                Modifier
                    .clip(rounded(12.dp))
                    .clickable(role = Role.Button, onClick = onCorrect)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                color = Qashy.colors.muted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
        Row(
            Modifier
                .padding(top = 4.dp)
                .heightIn(min = 40.dp)
                .clip(rounded(20.dp))
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.pick_date), onClick = onDate)
                .background(Qashy.colors.well, rounded(20.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.calendar, contentDescription = null, Modifier.size(18.dp))
            val date = when (draft.day) {
                today -> stringResource(R.string.today)
                today.minusDays(1) -> stringResource(R.string.yesterday)
                else -> shortDate(draft.day, today)
            }
            Text(date, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

/** The home figure as the bank charged it. */
@Composable
private fun CorrectionDialog(draft: ExpenseDraft, onDismiss: () -> Unit) {
    val amount = draft.conversion().amount
    val state = rememberTextFieldState(if (amount > 0) fromMinor(amount, draft.home).toPlainString() else "")
    val minor = typedMinor(state.text.toString(), draft.home)
    val figure = minor?.takeIf { it in 1..MOST_MINOR }?.let { fromMinor(it, draft.home) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.correct_title, draft.home)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.correct_detail))
                val focus = Modifier.focusRequester(openingFocus())
                SheetField(state, draft.home, focus, keyboard = KeyboardType.Decimal, maxLength = 12)
                if (minor != null && figure == null) {
                    Text(
                        if (minor == 0L) stringResource(R.string.correct_too_small, draft.home) else stringResource(R.string.too_much),
                        color = Qashy.colors.over,
                    )
                }
            }
        },
        confirmButton = {
            DialogButton(
                stringResource(R.string.save),
                {
                    draft.corrected = figure
                    onDismiss()
                },
                enabled = figure != null,
            )
        },
        dismissButton = {
            DialogButton(stringResource(if (draft.corrected != null) R.string.use_rate else R.string.cancel), {
                draft.corrected = null
                onDismiss()
            })
        },
        containerColor = Qashy.colors.sheet,
    )
}
