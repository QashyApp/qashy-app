package com.qashyapp.qashy.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SHARED_HISTORY
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.Notices
import com.qashyapp.qashy.ui.write
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** One budget on the Budget tab. */
class BudgetRow(val plan: Plan, val standing: Standing, val onHome: Boolean)

class BudgetViewModel(
    private val ledger: Ledger,
    private val settings: SettingsStore,
    opened: Flow<Boolean>,
    /** The currency totals are in. */
    val currency: String,
) : ViewModel() {

    var today by mutableStateOf(LocalDate.now())
        private set

    /** The budget being added or edited, or null. */
    var draft by mutableStateOf<BudgetDraft?>(null)
        private set

    val notices = Notices(viewModelScope) { ledger.clean() }

    /** Whether any budget is still running, so that a new one would have another to take Home from. */
    val anyRunning: Flow<Boolean> = ledger.budgets.map { plans -> plans.any { !it.budget.isOver(LocalDate.now()) } }

    /** Whether any budget still remembers an amount it no longer has. */
    val hasHistory: Flow<Boolean> = ledger.budgets.map { plans -> plans.any { it.limits.isNotEmpty() } }

    init {
        // Locking closes the database, and nothing read from it may linger.
        viewModelScope.launch {
            opened.drop(1).filter { !it }.collect {
                draft = null
                notices.clear()
            }
        }
    }

    fun resume() {
        today = LocalDate.now()
    }

    fun rows(today: LocalDate, weekStart: DayOfWeek): Flow<List<BudgetRow>> =
        combine(ledger.budgets, ledger.totals, settings.settings) { plans, totals, settings ->
            val spending = Spending(totals)
            val home = plans.chosen(settings.homeBudget, today)?.budget?.id
            plans.map { BudgetRow(it, it.standing(today, today, spending, weekStart), it.budget.id == home) }
        }

    fun add() {
        today = LocalDate.now()
        draft = BudgetDraft(null, currency, today, wasOnHome = false)
    }

    fun edit(row: BudgetRow) {
        today = LocalDate.now()
        draft = BudgetDraft(row.plan, currency, today, row.onHome)
    }

    /** A new budget's sheet, filled in as this one: nothing is made until it is saved. */
    fun duplicate(row: BudgetRow) {
        today = LocalDate.now()
        draft = BudgetDraft(null, currency, today, wasOnHome = false).apply { copy(row.plan, today) }
    }

    fun close() {
        draft = null
    }

    fun save(draft: BudgetDraft) {
        if (this.draft !== draft) return
        this.draft = null
        viewModelScope.launch {
            try {
                val plan = draft.build(today, settings.settings.first().preserveHistory)
                ledger.saveBudget(plan)
                if (draft.onHome) settings.setHomeBudget(plan.budget.id)
                // What an edit replaced is gone for good.
                ledger.clean()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // The sheet comes back with everything in it. A lock that closed the records clears it.
                if (ledger.isOpen) {
                    if (this@BudgetViewModel.draft == null) {
                        this@BudgetViewModel.draft = draft.apply { failures++ }
                    } else {
                        // Another is being typed by now, and stays.
                        notices.show(Notice(R.string.failed))
                    }
                }
            }
        }
    }

    fun delete(plan: Plan, title: String) {
        viewModelScope.write(ledger, notices) {
            // Gone from the database at once; only this screen keeps it, for as long as Undo shows.
            ledger.deleteBudget(plan.budget.id)
            notices.show(Notice(R.string.deleted, title, undo = { ledger.saveBudget(plan) }))
        }
    }

    fun showOnHome(plan: Plan, title: String) {
        viewModelScope.launch {
            settings.setHomeBudget(plan.budget.id)
            notices.show(Notice(R.string.now_on_home, title))
        }
    }

    fun setLook(look: BudgetLook) {
        viewModelScope.launch { settings.setBudgetLook(look) }
    }

    /** Switching history off deletes what it had kept. */
    fun setPreserveHistory(on: Boolean) {
        // An Undo still on offer would bring a deleted budget's older amounts back with it.
        if (!on) notices.clear()
        viewModelScope.launch {
            settings.setPreserveHistory(on)
            ledger.share(SHARED_HISTORY, on.toString())
            if (!on && ledger.isOpen) ledger.forgetLimits()
        }
    }
}
