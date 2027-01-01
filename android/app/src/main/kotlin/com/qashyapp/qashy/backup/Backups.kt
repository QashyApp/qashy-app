package com.qashyapp.qashy.backup

import android.util.Log
import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.data.SHARED_HISTORY
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.BudgetCategory
import com.qashyapp.qashy.db.Counts
import com.qashyapp.qashy.db.PendingRestore
import com.qashyapp.qashy.db.QashyDatabase
import com.qashyapp.qashy.db.Tables
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.sync.SyncStore
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
        // A record in a category that is gone could not be restored.
        ledger.clean()
        // A function of its own, so that the records are let go before the file is read back.
        val bytes = written(password)
        if (bytes.size > MOST_BACKUP_BYTES) throw BackupTooLarge()
        withContext(Dispatchers.Default) { checkNotNull(file.read(bytes, password)) }
        return bytes
    }

    private suspend fun written(password: CharSequence?): ByteArray {
        val backup = gather()
        return withContext(Dispatchers.Default) { file.write(backup, password) }
    }

    suspend fun spreadsheetExport(): ByteArray {
        val database = locker.database()
        val (expenses, categories) = database.withReadTransaction {
            database.backup().expenses() to database.backup().categories()
        }
        val currency = settings.settings.first().currency
        return withContext(Dispatchers.Default) { spreadsheet(expenses, categories, currency) }
    }

    fun isProtected(bytes: ByteArray) = file.isProtected(bytes)

    /** Null when the password is wrong. */
    suspend fun read(bytes: ByteArray, password: CharSequence?): Backup? =
        withContext(Dispatchers.Default) { file.read(bytes, password) }

    suspend fun onPhone(): Counts = locker.database().backup().counts()

    /** The names of the other phones in the sync group, which a restore reaches as well. */
    suspend fun others(): List<String> {
        val dao = locker.database().sync()
        val self = dao.state().phone
        return dao.members().filter { it.id != self }.map { it.name }
    }

    /**
     * Replaces everything with what [backup] holds. Lock settings stay as they are, unless [lock] says
     * what first setup chose, which then finishes setup too.
     *
     * The records, what the sync group is told and the settings still to be written go in together or
     * not at all. Once they are in, the restore has happened, and nothing after that reports otherwise.
     */
    suspend fun restore(backup: Backup, lock: LockChoices? = null) {
        val database = locker.database()
        val from = backup.settings
        database.withWriteTransaction {
            SyncStore(database, "").restoring(
                mapOf(SHARED_CURRENCY to from.currency, SHARED_HISTORY to from.preserveHistory.toString()),
            )
            database.backup().replace(backup.tables())
            database.backup().keep(PendingRestore(0, Restoring(from, lock).toJson()))
        }
        finishRestore(database, settings)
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

private fun Settings.carried() =
    BackupSettings(currency, theme, accent, budgetLook, homeBudget, preserveHistory, look.carried(), savedLooks, customAccent, customBackground, startTab)

internal fun Look.carried() = BackupLook(
    corners, spacing, bar, plus, names,
    expenses.left, expenses.right, budgets.left, budgets.right, subs.left, subs.right,
    home.order, home.hidden, style, clarity, bend, ground, letters, edges,
)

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

/**
 * Writes the settings of a restore whose records are in [database]. It runs after a restore and on
 * every opening, so that one that was cut off in between is finished before anything is shown.
 */
suspend fun finishRestore(database: QashyDatabase, settings: SettingsStore) {
    val kept = database.backup().pending() ?: return
    repeat(3) { attempt ->
        try {
            settings.restore(restoringFromJson(kept))
            database.backup().finished()
            return
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (attempt == 2) {
                // The settings show what was restored already, and the next opening writes them.
                Log.w("Qashy", "A restore's settings are still to be written: ${error.javaClass.name}")
            } else {
                delay(100)
            }
        }
    }
}

