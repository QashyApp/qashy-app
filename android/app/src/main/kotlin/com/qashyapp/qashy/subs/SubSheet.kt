package com.qashyapp.qashy.subs

import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import androidx.compose.animation.AnimatedVisibility
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.category.CategoryChips
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.expense.Keypad
import com.qashyapp.qashy.expense.TypedAmount
import com.qashyapp.qashy.logo.LogoAndName
import com.qashyapp.qashy.logo.LogoPicker
import com.qashyapp.qashy.money.MOST_MINOR
import com.qashyapp.qashy.money.convert
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.formatRounded
import com.qashyapp.qashy.money.fractionDigits
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.AmountSheetBody
import com.qashyapp.qashy.ui.CurrencyPills
import com.qashyapp.qashy.ui.CurrencySheet
import com.qashyapp.qashy.ui.DateChip
import com.qashyapp.qashy.ui.DayPicker
import com.qashyapp.qashy.ui.DeleteButton
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.SaveFailed
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SheetTitle
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.Warning
import com.qashyapp.qashy.ui.lastOf
import com.qashyapp.qashy.ui.rememberConfirm
import com.qashyapp.qashy.ui.WindowSheet
import com.qashyapp.qashy.ui.shortDate
import java.time.LocalDate
import androidx.lifecycle.compose.LifecycleResumeEffect

/** How long ago a subscription can be said to have started. */
private const val YEARS_BACK = 5L

/** What a password lock does to reminders. */
enum class LockedReminders {
    /** No password lock, so nothing to say. */
    Open,

    /** They work, from a copy kept outside the password. */
    Kept,

    /** Switched off, so there are none. */
    Off,
}

/** Adds or edits a subscription: its price, what it is, how often it comes round and its reminder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubSheet(
    draft: SubDraft,
    categories: List<Category>,
    today: LocalDate,
    rates: Rates,
    home: String,
    lock: LockedReminders,
    onNewCategory: () -> Unit,
    onSave: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var currencies by rememberSaveable { mutableStateOf(false) }
    var dating by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val category = categories.firstOrNull { it.id == draft.category }
    val confirm = rememberConfirm()
    val tooMuch by produceState(false, draft.priceMinor, draft.currency, home, today) {
        value = if (draft.currency == home || draft.priceMinor <= 0) {
            false
        } else {
            val rate = rates.kept(draft.currency, home, today)?.rate ?: rates.rate(draft.currency, home, today)?.rate
            rate != null && convert(draft.priceMinor, draft.currency, home, rate) > MOST_MINOR
        }
    }

    WindowSheet(onDismiss) { close ->
        AmountSheetBody(
            button = {
                val need = when {
                    draft.priceMinor <= 0 -> if (draft.expression.isEmpty()) R.string.need_amount else R.string.need_positive
                    tooMuch -> R.string.too_much
                    else -> null
                }
                SaveFailed(draft.failures > 0)
                SheetButton(
                    stringResource(need ?: if (draft.editing != null) R.string.save else R.string.add_sub),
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
                    TypedAmount(draft.expression, draft.currency, draft.priceMinor)
                }
            },
            keys = { keyHeight -> Keypad(fractionDigits(draft.currency), onKey = draft::press, keyHeight = keyHeight) },
            title = {
                SheetTitle(
                    stringResource(if (draft.editing == null) R.string.new_sub else R.string.edit_sub),
                    Modifier.align(Alignment.CenterHorizontally),
                    size = 17.sp,
                )
            },
            head = { CurrencyPills(home, draft.currency, draft::chooseCurrency, onMore = { currencies = true }) },
        ) { short ->
            val chips = @Composable {
                // Tapping the picked one again picks none.
                CategoryChips(
                    categories,
                    setOfNotNull(draft.category),
                    onPick = { draft.category = it.takeIf { id -> id != draft.category } },
                    onNew = onNewCategory,
                )
            }
            // Where little fits, the categories come first, as for an expense.
            if (short) chips()
            // The price at home and the day, where an expense has them.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val rate = atTodaysRate(draft, home, today, rates)
                val shown = lastOf(rate)
                AnimatedVisibility(rate != null) {
                    Text(
                        shown.orEmpty(),
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        color = Qashy.colors.muted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                DateChip(
                    draft.next,
                    today,
                    onClick = { dating = true },
                    Modifier.padding(top = 4.dp),
                    what = stringResource(R.string.next_charge),
                )
                val past = pastCharges(draft, today)
                val note = lastOf(past)
                AnimatedVisibility(past != null) {
                    Text(
                        note.orEmpty(),
                        Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp),
                        color = Qashy.colors.muted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            LogoAndName(
                draft.logo ?: category?.logo,
                draft.name,
                category?.name ?: stringResource(R.string.name_optional),
                onPickLogo = { picking = true },
            )

            Column {
                Segmented(
                    Cycle.entries,
                    draft.cycle,
                    label = {
                        stringResource(
                            when (it) {
                                Cycle.Week -> R.string.weekly
                                Cycle.Month -> R.string.monthly
                                Cycle.Year -> R.string.yearly
                                Cycle.Custom -> R.string.custom
                            },
                        )
                    },
                    onSelect = { draft.cycle = it },
                )
                AnimatedVisibility(draft.cycle == Cycle.Custom) { Every(draft, Modifier.padding(top = 10.dp)) }
            }

            Reminder(draft, lock)

            if (!short) chips()
            draft.editing?.let { saved ->
                // Here too, as a charge that is due has no swipe to pause it by.
                SheetButton(
                    stringResource(if (saved.paused) R.string.resume else R.string.pause),
                    onClick = {
                        confirm()
                        close(onPause)
                    },
                    Modifier.fillMaxWidth(),
                )
                DeleteButton { close(onDelete) }
            }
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
            draft.next,
            onPick = {
                draft.next = it
                dating = false
            },
            onDismiss = { dating = false },
            // Far enough back for any subscription, and no slip of the year adds hundreds of charges.
            first = minOf(today.minusYears(YEARS_BACK), draft.editing?.due ?: today),
        )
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

/** What a foreign price comes to now, when there is a rate to say. */
@Composable
private fun atTodaysRate(draft: SubDraft, home: String, today: LocalDate, rates: Rates): String? {
    if (draft.currency == home) return null
    val rate by produceState<java.math.BigDecimal?>(null, draft.currency, today) {
        value = rates.kept(draft.currency, home, today)?.rate
        rates.rate(draft.currency, home, today)?.let { value = it.rate }
    }
    val found = rate?.takeIf { draft.priceMinor > 0 } ?: return null
    val figure = formatRounded(convert(draft.priceMinor, draft.currency, home, found), home)
    return stringResource(R.string.about_today, figure)
}

