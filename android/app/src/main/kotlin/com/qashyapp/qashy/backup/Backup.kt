package com.qashyapp.qashy.backup

import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Counts
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Subscription

/** The settings a backup carries: none about the lock, and none that only mean something on one phone. */
data class BackupSettings(
    val currency: String,
    val theme: ThemeMode,
    val accent: Accent,
    val budgetLook: BudgetLook,
    val homeBudget: String?,
    val preserveHistory: Boolean,
)

/** Everything a backup holds. Exchange rates are left out: they can be fetched again. */
data class Backup(
    val createdAt: Long,
    val settings: BackupSettings,
    val categories: List<Category>,
    val expenses: List<Expense>,
    val budgets: List<Plan>,
    val subscriptions: List<Subscription>,
    val images: List<Image>,
)

val Backup.counts get() = Counts(expenses.size, budgets.size, subscriptions.size, categories.size)

/** Not a Qashy backup, or a damaged one. */
class BadBackup(cause: Throwable? = null) : Exception(cause)

/** Written by a newer Qashy than this one. */
class NewerBackup : Exception()
