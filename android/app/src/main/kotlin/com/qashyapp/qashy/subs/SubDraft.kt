package com.qashyapp.qashy.subs

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.expense.Calculator
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.money.fractionDigits
import com.qashyapp.qashy.money.fromMinor
import com.qashyapp.qashy.money.plain
import com.qashyapp.qashy.money.toMinor
import java.math.BigDecimal
import java.time.LocalDate

const val MAX_REMIND_DAYS = 30
const val MAX_EVERY = 24

/** The subscription sheet's answers so far. A new one, or [editing] one that is there. */
class SubDraft(val editing: Subscription?, home: String, today: LocalDate) {
    var currency by mutableStateOf(editing?.currency ?: home)
        private set
    var expression by mutableStateOf(editing?.let { fromMinor(it.priceMinor, it.currency).plain() }.orEmpty())
        private set
    val name = TextFieldState(editing?.name.orEmpty())
    var logo by mutableStateOf(editing?.logo)
    /** Null for none picked, which saves it as uncategorized. */
    var category by mutableStateOf(editing?.categoryId?.takeIf { it != UNCATEGORIZED })

    /** A picture picked for [logo] that isn't saved yet. */
    var picture: PickedImage? = null

    /** How often saving has failed: the sheet comes back anew each time, and says so. */
    var failures by mutableIntStateOf(0)

    var cycle by mutableStateOf(editing?.cycle ?: Cycle.Month)
    var every by mutableIntStateOf(editing?.takeIf { it.cycle == Cycle.Custom }?.every ?: 2)
    var unit by mutableStateOf(editing?.takeIf { it.cycle == Cycle.Custom }?.unit ?: MONTH)

    /** When the next charge falls. A day before today says since when it has been charged. */
    var next by mutableStateOf(editing?.due ?: today)

    /** The expenses the one being edited has already paid, by their ids. */
    var paid by mutableStateOf(emptySet<String>())

    var remind by mutableStateOf(editing?.remindDays != null)
    var remindDays by mutableIntStateOf(editing?.remindDays ?: 3)
    var repeat by mutableStateOf(editing?.repeatDays != null)
    var repeatDays by mutableIntStateOf(editing?.repeatDays ?: 1)

    /** The frequency in force: the one chosen, or the first that still fits. */
    val frequency: Int? get() = repeatsFor(remindDays).let { fits -> repeatDays.takeIf { it in fits } ?: fits.firstOrNull() }

    val total: BigDecimal get() = Calculator.total(expression, fractionDigits(currency))
    val priceMinor: Long get() = toMinor(total, currency)
    val named: Boolean get() = name.text.isNotBlank() || logo != null

    /** What the dates came from: the one being edited or copied. */
    private var dated = editing

    /** Fills this new one in as [sub] is. A charge already overdue falls [today] instead. */
    fun copy(sub: Subscription, today: LocalDate) {
        currency = sub.currency
        expression = fromMinor(sub.priceMinor, sub.currency).plain()
        name.setTextAndPlaceCursorAtEnd(sub.name)
        logo = sub.logo
        category = sub.categoryId.takeIf { it != UNCATEGORIZED }
        cycle = sub.cycle
        if (cycle == Cycle.Custom) {
            every = sub.every
            unit = sub.unit
        }
        next = maxOf(sub.due, today)
        dated = sub
        remind = sub.remindDays != null
        sub.remindDays?.let { remindDays = it }
        repeat = sub.repeatDays != null
        sub.repeatDays?.let { repeatDays = it }
    }

    fun press(key: Char) {
        expression = Calculator.press(expression, key, fractionDigits(currency))
    }

    fun chooseCurrency(code: String) {
        currency = code
        expression = Calculator.fit(expression, fractionDigits(code))
    }

    private val chosenUnit get() = when (cycle) {
        Cycle.Week -> WEEK
        Cycle.Month, Cycle.Year -> MONTH
        Cycle.Custom -> unit
    }

    private val chosenEvery get() = when (cycle) {
        Cycle.Week, Cycle.Month -> 1
        Cycle.Year -> 12
        Cycle.Custom -> every
    }

    /** The day of the [index]th charge, counted from the date chosen. */
    fun charge(index: Int): LocalDate = chargeDay(next, chosenUnit, chosenEvery, index)

    /**
     * The charges before [today] that saving marks paid, when a date in the past has been chosen.
     * None for a date left as it was, or for a paused one, whose charges are skipped.
     */
    fun past(today: LocalDate): List<LocalDate> {
        if (editing?.paused == true || next == editing?.due) return emptyList()
        return generateSequence(0) { it + 1 }.map(::charge).takeWhile { it.isBefore(today) }.toList()
    }

    /** The subscription to save, or null while an answer is missing. */
    fun build(today: LocalDate): Subscription? {
        val price = priceMinor
        if (price <= 0 || !named) return null
        // Its charges keep being counted from where they were unless the dates were touched.
        // Ones to be marked paid are counted from the date chosen, which is what the sheet listed.
        val same = dated?.takeIf { it.unit == chosenUnit && it.every == chosenEvery && it.due == next && past(today).isEmpty() }
        val now = System.currentTimeMillis()
        return Subscription(
            id = editing?.id ?: Ledger.newId(),
            categoryId = category ?: UNCATEGORIZED,
            name = name.text.trim().toString(),
            logo = logo,
            currency = currency,
            priceMinor = price,
            unit = chosenUnit,
            every = chosenEvery,
            anchorDay = same?.anchorDay ?: next.toEpochDay(),
            settled = same?.settled ?: 0,
            paused = editing?.paused ?: false,
            remindDays = remindDays.takeIf { remind },
            repeatDays = frequency.takeIf { remind && repeat },
            createdAt = editing?.createdAt ?: now,
            updatedAt = now,
        )
    }
}
