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
import java.util.Currency
import org.json.JSONObject

const val MAX_REMIND_DAYS = 30
const val MAX_EVERY = 24
/** Far past any span the sheet would add, and small enough that saving stays a short write. */
private const val MOST_PAST = 10_000

/** The subscription sheet's answers so far. A new one, or [editing] one that is there. */
class SubDraft(val editing: Subscription?, home: String, today: LocalDate) {
    internal var home = home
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

    /** The date chosen or copied, or the edited one's. Null while a new one follows today. */
    private var chosen by mutableStateOf(editing?.due)

    /** The latest today, for a new one whose date was not chosen. */
    private var current by mutableStateOf(today)

    /** When the next charge falls. A day before today says since when it has been charged. */
    var next: LocalDate
        get() = chosen ?: current
        set(value) {
            chosen = value
        }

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

    /** What the dates came from: the one being edited or copied. */
    internal var dated = editing

    /** False when this edits a record, which a home-currency change drops rather than re-values. */
    fun changeHome(value: String): Boolean {
        if (value == home) return true
        if (editing != null) return false
        home = value
        return true
    }

    fun toJson(): String {
        val dropped = picture != null && logo == picture?.id
        val o = JSONObject()
            .putOpt("edit", editing?.id)
            .putOpt("at", editing?.updatedAt)
            .put("home", home)
            .put("currency", currency)
            .put("expression", expression)
            .put("name", name.text.toString())
            .putOpt("logo", if (dropped) null else logo)
            .put("dropped", dropped)
            .putOpt("category", category)
            .put("cycle", cycle.name)
            .put("every", every)
            .put("unit", unit)
            .putOpt("chosen", chosen?.toString())
            .put("remind", remind)
            .put("remindDays", remindDays)
            .put("repeat", repeat)
            .put("repeatDays", repeatDays)
        if (editing == null) dated?.let {
            o.put("dunit", it.unit).put("devery", it.every).put("danchor", it.anchorDay).put("dsettled", it.settled)
            o.putOpt("dlogo", it.logo)
        }
        return o.toString()
    }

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

    /** Moves an untouched new one onto [today], as the day turns while its sheet is open. */
    fun follow(today: LocalDate) {
        if (chosen != null || today == current) return
        current = today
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
        val anchor = chosen ?: today
        if (editing?.paused == true || anchor == editing?.due) return emptyList()
        val unit = chosenUnit
        val every = chosenEvery
        return generateSequence(0) { it + 1 }
            .map { chargeDay(anchor, unit, every, it) }
            .takeWhile { it.isBefore(today) }
            .take(MOST_PAST)
            .toList()
    }

    companion object {
        /**
         * The sheet from saved state. An edit only comes back while the record is still the same
         * version in the same home currency; deleted, changed or re-valued, it is let go.
         */
        internal fun restore(json: String, editing: Subscription?, home: String, today: LocalDate): SubDraft? = runCatching {
            val o = JSONObject(json)
            val currency = o.getString("currency")
            Currency.getInstance(currency)
            val id = o.optString("edit").takeIf { it.isNotEmpty() }
            val base = if (id != null) {
                val old = checkNotNull(editing)
                check(old.id == id && old.updatedAt == o.getLong("at"))
                check(o.optString("home") == home)
                old
            } else {
                null
            }
            val from = base ?: if (o.has("dunit")) {
                Subscription(
                    id = "", categoryId = "", name = "", logo = o.optString("dlogo").takeIf { it.isNotEmpty() },
                    currency = currency, priceMinor = 0, unit = o.getString("dunit"),
                    every = o.getInt("devery"), anchorDay = o.getLong("danchor"), settled = o.getInt("dsettled"),
                    paused = false, remindDays = null, repeatDays = null, createdAt = 0, updatedAt = 0,
                )
            } else {
                null
            }
            val draft = SubDraft(base, home, today)
            draft.dated = from
            draft.currency = currency
            draft.expression = o.getString("expression")
            draft.name.setTextAndPlaceCursorAtEnd(o.getString("name"))
            val dropped = o.optBoolean("dropped", false)
            val raw = if (dropped) (base ?: from)?.logo else o.optString("logo").takeIf { it.isNotEmpty() }
            draft.logo = raw?.takeUnless { it.startsWith("image:") && it != base?.logo && it != from?.logo }
            draft.category = o.optString("category").takeIf { it.isNotEmpty() }
            draft.cycle = enumValueOf(o.getString("cycle"))
            draft.every = o.getInt("every").also { check(it > 0) }
            draft.unit = o.getString("unit").also { check(it == WEEK || it == MONTH) }
            draft.chosen = o.optString("chosen").takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
                ?: base?.let { it.due }
            draft.current = today
            draft.remind = o.getBoolean("remind")
            draft.remindDays = o.getInt("remindDays").also { check(it >= 0) }
            draft.repeat = o.getBoolean("repeat")
            draft.repeatDays = o.getInt("repeatDays").also { check(it > 0) }
            draft.picture = null
            draft.failures = 0
            draft
        }.getOrNull()
    }

    /** The subscription to save, or null while an answer is missing. */
    fun build(today: LocalDate): Subscription? {
        follow(today)
        val price = priceMinor
        if (price <= 0) return null
        // Its charges keep being counted from where they were unless the dates were touched.
        // Ones to be marked paid are counted from the date chosen, which is what the sheet listed.
        val anchor = chosen ?: today
        val same = dated?.takeIf { it.unit == chosenUnit && it.every == chosenEvery && it.due == anchor && past(today).isEmpty() }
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
            anchorDay = same?.anchorDay ?: anchor.toEpochDay(),
            settled = same?.settled ?: 0,
            paused = editing?.paused ?: false,
            remindDays = remindDays.takeIf { remind },
            repeatDays = frequency.takeIf { remind && repeat },
            createdAt = editing?.createdAt ?: now,
            updatedAt = now,
        )
    }
}