/** What saving will add, from a day chosen in the past: or null when nothing is past. */
@Composable
private fun pastCharges(draft: SubDraft, today: LocalDate): String? {
    val past = draft.past(today)
    if (past.isEmpty()) return null
    val next = shortDate(draft.charge(past.size), today)
    val editing = draft.editing
    val new = if (editing == null) past else past.filterNot { paymentId(editing.id, it) in draft.paid }
    if (new.isEmpty()) return stringResource(R.string.next_charge_is, next)
    if (draft.priceMinor <= 0) return null
    val price = formatMoney(draft.priceMinor, draft.currency)
    if (new.size > 3) {
        return pluralStringResource(
            R.plurals.past_paid_many,
            new.size,
            new.size,
            price,
            shortDate(new.first(), today),
            shortDate(new.last(), today),
            next,
        )
    }
    val days = new.map { shortDate(it, today) }
    val listed = if (days.size == 1) {
        days.single()
    } else {
        stringResource(R.string.list_and, days.dropLast(1).joinToString(), days.last())
    }
    return stringResource(R.string.past_paid, price, listed, next)
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .held(rounded(20.dp))
            .selectable(selected, role = Role.Button, onClick = onClick)
            .pane(if (selected) Qashy.colors.accent else Qashy.colors.well, rounded(20.dp), filled = selected)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Qashy.colors.onAccent else Qashy.colors.ink,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
        )
    }
}

