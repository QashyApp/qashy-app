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

/** The budget sheet's answers so far. A new one, or [editing] one that is there. */
class BudgetDraft(val editing: Plan?, val currency: String, today: LocalDate, val wasOnHome: Boolean) {
    private val old = editing?.budget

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

    init {
        chooseLast(last)
    }

    /** How often saving has failed: the sheet comes back anew each time, and says so. */
    var failures by mutableIntStateOf(0)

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
        budget.firstDay?.let { first = LocalDate.ofEpochDay(it) }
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
        first = day
        chooseLast(if (last.isBefore(day)) day.plusDays(length) else last)
    }

    /** No further from the start than a backup takes: one longer would have every backup refused. */
    fun chooseLast(day: LocalDate) {
        last = minOf(day, first.plusDays(MOST_PERIOD_DAYS - 1L))
    }

    fun build(today: LocalDate, preserveHistory: Boolean): Plan {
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
}
