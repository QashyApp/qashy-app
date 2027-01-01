package com.qashyapp.qashy.budget

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.backup.MOST_PERIOD_DAYS
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.expense.Calculator
import com.qashyapp.qashy.money.fractionDigits
import com.qashyapp.qashy.money.fromMinor
import com.qashyapp.qashy.money.plain
import com.qashyapp.qashy.money.toMinor
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.json.JSONArray
import org.json.JSONObject

/** The budget sheet's answers so far. A new one, or [editing] one that is there. */
class BudgetDraft(val editing: Plan?, currency: String, today: LocalDate, val wasOnHome: Boolean) {
    private val old = editing?.budget

    var currency by mutableStateOf(currency)
        private set
    var expression by mutableStateOf(old?.let { fromMinor(it.amountMinor, currency).plain() }.orEmpty())
        private set
    val name = TextFieldState(old?.name.orEmpty())
    var kind by mutableStateOf(old?.kind ?: BudgetKind.Month)
    var first by mutableStateOf(old?.firstDay?.let(LocalDate::ofEpochDay) ?: today)
        private set
    var last by mutableStateOf(old?.lastDay?.let(LocalDate::ofEpochDay) ?: today.plusDays(13))
        private set
    var repeats by mutableStateOf(old?.repeats ?: false)
    var limited by mutableStateOf(editing?.categories?.isNotEmpty() == true)
    var categories by mutableStateOf(editing?.categories.orEmpty())
    var carries by mutableStateOf(old?.carryFrom != null)
    var onHome by mutableStateOf(wasOnHome)

    /** Whether the days were chosen rather than left to follow today. */
    private var firstPicked = old?.firstDay != null
    private var lastPicked = old?.lastDay != null
    private var current = today

    init {
        placeLast(last)
    }

    /** How often saving has failed: the sheet comes back anew each time, and says so. */
    var failures by mutableIntStateOf(0)

    fun toJson(): String = JSONObject()
        .putOpt("edit", editing?.budget?.id)
        .putOpt("at", editing?.budget?.updatedAt)
        .putOpt("cats", editing?.categories?.hashCode())
        .putOpt("lims", editing?.limits?.toSet()?.hashCode())
        .put("home", currency)
        .put("expression", expression)
        .put("name", name.text.toString())
        .put("kind", kind.name)
        .put("first", first.toString())
        .put("last", last.toString())
        .put("firstPicked", firstPicked)
        .put("lastPicked", lastPicked)
        .put("repeats", repeats)
        .put("limited", limited)
        .put("categories", JSONArray(categories.toList()))
        .put("carries", carries)
        .put("onHome", onHome)
        .put("wasOnHome", wasOnHome)
        .toString()

    /**
     * False when this edits a plan, which a home-currency change drops rather than re-values.
     * Categories and limits can change without touching the budget row's updatedAt, so [toJson]
     * keeps their fingerprints too.
     */
    fun changeCurrency(value: String): Boolean {
        if (value == currency) return true
        if (editing != null) return false
        currency = value
        return true
    }

    val amountMinor: Long
        get() = toMinor(Calculator.total(expression, fractionDigits(currency)), currency)

    /** Only what comes round again has anywhere to carry to. */
    val canCarry: Boolean get() = kind != BudgetKind.Custom || repeats

    /** What it counts: nothing picked means everything. */
    val counted: Set<String> get() = if (limited) categories else emptySet()

    /** Fills this new one in as [plan] is, but for a span that is over: that starts again [today]. */
    fun copy(plan: Plan, today: LocalDate) {
        val budget = plan.budget
        expression = fromMinor(budget.amountMinor, currency).plain()
        name.setTextAndPlaceCursorAtEnd(budget.name)
        kind = budget.kind
        budget.firstDay?.let {
            first = LocalDate.ofEpochDay(it)
            firstPicked = true
        }
        budget.lastDay?.let { chooseLast(LocalDate.ofEpochDay(it)) }
        repeats = budget.repeats
        if (budget.isOver(today)) chooseFirst(today)
        limited = plan.categories.isNotEmpty()
        categories = plan.categories
        carries = budget.carryFrom != null
    }