/** A number with a button to each side. */
@Composable
private fun Stepper(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Step("\u2212", stringResource(R.string.fewer), value > range.first) { onChange(value - 1) }
        Text(
            "$value",
            Modifier.widthIn(min = 28.dp),
            style = QashyText.number,
            fontSize = 20.sp,
            textAlign = TextAlign.Center,
        )
        Step("+", stringResource(R.string.more), value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun Step(sign: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .held(rounded(20.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .pane(Qashy.colors.well, rounded(20.dp))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(sign, color = if (enabled) Qashy.colors.ink else Qashy.colors.muted, fontWeight = FontWeight.ExtraBold)
    }
}

/** "Every 2 months", for a cycle of one's own. */
@Composable
private fun Every(draft: SubDraft, modifier: Modifier) {
    val every = stringResource(R.string.every)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = LocalTextStyle.current.merge(TextStyle(fontWeight = FontWeight.SemiBold))
    val least = remember(every, style, density) {
        with(density) { measurer.measure(every, style, maxLines = 1).size.width.toDp() }
    }
    // The word keeps its width; with large text or a narrow sheet the controls go under it.
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(every, Modifier.weight(1f).widthIn(min = least), fontWeight = FontWeight.SemiBold, maxLines = 1)
        Stepper(draft.every, 1..MAX_EVERY) { draft.every = it }
        Chip(
            pluralStringResource(if (draft.unit == WEEK) R.plurals.unit_weeks else R.plurals.unit_months, draft.every),
            selected = false,
            onClick = { draft.unit = if (draft.unit == WEEK) MONTH else WEEK },
        )
    }
}

/** The reminder's switch and, once on, how far ahead and how often. */
@Composable
private fun Reminder(draft: SubDraft, lock: LockedReminders) {
    val context = LocalContext.current
    fun mayAsk() = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    var blocked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        draft.remind = granted
        blocked = !remindersAllowed(context)
    }
    // One restored from elsewhere may want a reminder that this phone hasn't allowed. Looked at again
    // on every return, as from the phone's settings.
    LifecycleResumeEffect(draft) {
        if (draft.remind || blocked) blocked = !remindersAllowed(context)
        onPauseOrDispose {}
    }

    val off = lock == LockedReminders.Off
    val on = draft.remind && !off
    Column {
        val apart = Modifier.padding(top = 10.dp)
        SwitchRow(
            title = stringResource(R.string.remind_me),
            detail = "",
            checked = on,
            onChange = { wanted ->
                if (wanted && mayAsk()) {
                    ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    draft.remind = wanted
                    blocked = wanted && !remindersAllowed(context)
                }
            },
            enabled = !off,
        )
        AnimatedVisibility(off) { Warning(stringResource(R.string.remind_locked), apart, Icons.bellOff) }
        AnimatedVisibility(blocked && !off) {
            Warning(stringResource(R.string.remind_blocked), apart, Icons.bellOff, onClick = {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            })
        }
        AnimatedVisibility(on) {
            Column(apart, verticalArrangement = Arrangement.spacedBy(10.dp)) { ReminderTimes(draft, lock) }
        }
    }
}

/** How long before a charge to say, and whether to go on saying it. */
@Composable
private fun ReminderTimes(draft: SubDraft, lock: LockedReminders) {
    if (lock == LockedReminders.Kept) Warning(stringResource(R.string.remind_kept_outside))

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stepper(draft.remindDays, 1..MAX_REMIND_DAYS) { draft.remindDays = it }
        Text(pluralStringResource(R.plurals.days_before, draft.remindDays), fontWeight = FontWeight.SemiBold)
    }
    val frequencies = repeatsFor(draft.remindDays).ifEmpty { null }
    val shown = lastOf(frequencies).orEmpty()
    val frequency = draft.frequency.takeIf { draft.repeat }
    Column {
        Text(
            frequency?.let { stringResource(R.string.until_due, frequencyName(it)) } ?: stringResource(R.string.once_then),
            color = Qashy.colors.muted,
            fontSize = 13.sp,
        )
        AnimatedVisibility(frequencies != null) {
            Column {
                val apart = Modifier.padding(top = 10.dp)
                SwitchRow(
                    title = stringResource(R.string.repeat_alert),
                    detail = "",
                    checked = draft.repeat,
                    onChange = { draft.repeat = it },
                    apart,
                )
                AnimatedVisibility(draft.repeat) {
                    FlowRow(apart, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        shown.forEach { days ->
                            Chip(frequencyName(days), selected = days == frequency, onClick = { draft.repeatDays = days })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun frequencyName(days: Int): String = when (days) {
    1 -> stringResource(R.string.daily)
    7 -> stringResource(R.string.weekly)
    else -> stringResource(R.string.every_n_days, days)
}
