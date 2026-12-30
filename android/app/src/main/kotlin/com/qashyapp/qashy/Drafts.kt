package com.qashyapp.qashy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.budget.BudgetDraft
import com.qashyapp.qashy.expense.ExpenseDraft
import com.qashyapp.qashy.subs.SubDraft
import org.json.JSONObject

internal const val DRAFT_EXPENSE = "expense"
internal const val DRAFT_SUBSCRIPTION = "subscription"
internal const val DRAFT_BUDGET = "budget"
internal const val DRAFT_SETUP = "setup"
internal val DRAFT_KEYS = listOf(DRAFT_EXPENSE, DRAFT_SUBSCRIPTION, DRAFT_BUDGET, DRAFT_SETUP)

internal fun editId(json: String): String? = runCatching {
    JSONObject(json).optString("edit").takeIf { it.isNotEmpty() }
}.getOrNull()

/** Half-typed sheets and setup answers in saved instance state. Never pictures or passwords. */
class Drafts {
    private val saved = mutableMapOf<String, String>()
    private var setup: (() -> String?)? = null

    internal var expense by mutableStateOf<ExpenseDraft?>(null)
    internal var subscription by mutableStateOf<SubDraft?>(null)
    internal var budget by mutableStateOf<BudgetDraft?>(null)

    internal fun load(values: Map<String, String>) {
        saved.clear(); saved.putAll(values); expense = null; subscription = null; budget = null
    }

    internal fun take(key: String) = saved[key]
    internal fun save(key: String, value: String?) {
        if (value == null) saved.remove(key) else saved[key] = value
    }

    /** Turns live sheets into their saved strings, as when the app locks. */
    internal fun park() {
        expense?.let { saved[DRAFT_EXPENSE] = it.toJson() }
        subscription?.let { saved[DRAFT_SUBSCRIPTION] = it.toJson() }
        budget?.let { saved[DRAFT_BUDGET] = it.toJson() }
        expense = null; subscription = null; budget = null
    }

    internal fun strings(): Map<String, String> = saved.toMutableMap().apply {
        expense?.let { put(DRAFT_EXPENSE, it.toJson()) }
        subscription?.let { put(DRAFT_SUBSCRIPTION, it.toJson()) }
        budget?.let { put(DRAFT_BUDGET, it.toJson()) }
        setup?.let { source -> val value = source(); if (value == null) remove(DRAFT_SETUP) else put(DRAFT_SETUP, value) }
    }

    internal fun setup(source: () -> String?): String? {
        setup = source
        return saved.remove(DRAFT_SETUP)
    }

    internal fun forgetSetup() { setup = null; saved.remove(DRAFT_SETUP) }
    internal fun clear() { saved.clear(); expense = null; subscription = null; budget = null; setup = null }
}
