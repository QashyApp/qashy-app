package com.qashyapp.qashy.data

import androidx.room3.useWriterConnection
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.CategoryCount
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.QashyDatabase
import com.qashyapp.qashy.lock.Locker
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest

/** Reading and changing what the user has logged. */
class Ledger(private val locker: Locker) {

    /** Follows the database through locking and unlocking. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> watch(query: (QashyDatabase) -> Flow<T>): Flow<T> =
        locker.opened.flatMapLatest { database ->
            if (database == null) {
                emptyFlow()
            } else {
                // A query caught by the database closing is not an error.
                query(database).catch { if (locker.opened.value === database) throw it }
            }
        }

    val categories: Flow<List<Category>> = watch { it.categories().watch() }
    val categoryCounts: Flow<List<CategoryCount>> = watch { it.expenses().watchCounts() }
    val budgets: Flow<List<Budget>> = watch { it.budgets().watch() }
    val firstDay: Flow<Long?> = watch { it.expenses().watchFirstDay() }

    fun expenses(from: Long, to: Long): Flow<List<Expense>> = watch { it.expenses().watch(from, to) }

    /** False once locking has closed the database. */
    val isOpen: Boolean get() = locker.opened.value != null

    /** Opens the database if need be, and gives a new one the starter categories. */
    suspend fun open(starters: List<Pair<String, String>>) {
        val database = locker.database()
        if (database.categories().count() > 0) return
        val now = System.currentTimeMillis()
        database.categories().insert(
            starters.mapIndexed { index, (name, logo) -> Category(newId(), name, logo, index, now, now) },
        )
    }

    suspend fun expense(id: String): Expense? = locker.database().expenses().find(id)

    suspend fun pendingExpenses(): List<Expense> = locker.database().expenses().pending()

    suspend fun save(expense: Expense) = locker.database().expenses().save(expense)

    suspend fun delete(id: String) = locker.database().expenses().delete(id)

    suspend fun saveCategory(category: Category) = locker.database().categories().save(category)

    suspend fun nextPosition(): Int = locker.database().categories().lastPosition() + 1

    suspend fun deleteCategory(id: String, moveTo: String) {
        locker.database().categories().deleteAndMove(id, moveTo, System.currentTimeMillis())
        clean()
    }

    suspend fun image(id: String): ByteArray? = locker.database().images().find(id)?.bytes

    suspend fun addImage(id: String, bytes: ByteArray) = locker.database().images().insert(Image(id, bytes))

    /**
     * Makes deletes and changes final: drops pictures and rates nothing uses any more, and empties
     * the write-ahead log, which may still hold what is gone. The database itself overwrites deleted
     * rows with zeros.
     * A locked database is left alone: it gets this the next time it opens.
     */
    suspend fun clean() {
        val database = locker.opened.value ?: return
        database.images().deleteUnused()
        database.rates().deleteUnused()
        database.useWriterConnection { connection ->
            connection.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() }
        }
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
