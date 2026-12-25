package com.qashyapp.qashy.expense

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.logo.LogoPicker
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.money.currencySymbol
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.fractionDigits
import com.qashyapp.qashy.money.fromMinor
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.CurrencySheet
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SheetField
import com.qashyapp.qashy.ui.bleed
import com.qashyapp.qashy.ui.rememberSheetCloser
import com.qashyapp.qashy.ui.shortDate
import java.time.LocalDate
import java.time.ZoneOffset

private const val MILLIS_PER_DAY = 86_400_000L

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
    onDismiss: () -> Unit,
) {
    var currencies by rememberSaveable { mutableStateOf(false) }
    var dating by rememberSaveable { mutableStateOf(false) }
    var correcting by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val category = categories.firstOrNull { it.id == draft.category }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheet)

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
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CurrencyPills(draft, onMore = { currencies = true })
            Amount(draft, today, onDate = { dating = true }, onCorrect = { correcting = true })

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val logo = draft.logo ?: category?.logo
                val choose = stringResource(R.string.choose_logo)
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) { picking = true }
                        // Named even when a logo fills it.
                        .semantics { contentDescription = choose },
                    contentAlignment = Alignment.Center,
                ) {
                    if (logo == null) {
                        Box(
                            Modifier.size(48.dp).background(Qashy.colors.well),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.image, contentDescription = null, Modifier.size(22.dp))
                        }
                    } else {
                        LogoTile(logo, draft.name.text.toString(), 48.dp, radius = 16.dp)
                    }
                }
                SheetField(draft.name, category?.name ?: stringResource(R.string.name_optional), Modifier.weight(1f))
            }

            CategoryChips(categories, draft.category, onPick = { draft.category = it }, onNew = onNewCategory)
            Keypad(fractionDigits(draft.currency), onKey = draft::press)

            val conversion = draft.conversion()
            val need = when {
                draft.originalMinor <= 0 ->
                    if (draft.expression.isEmpty()) R.string.need_amount else R.string.need_positive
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
            SheetButton(
                label,
                onClick = { close { onSave(category?.name.orEmpty()) } },
                Modifier.fillMaxWidth(),
                filled = true,
                enabled = need == null,
            )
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
            today,
            onPick = {
                draft.chooseDay(it)
                dating = false
            },
            onDismiss = { dating = false },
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

@Composable
private fun CurrencyPills(draft: ExpenseDraft, onMore: () -> Unit) {
    val codes = remember(draft.home, draft.currency) {
        listOf(draft.home, "USD", "EUR", draft.currency).distinct()
    }
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        codes.forEach { code ->
            val on = code == draft.currency
            val fill by animateColorAsState(if (on) Qashy.colors.accent else Qashy.colors.well, label = "pill")
            Pill(
                currencySymbol(code),
                fill,
                if (on) Qashy.colors.onAccent else Qashy.colors.ink,
                Modifier.selectable(on, role = Role.RadioButton) { draft.chooseCurrency(code) },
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
private fun Pill(text: String, fill: Color, ink: Color, modifier: Modifier) {
    Box(
        modifier
            .widthIn(min = 56.dp)
            .heightIn(min = 40.dp)
            .background(fill, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = ink, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Amount(draft: ExpenseDraft, today: LocalDate, onDate: () -> Unit, onCorrect: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val typed = draft.expression
            .replace("+", " + ")
            .replace("-", " \u2212 ")
            .ifEmpty { "0" }
        val size = when {
            typed.length > 16 -> 30.sp
            typed.length > 9 -> 40.sp
            else -> 56.sp
        }
        Text(
            currencySymbol(draft.currency) + typed,
            Modifier.alpha(if (draft.expression.isEmpty()) 0.4f else 1f),
            style = QashyText.number,
            fontSize = size,
            lineHeight = size * 1.15f,
            textAlign = TextAlign.Center,
        )
        if (Calculator.isSum(draft.expression)) {
            Text(
                "= " + formatMoney(draft.originalMinor.coerceAtLeast(0), draft.currency),
                style = QashyText.number,
                fontSize = 20.sp,
            )
        }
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
                    .clip(RoundedCornerShape(12.dp))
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
                .clip(RoundedCornerShape(20.dp))
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.pick_date), onClick = onDate)
                .background(Qashy.colors.well)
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

/** The categories in one row that scrolls sideways, each an icon above its name. */
@Composable
private fun CategoryChips(categories: List<Category>, selected: String?, onPick: (String) -> Unit, onNew: () -> Unit) {
    // An edited expense starts with its category in view.
    val state = rememberLazyListState(
        remember { categories.indexOfFirst { it.id == selected }.coerceAtLeast(0) },
    )
    var count by remember { mutableStateOf(categories.size) }
    LaunchedEffect(categories.size) {
        // A category made from here lands at the far end. The first ones to load are not new.
        if (count > 0 && categories.size > count) state.animateScrollToItem(categories.size - 1)
        count = categories.size
    }
    LazyRow(
        state = state,
        modifier = Modifier.bleed(20.dp).selectableGroup(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(categories, key = { _, category -> category.id }) { _, category ->
            val on = category.id == selected
            val corner by animateDpAsState(if (on) 18.dp else 26.dp, spring(dampingRatio = 0.4f), label = "corner")
            val fill by animateColorAsState(if (on) Qashy.colors.accent else Qashy.colors.well, label = "chip")
            val ink = if (on) Qashy.colors.onAccent else Qashy.colors.ink
            Column(
                Modifier
                    .width(82.dp)
                    .height(88.dp)
                    .selectable(on, role = Role.RadioButton) { onPick(category.id) }
                    .background(fill, RoundedCornerShape(corner.coerceAtLeast(0.dp))),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                LogoTile(category.logo, category.name, 40.dp, radius = 14.dp, plain = Qashy.colors.card)
                Text(
                    category.name,
                    Modifier.padding(horizontal = 6.dp),
                    color = ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        item {
            val line = Qashy.colors.line
            Column(
                Modifier
                    .width(82.dp)
                    .height(88.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .clickable(role = Role.Button, onClick = onNew)
                    .border(1.5.dp, line, RoundedCornerShape(26.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Icon(Icons.plus, contentDescription = null, Modifier.size(24.dp))
                Text(stringResource(R.string.new_category_short), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(day: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The picker counts in UTC milliseconds, which keeps a calendar day a calendar day.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = day.toEpochDay() * MILLIS_PER_DAY,
        selectableDates = remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    utcTimeMillis <= today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

                override fun isSelectableYear(year: Int) = year <= today.year
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY))) }
                    ?: onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        colors = DatePickerDefaults.colors(containerColor = Qashy.colors.sheet),
    ) {
        DatePicker(state, colors = DatePickerDefaults.colors(containerColor = Qashy.colors.sheet))
    }
}

/** The home figure as the bank charged it. */
@Composable
private fun CorrectionDialog(draft: ExpenseDraft, onDismiss: () -> Unit) {
    val amount = draft.conversion().amount
    val state = rememberTextFieldState(if (amount > 0) fromMinor(amount, draft.home).toPlainString() else "")
    val figure = state.text.toString().trim().replace(',', '.').toBigDecimalOrNull()
        ?.takeIf { it.signum() > 0 && it.precision() <= 12 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.correct_title, draft.home)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.correct_detail))
                SheetField(state, draft.home, keyboard = KeyboardType.Decimal, maxLength = 12)
            }
        },
        confirmButton = {
            TextButton(
                enabled = figure != null,
                onClick = {
                    draft.corrected = figure
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    draft.corrected = null
                    onDismiss()
                },
            ) { Text(stringResource(if (draft.corrected != null) R.string.use_rate else R.string.cancel)) }
        },
        containerColor = Qashy.colors.sheet,
    )
}
