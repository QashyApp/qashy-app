package com.qashyapp.qashy.expense

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.money.MOST_MINOR
import com.qashyapp.qashy.money.convert
import com.qashyapp.qashy.money.fractionDigits
import com.qashyapp.qashy.money.fromMinor
import com.qashyapp.qashy.money.plain
import com.qashyapp.qashy.money.toMinor
import com.qashyapp.qashy.rates.Found
import com.qashyapp.qashy.rates.Rates
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency
import org.json.JSONObject

/** Where a foreign expense's figure in the home currency comes from. */
enum class Source { Home, Typed, Kept, Rate, Waiting }

/** What an expense comes to in the home currency. */
data class Conversion(val amount: Long, val rate: String?, val pending: Boolean, val source: Source)

/**
 * What a correction as typed comes to in [home]'s smallest unit, which is what gets saved: zero for
 * one too small for the currency, and null where it is no amount at all.
 */
fun typedMinor(text: String, home: String): Long? =
    pointed(text.trim(), fractionDigits(home)).toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.let { toMinor(it, home) }

/** Thousands marked the same way throughout, as in 1,250 or 1.250.000. */
private val THOUSANDS = Regex("[1-9]\\d{0,2}([.,])\\d{3}(\\1\\d{3})*")

/** [typed] with a point before its decimals and nothing between its thousands, whichever way it writes them. */
private fun pointed(typed: String, decimals: Int): String {
    val last = typed.lastIndexOfAny(charArrayOf('.', ','))
    val whole = typed.take(maxOf(last, 0))
    return when {
        // 1,250.50 or 1.250,50: the mark that comes last is the decimal one.
        THOUSANDS.matches(whole) && typed[last] !in whole -> whole.filter(Char::isDigit) + "." + typed.drop(last + 1)
        // 1,250 alone is thousands, as Qashy writes them. A point alone never is, nor is a comma
        // where a currency has three decimals.
        '.' !in typed && THOUSANDS.matches(typed) && (decimals < 3 || typed.count { it == ',' } > 1) -> typed.replace(",", "")
        else -> typed.replace(',', '.')
    }
}

/** The add sheet's answers so far. A new one, or [editing] one that is there. */
class ExpenseDraft(val editing: Expense?, home: String, today: LocalDate) {
    var home by mutableStateOf(home)
        private set
    var currency by mutableStateOf(editing?.currency ?: home)
        private set

    /** The date picked by hand, or the edited expense's own. Null while a new one follows today. */
    private var chosen by mutableStateOf(editing?.let { LocalDate.ofEpochDay(it.day) })

    /** The latest today, for a new one whose date was not picked. */
    private var current by mutableStateOf(today)

    val day: LocalDate get() = chosen ?: current

    /** False when this edits a record, which a home-currency change drops rather than re-values. */
    fun changeHome(value: String): Boolean {
        if (value == home) return true
        if (editing != null) return false
        home = value
        found = null
        corrected = null
        byRate = false
        return true
    }

    fun toJson(): String {
        val dropped = picture != null && logo == picture?.id
        return JSONObject()
            .putOpt("edit", editing?.id)
            .putOpt("at", editing?.updatedAt)
            .put("home", home)
            .put("currency", currency)
            .putOpt("chosen", chosen?.toString())
            .put("expression", expression)
            .putOpt("corrected", corrected?.toPlainString())
            .put("byRate", byRate)
            .put("name", name.text.toString())
            .putOpt("logo", if (dropped) null else logo)
            .put("dropped", dropped)
            .putOpt("category", category)
            .toString()
    }
    var expression by mutableStateOf(
        editing?.let { fromMinor(it.originalMinor, it.currency).plain() }.orEmpty(),
    )
        private set

    /** The home figure as typed over the rate's, to match what the bank took. */
    var corrected by mutableStateOf<BigDecimal?>(null)

    /** The saved figure was typed, and the rate's is wanted instead. */
    private var byRate by mutableStateOf(false)

    /** The rate for [currency] on [day], once looked up. */
    var found by mutableStateOf<Found?>(null)

    val name = TextFieldState(editing?.name.orEmpty())
    var logo by mutableStateOf(editing?.logo)
    /** Null for none picked, which saves it as uncategorized. */
    var category by mutableStateOf(editing?.categoryId?.takeIf { it != UNCATEGORIZED })

    /** A picture picked for [logo] that isn't saved yet. */
    var picture: PickedImage? = null

