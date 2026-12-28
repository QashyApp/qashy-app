package com.qashyapp.qashy.budget

import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.bleed
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import com.qashyapp.qashy.ui.BottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.category.CategoryChips
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.expense.Keypad
import com.qashyapp.qashy.expense.TypedAmount
import com.qashyapp.qashy.money.fractionDigits
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.AmountSheetBody
import com.qashyapp.qashy.ui.DayPicker
import com.qashyapp.qashy.ui.DeleteButton
import com.qashyapp.qashy.ui.SaveFailed
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SheetField
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.rememberConfirm
import com.qashyapp.qashy.ui.rememberSheetCloser
import com.qashyapp.qashy.ui.shortDate
import java.time.LocalDate

/**
 * Adds or edits a budget: the amount from the calculator, how often it comes round, and optionally
 * a name, the categories it counts and whether what is left carries over.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetSheet(
    draft: BudgetDraft,
    categories: List<Category>,
    today: LocalDate,
    offerHome: Boolean,
    onNewCategory: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheet)
    val confirm = rememberConfirm()

    BottomSheet(onDismiss, sheet) {
        AmountSheetBody(
            button = {
                val need = when {
                    draft.amountMinor <= 0 ->
                        if (draft.expression.isEmpty()) R.string.need_amount else R.string.need_positive
                    draft.limited && draft.categories.isEmpty() -> R.string.need_category
                    else -> null
                }
                SaveFailed(draft.failures > 0)
                SheetButton(
                    stringResource(need ?: if (draft.editing != null) R.string.save else R.string.create_budget),
                    onClick = {
                        confirm()
                        close(onSave)
                    },
                    Modifier.fillMaxWidth(),
                    filled = true,
                    enabled = need == null,
                )
            },
            amount = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    TypedAmount(draft.expression, draft.currency, draft.amountMinor)
                }
            },
            keys = { keyHeight -> Keypad(fractionDigits(draft.currency), onKey = draft::press, keyHeight = keyHeight) },
        ) { short ->
            val counted = @Composable { Counted(draft, categories, onNewCategory) }
            // Where little fits, the categories come first, as for an expense.
            if (short) counted()
            val derived = budgetTitle("", draft.counted, draft.kind, categories)
            SheetField(draft.name, stringResource(R.string.name_hint, derived))
            // Each brings the gap above it, so that one that comes or goes takes its gap along.
            Column {
                val apart = Modifier.padding(top = 10.dp)
                Segmented(
                    options = BudgetKind.entries,
                    selected = draft.kind,
                    label = {
                        stringResource(
                            when (it) {
                                BudgetKind.Week -> R.string.period_week
                                BudgetKind.Month -> R.string.period_month
                                BudgetKind.Custom -> R.string.custom
                            },
                        )
                    },
                    onSelect = { draft.kind = it },
                )
                AnimatedVisibility(draft.kind == BudgetKind.Custom) {
                    Column(apart, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DateField(R.string.starts_on, draft.first, today, Modifier.weight(1f)) { picking = true }
                            DateField(R.string.ends_on, draft.last, today, Modifier.weight(1f)) { picking = false }
                        }
                        SwitchRow(stringResource(R.string.repeats), "", draft.repeats, { draft.repeats = it })
                    }
                }
                val finished = draft.editing?.budget?.isOver(today) == true
                if (offerHome && !finished) {
                    SwitchRow(
                        stringResource(R.string.show_on_home),
                        "",
                        draft.onHome,
                        { draft.onHome = it },
                        apart,
                        // Another budget takes its place; there is no showing none.
                        enabled = !draft.wasOnHome,
                    )
                }
                if (!short) Box(apart) { counted() }
                AnimatedVisibility(draft.canCarry) {
                    SwitchRow(
                        stringResource(R.string.carry_over),
                        stringResource(R.string.carry_over_detail),
                        draft.carries,
                        { draft.carries = it },
                        apart,
                    )
                }
            }
            if (draft.editing != null) DeleteButton { close(onDelete) }
        }
    }

    picking?.let { first ->
        DayPicker(
            if (first) draft.first else draft.last,
            onPick = {
                if (first) draft.chooseFirst(it) else draft.chooseLast(it)
                picking = null
            },
            onDismiss = { picking = null },
            first = draft.first.takeIf { !first },
        )
    }
}

/** Which categories it counts, once it is not all of them. */
@Composable
private fun Counted(draft: BudgetDraft, categories: List<Category>, onNewCategory: () -> Unit) {
    // Switched on by hand, the categories are brought to where they can be seen.
    var asked by remember { mutableStateOf(false) }
    Column {
        SwitchRow(stringResource(R.string.only_some), "", draft.limited, {
            draft.limited = it
            asked = true
        })
        // As wide as the sheet, so that the chips aren't cut at its padding while they grow.
        AnimatedVisibility(draft.limited, Modifier.bleed(20.dp)) {
            val place = remember { BringIntoViewRequester() }
            val grown = transition.currentState == EnterExitState.Visible
            LaunchedEffect(grown) { if (grown && asked) place.bringIntoView() }
            Box(Modifier.bringIntoViewRequester(place).padding(start = 20.dp, end = 20.dp, top = 10.dp)) {
                CategoryChips(categories, draft.categories, onPick = draft::toggle, onNew = onNewCategory, multiple = true)
            }
        }
    }
}

@Composable
private fun DateField(label: Int, day: LocalDate, today: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 56.dp)
            .held(rounded(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .pane(Qashy.colors.well, rounded(16.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(label), color = Qashy.colors.muted, fontSize = 12.sp)
        Text(shortDate(day, today), fontWeight = FontWeight.Bold)
    }
}
