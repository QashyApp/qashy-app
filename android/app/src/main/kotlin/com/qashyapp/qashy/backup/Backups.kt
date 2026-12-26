package com.qashyapp.qashy.backup

import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.data.SHARED_HISTORY
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.BudgetCategory
import com.qashyapp.qashy.db.Counts
import com.qashyapp.qashy.db.Tables
import com.qashyapp.qashy.lock.Locker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Making, saving and restoring backups. */
class Backups(
    private val locker: Locker,
    private val ledger: Ledger,
    private val settings: SettingsStore,
    private val file: BackupFile,
) {

    /**
     * The backup file, ready to be saved. It is read back before it is handed out, so that a file
     * that could not be restored is never saved.
     */
    suspend fun export(password: CharSequence?): ByteArray {
        val backup = gather()
        return withContext(Dispatchers.Default) {
            file.write(backup, password).also { checkNotNull(file.read(it, password)) }
        }
    }

    suspend fun spreadsheetExport(): ByteArray {
        val tables = locker.database().backup().read()
        val currency = settings.settings.first().currency
        return withContext(Dispatchers.Default) { spreadsheet(tables.expenses, tables.categories, currency) }
    }

    fun isProtected(bytes: ByteArray) = file.isProtected(bytes)

    /** Null when the password is wrong. */
    suspend fun read(bytes: ByteArray, password: CharSequence?): Backup? =
        withContext(Dispatchers.Default) { file.read(bytes, password) }

    suspend fun onPhone(): Counts = locker.database().backup().counts()

    /** Replaces everything with what [backup] holds. Lock settings stay as they are. */
    /** The names of the other phones in the sync group, which a restore reaches as well. */
    suspend fun others(): List<String> {
        val dao = locker.database().sync()
        val self = dao.state().phone
        return dao.members().filter { it.id != self }.map { it.name }
    }

    suspend fun restore(backup: Backup) {
        locker.database().backup().replace(backup.tables())
        // Amounts are in the backup's currency, so its settings come in right behind its data.
        settings.restore(backup.settings)
        ledger.share(SHARED_CURRENCY, backup.settings.currency)
        ledger.share(SHARED_HISTORY, backup.settings.preserveHistory.toString())
        // What was replaced is deleted, so it must not linger in the write-ahead log.
        ledger.clean()
    }

    private suspend fun gather(): Backup {
        val tables = locker.database().backup().read()
        val categories = tables.budgetCategories.groupBy({ it.budgetId }, { it.categoryId })
        val limits = tables.budgetLimits.groupBy { it.budgetId }
        return Backup(
            createdAt = System.currentTimeMillis(),
            settings = settings.settings.first().carried(),
            categories = tables.categories,
            expenses = tables.expenses,
            budgets = tables.budgets.map { Plan(it, categories[it.id].orEmpty().toSet(), limits[it.id].orEmpty()) },
            subscriptions = tables.subscriptions,
            images = tables.images,
        )
    }
}

private fun Settings.carried() = BackupSettings(currency, theme, accent, budgetLook, homeBudget, preserveHistory)

/** The backup's budgets taken apart again into the rows they are stored as. */
internal fun Backup.tables() = Tables(
    categories = categories,
    expenses = expenses,
    budgets = budgets.map { it.budget },
    budgetCategories = budgets.flatMap { plan -> plan.categories.map { BudgetCategory(plan.budget.id, it) } },
    budgetLimits = budgets.flatMap { it.limits },
    subscriptions = subscriptions,
    images = images,
)