    fun press(key: Char) {
        expression = Calculator.press(expression, key, fractionDigits(currency))
    }

    fun toggle(category: String) {
        categories = if (category in categories) categories - category else categories + category
    }

    /** A start past the end moves the end along with it, keeping the length. */
    fun chooseFirst(day: LocalDate) {
        val length = ChronoUnit.DAYS.between(first, last)
        val moved = last.isBefore(day)
        val before = last
        first = day
        firstPicked = true
        placeLast(if (moved) day.plusDays(length) else last)
        if (moved || last != before) lastPicked = true
    }

    /** No further from the start than a backup takes: one longer would have every backup refused. */
    fun chooseLast(day: LocalDate) {
        placeLast(day)
        lastPicked = true
    }

    private fun placeLast(day: LocalDate) {
        last = minOf(day, first.plusDays(MOST_PERIOD_DAYS - 1L))
    }

    /** Moves the untouched new dates onto [today], as the day turns while its sheet is open. */
    fun follow(today: LocalDate) {
        if (today == current) return
        current = today
        followDates(today)
    }

    private fun followDates(today: LocalDate) {
        if (!firstPicked) first = today
        if (!lastPicked) placeLast(today.plusDays(13))
        if (last.isBefore(first)) placeLast(first.plusDays(13))
    }

    fun build(today: LocalDate, preserveHistory: Boolean): Plan {
        follow(today)
        val now = System.currentTimeMillis()
        val custom = kind == BudgetKind.Custom
        val budget = Budget(
            id = old?.id ?: Ledger.newId(),
            amountMinor = amountMinor,
            period = kind.stored,
            createdAt = old?.createdAt ?: now,
            updatedAt = now,
            name = name.text.trim().toString(),
            firstDay = first.toEpochDay().takeIf { custom },
            lastDay = last.toEpochDay().takeIf { custom },
            repeats = custom && repeats,
        )
        return revise(editing, budget, counted, carries && canCarry, today, preserveHistory)
    }

    companion object {
        /**
         * The sheet from saved state. An edit only comes back while the plan is still the same
         * version in the same home currency, with the same categories and past amounts.
         */
        internal fun restore(json: String, editing: Plan?, currency: String, today: LocalDate): BudgetDraft? = runCatching {
            val o = JSONObject(json)
            val id = o.optString("edit").takeIf { it.isNotEmpty() }
            val base = if (id != null) {
                val old = checkNotNull(editing)
                check(old.budget.id == id && old.budget.updatedAt == o.getLong("at"))
                check(o.optString("home") == currency)
                check(old.categories.hashCode() == o.getInt("cats"))
                check(old.limits.toSet().hashCode() == o.getInt("lims"))
                old
            } else {
                null
            }
            val draft = BudgetDraft(base, currency, today, o.getBoolean("wasOnHome"))
            draft.expression = o.getString("expression")
            draft.name.setTextAndPlaceCursorAtEnd(o.getString("name"))
            draft.kind = enumValueOf(o.getString("kind"))
            draft.first = LocalDate.parse(o.getString("first"))
            draft.last = LocalDate.parse(o.getString("last"))
            draft.firstPicked = o.getBoolean("firstPicked")
            draft.lastPicked = o.getBoolean("lastPicked")
            draft.repeats = o.getBoolean("repeats")
            draft.limited = o.getBoolean("limited")
            draft.categories = o.getJSONArray("categories").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
            draft.carries = o.getBoolean("carries")
            draft.onHome = o.getBoolean("onHome")
            draft.failures = 0
            draft.followDates(today)
            draft.current = today
            draft
        }.getOrNull()
    }
}
