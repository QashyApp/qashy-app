package com.qashyapp.qashy.expense

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.money.convert
import com.qashyapp.qashy.money.fractionDigits
import com.qashyapp.qashy.money.fromMinor
import com.qashyapp.qashy.money.toMinor
import com.qashyapp.qashy.rates.Found
import com.qashyapp.qashy.rates.Rates
import java.math.BigDecimal
import java.time.LocalDate

/** Where a foreign expense's figure in the home currency comes from. */
enum class Source { Home, Typed, Kept, Rate, Waiting }

/** What an expense comes to in the home currency. */
data class Conversion(val amount: Long, val rate: String?, val pending: Boolean, val source: Source)

/** The add sheet's answers so far. A new one, or [editing] one that is there. */
class ExpenseDraft(val editing: Expense?, val home: String, today: LocalDate) {
    var currency by mutableStateOf(editing?.currency ?: home)
        private set
    var day by mutableStateOf(editing?.let { LocalDate.ofEpochDay(it.day) } ?: today)
        private set
    var expression by mutableStateOf(
        editing?.let { fromMinor(it.originalMinor, it.currency).plain() }.orEmpty(),
    )
        private set

    /** The home figure as typed over the rate's, to match what the bank took. */
    var corrected by mutableStateOf<BigDecimal?>(null)

    /** The rate for [currency] on [day], once looked up. */
    var found by mutableStateOf<Found?>(null)

    val name = TextFieldState(editing?.name.orEmpty())
    var logo by mutableStateOf(editing?.logo)
    var category by mutableStateOf(editing?.categoryId)

    /** A picture picked for [logo] that isn't saved yet. */
    var picture: PickedImage? = null

    val total: BigDecimal get() = Calculator.total(expression, fractionDigits(currency))
    val originalMinor: Long get() = toMinor(total, currency)

    fun press(key: Char) {
        val next = Calculator.press(expression, key, fractionDigits(currency))
        if (next == expression) return
        expression = next
        corrected = null
    }

    fun chooseCurrency(code: String) {
        if (code == currency) return
        currency = code
        // Yen has no cents to keep.
        if (fractionDigits(code) == 0 && '.' in expression) expression = total.plain()
        forgetRate()
    }

    fun chooseDay(value: LocalDate) {
        if (value == day) return
        day = value
        forgetRate()
    }

    private fun forgetRate() {
        found = null
        corrected = null
    }

    /** Nothing that decides the home figure has been touched since it was saved. */
    private val untouched: Expense?
        get() = editing?.takeIf {
            it.currency == currency && it.day == day.toEpochDay() && it.originalMinor == originalMinor
        }

    fun conversion(rate: Found? = found): Conversion {
        val typed = corrected
        val kept = untouched
        return when {
            currency == home -> Conversion(originalMinor, null, pending = false, Source.Home)
            typed != null -> Conversion(toMinor(typed, home), null, pending = false, Source.Typed)
            // A saved figure stays, unless it was waiting and the day's own rate has turned up.
            kept != null && !(kept.ratePending && rate?.settled == true) -> Conversion(
                kept.amountMinor,
                kept.rate,
                kept.ratePending,
                if (kept.rate == null && !kept.ratePending) Source.Typed else Source.Kept,
            )
            rate != null -> Conversion(
                convert(originalMinor, currency, home, rate.rate),
                rate.rate.toPlainString(),
                pending = !rate.settled,
                Source.Rate,
            )
            else -> Conversion(0, null, pending = true, Source.Waiting)
        }
    }

    /** The expense to save, or null while an answer is missing. */
    suspend fun build(ledger: Ledger, rates: Rates): Expense? {
        val categoryId = category ?: return null
        val original = originalMinor
        if (original <= 0) return null
        // Saving never waits for the network: what is on the phone will do until it answers.
        val conversion = conversion(found ?: rates.kept(currency, home, day))
        picture?.takeIf { it.id == logo }?.let { ledger.addImage(it.key, it.bytes) }
        val now = System.currentTimeMillis()
        return Expense(
            id = editing?.id ?: Ledger.newId(),
            categoryId = categoryId,
            name = name.text.trim().toString(),
            logo = logo,
            amountMinor = conversion.amount,
            currency = currency,
            originalMinor = original,
            rate = conversion.rate,
            ratePending = conversion.pending,
            day = day.toEpochDay(),
            createdAt = editing?.createdAt ?: now,
            updatedAt = now,
        )
    }

    /** "312.50" with cents, "312" without. */
    private fun BigDecimal.plain(): String =
        if (stripTrailingZeros().scale() <= 0) toBigInteger().toString() else toPlainString()
}
