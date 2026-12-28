package com.qashyapp.qashy.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.budget.Spending
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.budget.chosen
import com.qashyapp.qashy.budget.days
import com.qashyapp.qashy.budget.isOver
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.expense.ExpenseDraft
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.money.addCapped
import com.qashyapp.qashy.ui.write
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.rates.fillPending
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.Notices
import com.qashyapp.qashy.ui.dropNotice
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The day of the oldest expense, if there is one. Apart from "not read yet". */
class FirstDay(val day: Long?)

/** What one month of Home shows. */
class MonthState(
    val summary: MonthSummary,
    /** The budget [summary] is about. */
    val plan: Plan?,
    /** This month's expenses by day, the newest first. */
    val days: List<Pair<LocalDate, List<Expense>>>,
    val categories: List<Category>,
    /** Where the month went: the categories it spent the most in. */
    val spending: List<Pair<Category, Long>>,
    /** How the budgets stand for this month: those still running now, the monthly ones once it is over. */
    val budgets: List<Pair<Plan, Standing>>,
    /** How many expenses the big figure leaves out, for want of any rate. */
    val unpriced: Int,
)

/** How many categories "By category" shows. */
private const val TOP_CATEGORIES = 4

/** The categories that took the most of [expenses], the largest first. */
internal fun topCategories(expenses: List<Expense>, categories: List<Category>): List<Pair<Category, Long>> {
    val byId = categories.associateBy { it.id }
    return expenses.groupBy { it.categoryId }
        .mapNotNull { (id, of) -> byId[id]?.let { it to of.fold(0L) { sum, expense -> addCapped(sum, expense.amountMinor) } } }
        .filter { it.second > 0 }
        .sortedWith(compareByDescending<Pair<Category, Long>> { it.second }.thenBy { it.first.position })
        .take(TOP_CATEGORIES)
}

/**
 * How many of a month's [expenses] have no home amount yet, as there has never been a rate for them.
 * Where the big figure is what a budget has [left], only those it counts.
 */
internal fun unpriced(expenses: List<Expense>, left: Standing?, only: Set<String>): Int = expenses.count {
    it.ratePending && it.rate == null &&
        (left == null || LocalDate.ofEpochDay(it.day) in left.period && (only.isEmpty() || it.categoryId in only))
}

