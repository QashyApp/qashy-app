package com.qashyapp.qashy.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.DRAFT_BUDGET
import com.qashyapp.qashy.Drafts
import com.qashyapp.qashy.R
import com.qashyapp.qashy.editId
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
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
    private val drafts: Drafts = Drafts(),
) : ViewModel() {

    var today by mutableStateOf(LocalDate.now())
        private set

    /** The budget being added or edited, or null. */
    var draft: BudgetDraft?
        get() = drafts.budget
        private set(value) {
            drafts.budget = value
            drafts.save(DRAFT_BUDGET, null)
        }

    val notices = Notices(viewModelScope) { ledger.clean() }

    /** Whether any budget is still running, so that a new one would have another to take Home from. */
    val anyRunning: Flow<Boolean> = ledger.budgets.map { plans -> plans.any { !it.budget.isOver(LocalDate.now()) } }

    /** Whether any budget still remembers an amount it no longer has. */
    val hasHistory: Flow<Boolean> = ledger.budgets.map { plans -> plans.any { it.limits.isNotEmpty() } }
    private var restoring = false

    init {
        useCurrency(currency)
        restoreBudget()
        viewModelScope.launch {
            opened.drop(1).collect { open ->
                if (open) {
                    restoreBudget()
                } else {
                    drafts.park()
                    notices.clear()
                }
            }
        }
    }

    /** A home-currency change drops an edit, keeping new drafts; otherwise the day follows today. */
    fun useCurrency(value: String) {
        drafts.budget?.let { if (it.changeCurrency(value)) it.follow(today) else draft = null }
    }

    private fun restoreBudget() {
        if (draft != null || restoring) return
        val json = drafts.take(DRAFT_BUDGET) ?: return
        val id = editId(json)
        if (id == null) {
            val restored = BudgetDraft.restore(json, null, currency, today)
            if (restored != null) draft = restored else drafts.save(DRAFT_BUDGET, null)
            return
        }
        restoring = true
        viewModelScope.launch {
            val current = try {
                ledger.allPlans().firstOrNull { it.budget.id == id }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            if (current == null) {
                if (ledger.isOpen) drafts.save(DRAFT_BUDGET, null)
                restoring = false
                return@launch
            }
            val restored = BudgetDraft.restore(json, current, currency, LocalDate.now())
            if (ledger.isOpen) {
                if (restored == null) drafts.save(DRAFT_BUDGET, null)
                else if (draft == null) draft = restored
            }
            restoring = false
        }
    }

    fun resume() {
        today = LocalDate.now()
        draft?.follow(today)
    }

    fun rows(today: LocalDate, weekStart: DayOfWeek): Flow<List<BudgetRow>> =
        combine(ledger.budgets, ledger.totals, settings.settings) { plans, totals, settings ->
            val spending = Spending(totals)
            val home = plans.chosen(settings.homeBudget, today)?.budget?.id
            plans.map { BudgetRow(it, it.standing(today, today, spending, weekStart), it.budget.id == home) }
        }.flowOn(Dispatchers.Default)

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
        val day = LocalDate.now()
        today = day
        draft.follow(day)
        viewModelScope.launch {
            try {
                val plan = draft.build(day, settings.settings.first().preserveHistory)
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
