package com.qashyapp.qashy.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.expense.ExpenseDraft
import com.qashyapp.qashy.money.convert
import com.qashyapp.qashy.rates.Rates
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** What one month of Home shows. */
class MonthState(
    val summary: MonthSummary,
    /** This month's expenses by day, the newest first. */
    val days: List<Pair<LocalDate, List<Expense>>>,
    val categories: Map<String, Category>,
)

/** The line at the bottom after something happened, with a way back. */
sealed interface Notice {
    val undo: suspend () -> Unit

    class Added(val amount: Long, val category: String, override val undo: suspend () -> Unit) : Notice

    class Deleted(val name: String, override val undo: suspend () -> Unit) : Notice
}

class HomeViewModel(
    private val ledger: Ledger,
    private val rates: Rates,
    opened: Flow<Boolean>,
    /** The currency totals are in. */
    val home: String,
) : ViewModel() {

    var today by mutableStateOf(LocalDate.now())
        private set

    /** The expense being added or edited, or null. */
    var draft by mutableStateOf<ExpenseDraft?>(null)
        private set

    var notice by mutableStateOf<Notice?>(null)
        private set

    /** The month Home should move to, after something was saved there. */
    var shown by mutableStateOf<YearMonth?>(null)

    private var noticeJob: Job? = null

    init {
        // Locking closes the database, and nothing read from it may linger.
        viewModelScope.launch {
            opened.drop(1).filter { !it }.collect {
                draft = null
                noticeJob?.cancel()
                notice = null
            }
        }
    }

    /** On coming back to Home: the day may have changed, and the phone may be online again. */
    fun resume() {
        today = LocalDate.now()
        if (ledger.isOpen) viewModelScope.launch { refreshRates() }
    }

    val categories = ledger.categories
    val firstDay = ledger.firstDay

    fun month(month: YearMonth, today: LocalDate, weekStart: DayOfWeek): Flow<MonthState> {
        val needed = daysNeeded(month, today, weekStart)
        return combine(
            ledger.expenses(needed.first.toEpochDay(), needed.last.toEpochDay()),
            ledger.categories,
            ledger.budgets,
        ) { expenses, categories, budgets ->
            val days = month.days()
            MonthState(
                summary = summarize(month, today, weekStart, budgets.firstOrNull(), expenses),
                days = expenses
                    .filter { LocalDate.ofEpochDay(it.day) in days }
                    .groupBy { LocalDate.ofEpochDay(it.day) }
                    .toList(),
                categories = categories.associateBy { it.id },
            )
        }
    }

    fun add() {
        today = LocalDate.now()
        draft = ExpenseDraft(null, home, today)
    }

    fun edit(expense: Expense) {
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
            val expense = draft.build(ledger, rates) ?: return@launch
            ledger.save(expense)
            shown = YearMonth.from(LocalDate.ofEpochDay(expense.day))
            if (editing == null) {
                show(
                    Notice.Added(expense.amountMinor, categoryName) {
                        ledger.delete(expense.id)
                        ledger.clean()
                    },
                )
            }
            refreshRates()
            // What an edit replaced is gone for good too.
            if (editing != null) ledger.clean()
        }
    }

    fun delete(expense: Expense, name: String) {
        viewModelScope.launch {
            // Its picture too: a clean-up before Undo would take that from under it.
            val picture = expense.logo?.takeIf { it.startsWith("image:") }?.substringAfter(':')
            val bytes = picture?.let { ledger.image(it) }
            // Gone from the database at once; only this screen keeps it, for as long as Undo shows.
            ledger.delete(expense.id)
            show(
                Notice.Deleted(name) {
                    if (picture != null && bytes != null) ledger.addImage(picture, bytes)
                    ledger.save(expense)
                },
            )
        }
    }

    fun undo() {
        val undo = notice?.undo ?: return
        noticeJob?.cancel()
        notice = null
        viewModelScope.launch { undo() }
    }

    private fun show(shown: Notice) {
        noticeJob?.cancel()
        notice = shown
        noticeJob = viewModelScope.launch {
            delay(NOTICE_MILLIS)
            notice = null
            // The way back has closed, so what was deleted goes for good.
            ledger.clean()
        }
    }

    /** Fills in the figures that were waiting for their day's rate. */
    suspend fun refreshRates() {
        try {
            fillRates()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Locking closes the database under a fetch that was still on its way.
            if (ledger.isOpen) throw error
        }
    }

    private suspend fun fillRates() {
        ledger.pendingExpenses().forEach { expense ->
            val found = rates.rate(expense.currency, home, LocalDate.ofEpochDay(expense.day)) ?: return@forEach
            val amount = convert(expense.originalMinor, expense.currency, home, found.rate)
            val rate = found.rate.toPlainString()
            if (amount == expense.amountMinor && rate == expense.rate && !found.settled) return@forEach
            // Read again: the fetch may have taken a while, and the expense may have changed.
            if (!ledger.isOpen) return
            val current = ledger.expense(expense.id)?.takeIf { it == expense } ?: return@forEach
            ledger.save(
                current.copy(
                    amountMinor = amount,
                    rate = rate,
                    ratePending = !found.settled,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    private companion object {
        const val NOTICE_MILLIS = 4_000L
    }
}