class HomeViewModel(
    private val ledger: Ledger,
    private val rates: Rates,
    private val settings: SettingsStore,
    opened: Flow<Boolean>,
    /** The currency totals are in. */
    val home: String,
) : ViewModel() {

    var today by mutableStateOf(LocalDate.now())
        private set

    /** The expense being added or edited, or null. */
    var draft by mutableStateOf<ExpenseDraft?>(null)
        private set

    val notices = Notices(viewModelScope) { ledger.clean() }

    /** Whether Home's blocks are being moved about. */
    var arranging by mutableStateOf(false)

    /** The month Home should move to, after something was saved there. */
    var shown by mutableStateOf<YearMonth?>(null)

    /** A new expense starts with this category. */
    private var lastCategory: String? = null

    init {
        viewModelScope.launch {
            ledger.lastCategory.collect { last ->
                lastCategory = last
                // A sheet opened before this was known still gets it.
                draft?.takeIf { it.editing == null && it.category == null }?.category = last
            }
        }
        // Locking closes the database, and nothing read from it may linger.
        viewModelScope.launch {
            opened.drop(1).filter { !it }.collect {
                draft = null
                arranging = false
                notices.clear()
            }
        }
    }

    /** On coming back to Home: the day may have changed, and the phone may be online again. */
    fun resume() {
        today = LocalDate.now()
        if (ledger.isOpen) viewModelScope.launch { refreshRates() }
    }

    val categories = ledger.categories
    val firstDay = ledger.firstDay.map(::FirstDay)
    /** Every expense, newest first: what a search looks through. */
    val everything = ledger.expenses(Long.MIN_VALUE, Long.MAX_VALUE)

    fun month(month: YearMonth, today: LocalDate, weekStart: DayOfWeek): Flow<MonthState> {
        val days = month.days()
        return combine(
            ledger.expenses(days.first.toEpochDay(), days.last.toEpochDay()),
            ledger.categories,
            ledger.budgets,
            ledger.totals,
            settings.settings.map { it.homeBudget }.distinctUntilChanged(),
        ) { expenses, categories, budgets, totals, default ->
            val plan = budgets.chosen(default, today)
            val spending = Spending(totals)
            // A budget that has ended says nothing about now, and still says how an earlier month went.
            val spoken = budgets.filterNot { month == YearMonth.from(today) && it.budget.isOver(today) }
            val summary = summarize(month, today, weekStart, plan, spending)
            MonthState(
                summary = summary,
                plan = plan,
                days = expenses.groupBy { LocalDate.ofEpochDay(it.day) }.toList(),
                categories = categories,
                spending = topCategories(expenses, categories),
                budgets = spoken.mapNotNull { budget ->
                    budget.standingFor(month, today, weekStart, spending)?.let { budget to it }
                },
                unpriced = unpriced(
                    expenses,
                    left = summary.standing.takeIf { month == YearMonth.from(today) },
                    only = plan?.categories.orEmpty(),
                ),
            )
        }
    }

    fun add() {
        today = LocalDate.now()
        draft = ExpenseDraft(null, home, today).apply { category = lastCategory }
    }

    fun edit(expense: Expense) {
        today = LocalDate.now()
        draft = ExpenseDraft(expense, home, today)
    }

    fun close() {
        draft = null
    }

    fun save(draft: ExpenseDraft, categoryName: String) {
        if (this.draft !== draft) return
        this.draft = null
        viewModelScope.launch {
            val editing = draft.editing
            val expense = try {
                // The button lets nothing else through than an amount too large at a rate found only now.
                val built = draft.build(rates) ?: return@launch notices.show(Notice(R.string.too_much))
                ledger.save(built, draft.picture?.takeIf { it.id == built.logo })
                built
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // The sheet comes back with everything in it. A lock that closed the records clears it.
                if (ledger.isOpen) {
                    if (this@HomeViewModel.draft == null) {
                        this@HomeViewModel.draft = draft.apply { failures++ }
                    } else {
                        // Another is being typed by now, and stays.
                        notices.show(Notice(R.string.failed))
                    }
                }
                return@launch
            }
            if (editing == null) {
                added(expense, categoryName)
            } else {
                dropNotice(expense.id)
                shown = YearMonth.from(LocalDate.ofEpochDay(expense.day))
            }
            refreshRates()
            // What an edit replaced is gone for good too.
            if (editing != null) ledger.clean()
        }
    }

    /** The same expense again, dated today and at today's rate, as if typed in anew. */
    fun duplicate(expense: Expense, categoryName: String) {
        today = LocalDate.now()
        val again = ExpenseDraft(null, home, today).apply { copy(expense) }
        viewModelScope.write(ledger, notices) {
            // Only an amount too large at today's rate leaves nothing to save.
            val new = again.build(rates) ?: return@write notices.show(Notice(R.string.too_much))
            ledger.save(new)
            added(new, categoryName)
            refreshRates()
        }
    }

    /** Shows the month it went into, and says so, with a way back. */
    private fun added(expense: Expense, categoryName: String) {
        shown = YearMonth.from(LocalDate.ofEpochDay(expense.day))
        // Without any rate yet there is no home figure, so the one paid is said.
        val amount = if (expense.ratePending && expense.amountMinor == 0L) {
            formatMoney(expense.originalMinor, expense.currency)
        } else {
            formatMoney(expense.amountMinor, home)
        }
        notices.show(
            Notice(R.string.added_to, amount, categoryName, about = setOf(expense.id), undo = { ledger.delete(expense.id) }),
        )
    }

    fun delete(expense: Expense, name: String) {
        viewModelScope.write(ledger, notices) {
            // Its picture too: a clean-up before Undo would take that from under it.
            val picture = expense.logo?.takeIf { it.startsWith("image:") }?.substringAfter(':')
            val kept = picture?.let { id -> ledger.image(id)?.let { PickedImage("image:$id", it) } }
            // Gone from the database at once; only this screen keeps it, for as long as Undo shows.
            ledger.delete(expense.id)
            notices.show(Notice(R.string.deleted, name, undo = { ledger.save(expense, kept) }))
        }
    }

    suspend fun refreshRates() = rates.fillPending(ledger, home)
}