    /** How often saving has failed: the sheet comes back anew each time, and says so. */
    var failures by mutableIntStateOf(0)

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
        expression = Calculator.fit(expression, fractionDigits(code))
        forgetRate()
    }

    fun chooseDay(value: LocalDate) {
        val changed = value != day
        chosen = value
        // The rate is the day's own. What the bank took, typed in by hand, stays as typed.
        if (changed) found = null
    }

    /** Moves an untouched new one onto [today], as the day turns while its sheet is open. */
    fun follow(today: LocalDate) {
        if (chosen != null || today == current) return
        current = today
        found = null
    }

    /** Starts this new one as [expense] over again: all of it but the date, which stays today. */
    fun copy(expense: Expense) {
        currency = expense.currency
        expression = fromMinor(expense.originalMinor, expense.currency).plain()
        name.setTextAndPlaceCursorAtEnd(expense.name)
        logo = expense.logo
        category = expense.categoryId.takeIf { it != UNCATEGORIZED }
        chosen = day
    }

    /** Lets go of a figure that was typed, now or before it was saved. */
    fun useRate() {
        corrected = null
        byRate = true
    }

    private fun forgetRate() {
        found = null
        corrected = null
    }

    /** Nothing that decides the home figure has been touched since it was saved. One typed by hand has no day. */
    private val untouched: Expense?
        get() = editing?.takeIf {
            val typed = it.rate == null && !it.ratePending
            it.currency == currency && it.originalMinor == originalMinor && (typed || it.day == day.toEpochDay())
        }

    fun conversion(rate: Found? = found): Conversion {
        val typed = corrected
        val kept = untouched
        val keptTyped = kept != null && kept.rate == null && !kept.ratePending
        return when {
            currency == home -> Conversion(originalMinor, null, pending = false, Source.Home)
            typed != null -> Conversion(toMinor(typed, home), null, pending = false, Source.Typed)
            // A saved figure stays, unless it was waiting and the day's own rate has turned up.
            kept != null && !(keptTyped && byRate) && !(kept.ratePending && rate?.settled == true) -> Conversion(
                kept.amountMinor,
                kept.rate,
                kept.ratePending,
                if (keptTyped) Source.Typed else Source.Kept,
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

    companion object {
        /**
         * The sheet from saved state. An edit only comes back while the record is still the same
         * version in the same home currency; deleted, changed or re-valued, it is let go.
         */
        internal fun restore(json: String, editing: Expense?, home: String, today: LocalDate): ExpenseDraft? = runCatching {
            val o = JSONObject(json)
            val currency = o.getString("currency")
            Currency.getInstance(currency)
            val id = o.optString("edit").takeIf { it.isNotEmpty() }
            val base = if (id != null) {
                val old = checkNotNull(editing)
                check(old.id == id && old.updatedAt == o.getLong("at"))
                old
            } else {
                null
            }
            val savedHome = o.optString("home").ifEmpty { home }
            val draft = ExpenseDraft(base, savedHome, today)
            draft.currency = currency
            draft.expression = o.getString("expression")
            draft.chosen = o.optString("chosen").takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
                ?: base?.let { LocalDate.ofEpochDay(it.day) }
            draft.current = today
            draft.corrected = o.optString("corrected").takeIf { it.isNotEmpty() }?.let { BigDecimal(it) }
            draft.byRate = o.getBoolean("byRate")
            draft.name.setTextAndPlaceCursorAtEnd(o.getString("name"))
            val dropped = o.optBoolean("dropped", false)
            val raw = if (dropped) base?.logo else o.optString("logo").takeIf { it.isNotEmpty() }
            // A picture id no record or saved picture stands behind must never be shown or saved.
            draft.logo = raw?.takeUnless { it.startsWith("image:") && it != base?.logo }
            draft.category = o.optString("category").takeIf { it.isNotEmpty() }
            draft.picture = null
            draft.found = null
            draft.failures = 0
            // A changed home drops edits and clears a new draft's typed home figure (it was in
            // the old home currency); check() makes restore return null instead of throwing.
            check(draft.changeHome(home))
            draft
        }.getOrNull()
    }

    /** The expense to save, or null while an answer is missing. */
    suspend fun build(rates: Rates, today: LocalDate = current): Expense? {
        follow(today)
        val categoryId = category ?: UNCATEGORIZED
        val original = originalMinor
        if (original <= 0) return null
        // Saving never waits for the network: what is on the phone will do until it answers.
        val conversion = conversion(found ?: rates.kept(currency, home, day))
        if (conversion.amount > MOST_MINOR) return null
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
            // An edit doesn't change what it paid.
            subscriptionId = editing?.subscriptionId,
        )
    }
}
