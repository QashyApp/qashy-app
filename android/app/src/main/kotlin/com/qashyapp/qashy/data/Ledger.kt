package com.qashyapp.qashy.data

import android.util.Log
import androidx.room3.useWriterConnection
import androidx.room3.withWriteTransaction
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.db.BudgetCategory
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.CategoryCount
import com.qashyapp.qashy.db.DaySum
import com.qashyapp.qashy.db.DayTotal
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Member
import com.qashyapp.qashy.db.QashyDatabase
import com.qashyapp.qashy.db.Shared
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.db.uncategorized
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.sync.Device
import com.qashyapp.qashy.sync.SyncStore
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest

/** The names of the settings a sync group holds in common. */
const val SHARED_CURRENCY = "currency"
const val SHARED_HISTORY = "preserveHistory"

/** The number of the last restore: nothing made before it belongs to the group's records. */
const val SHARED_RESTORED = "restored"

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
    val budgets: Flow<List<Plan>> = watch { database ->
        val dao = database.budgets()
        combine(dao.watch(), dao.watchCategories(), dao.watchLimits()) { budgets, categories, limits ->
            val counted = categories.groupBy({ it.budgetId }, { it.categoryId })
            val past = limits.groupBy { it.budgetId }
            budgets.map { Plan(it, counted[it.id].orEmpty().toSet(), past[it.id].orEmpty()) }
        }
    }
    val totals: Flow<List<DayTotal>> = watch { it.expenses().watchTotals() }
    val subscriptions: Flow<List<Subscription>> = watch { it.subscriptions().watch() }
    val subscriptionTotals: Flow<List<DaySum>> = watch { it.expenses().watchSubscriptionTotals() }
    val firstDay: Flow<Long?> = watch { it.expenses().watchFirstDay() }
    val recentCurrencies: Flow<List<String>> = watch { it.expenses().watchRecentCurrencies() }
    val pendingCount: Flow<Int> = watch { it.expenses().watchPendingCount() }
    val rates: Flow<List<String>> = watch { it.rates().watchAll() }

    /** The settings a sync group holds in common. Empty without one. */
    val sharedSettings: Flow<List<Shared>> = watch { it.sync().watchShared() }

    /** The sync group, this phone included. */
    val members: Flow<List<Member>> = watch { it.sync().watchMembers() }

    /** The group without this phone. Empty without a group. */
    val devices: Flow<List<Device>> = watch { database ->
        val dao = database.sync()
        combine(dao.watchMembers(), dao.watchPeers()) { members, peers ->
            val self = dao.state().phone
            members.filter { it.id != self }.map { member ->
                Device(member.id, member.name, peers.firstOrNull { it.id == member.id }?.syncedAt)
            }
        }
    }

    /** Tells the sync group of a change to a setting it holds in common. */
    suspend fun share(name: String, value: String) {
        val database = locker.opened.value ?: return
        try {
            database.withWriteTransaction {
                if (database.sync().members().isNotEmpty()) database.sync().save(Shared(name, value))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (locker.opened.value === database) throw error
        }
    }

    fun expenses(from: Long, to: Long): Flow<List<Expense>> = watch { it.expenses().watch(from, to) }

    /** False once locking has closed the database. */
    val isOpen: Boolean get() = locker.opened.value != null

    /**
     * Runs [block] on the open database. A lock that closes it under the work is not a crash: the
     * caller sees a cancelled coroutine, as locking already stops the screens that asked.
     */
    private suspend fun <T> using(block: suspend (QashyDatabase) -> T): T {
        val database = locker.database()
        return try {
            block(database)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (locker.opened.value === database) throw error
            throw CancellationException("The records closed")
        }
    }

    /** Opens the database if need be, and gives a new one the starter categories. */
    suspend fun open(starters: List<Pair<String, String>>) {
        using { database ->
            database.withWriteTransaction {
                if (database.categories().count() > 0) return@withWriteTransaction
                val now = System.currentTimeMillis()
                database.categories().insert(
                    starters.mapIndexed { index, (name, logo) -> Category(newId(), name, logo, index, now, now) },
                )
            }
        }
    }

    suspend fun expense(id: String): Expense? = using { it.expenses().find(id) }

    suspend fun pendingExpenses(): List<Expense> = using { it.expenses().pending() }

    suspend fun save(expense: Expense, picture: PickedImage? = null) =
        keeping(picture) {
            ready(expense.categoryId)
            expenses().save(expense)
        }

    /** Fills in the rate of [old] if it is still just as it was. It never adds or brings back one. */
    suspend fun fillRate(old: Expense, amountMinor: Long, rate: String, pending: Boolean) {
        using {
            it.expenses().fillRate(
                old.id,
                amountMinor,
                rate,
                pending,
                now = System.currentTimeMillis(),
                was = old.amountMinor,
                wasRate = old.rate,
                currency = old.currency,
                originalMinor = old.originalMinor,
                day = old.day,
            )
        }
    }

    suspend fun delete(id: String) = using { it.expenses().delete(id) }

    suspend fun saveCategory(category: Category, picture: PickedImage? = null) =
        keeping(picture) { categories().save(category) }

    suspend fun nextPosition(): Int = using { it.categories().lastPosition() + 1 }

    suspend fun deleteCategory(id: String, moveTo: String) {
        using { it.categories().deleteAndMove(id, moveTo, System.currentTimeMillis()) }
        moved[id] = moveTo
        clean()
    }

    suspend fun saveBudget(plan: Plan) {
        val id = plan.budget.id
        using { it.budgets().put(plan.budget, plan.categories.map { category -> BudgetCategory(id, category) }, plan.limits) }
    }

    suspend fun deleteBudget(id: String) = using { it.budgets().delete(id) }

    /** Deletes what every budget's amount used to be. */
    suspend fun forgetLimits() {
        using { it.budgets().deleteAllLimits() }
        clean()
    }

    suspend fun categoryName(id: String): String =
        using { it.categories().name(id) } ?: if (id == UNCATEGORIZED) uncategorized.name else ""

    suspend fun allPlans(): List<Plan> = using { database ->
        val dao = database.budgets()
        val categories = dao.allCategories().groupBy({ it.budgetId }, { it.categoryId })
        val limits = dao.allLimits().groupBy { it.budgetId }
        dao.all().map { budget ->
            Plan(budget, categories[budget.id].orEmpty().toSet(), limits[budget.id].orEmpty())
        }
    }

    suspend fun allTotals(): List<DayTotal> = using { it.expenses().totals() }

    suspend fun allCategories(): List<Category> = using { it.categories().all() }

    suspend fun allSubscriptions(): List<Subscription> = using { it.subscriptions().all() }

    suspend fun saveSubscription(subscription: Subscription, picture: PickedImage? = null) =
        keeping(picture) {
            ready(subscription.categoryId)
            subscriptions().save(subscription)
        }

    /** The expenses [id] has paid. */
    suspend fun paymentIds(id: String): List<String> = using { it.subscriptions().paymentIds(id) }

    /** Saves it with [payments], the charges it made before now. Returns the ids of the new ones. */
    suspend fun saveWithPayments(
        subscription: Subscription,
        payments: List<Expense>,
        picture: PickedImage? = null,
    ): List<String> {
        var added = emptyList<String>()
        keeping(picture) {
            ready(subscription.categoryId)
            added = subscriptions().saveWithPayments(subscription, payments)
        }
        return added
    }

    suspend fun unsaveSubscription(id: String, before: Subscription?, added: List<String>, picture: PickedImage? = null) =
        keeping(picture) { subscriptions().unsaveWithPayments(id, before, added) }

    /** True when the charge made a new expense: false when it had one already, which is left alone. */
    suspend fun pay(expense: Expense, next: Subscription) = using { it.subscriptions().pay(expense, next) }

    suspend fun unpay(expenseId: String, previous: Subscription) =
        using { it.subscriptions().unpay(expenseId, previous) }

    /** Deletes it and says which expenses it had paid, for Undo to link again. */
    suspend fun deleteSubscription(id: String): List<String> = using { it.subscriptions().delete(id) }

    suspend fun restoreSubscription(subscription: Subscription, payments: List<String>, picture: PickedImage? = null) =
        keeping(picture) { subscriptions().restore(subscription, payments) }

    suspend fun image(id: String): ByteArray? = using { it.images().find(id)?.bytes }

    /** Makes the built-in category, the first time something is saved without one. */
    private suspend fun QashyDatabase.ready(categoryId: String) {
        if (categoryId == UNCATEGORIZED) categories().insertIfMissing(uncategorized)
    }

    /**
     * Saves a record with the picture of its own, if it has a new one: both or neither, and no
     * clean-up can come between and find the picture unused.
     */
    private suspend fun keeping(picture: PickedImage?, save: suspend QashyDatabase.() -> Unit) {
        using { database ->
            if (picture == null) return@using database.save()
            database.withWriteTransaction {
                database.images().insert(Image(picture.key, picture.bytes))
                database.save()
            }
        }
    }

    /** Where the records of categories deleted here went, for one that Undo brings back later. */
    private val moved = ConcurrentHashMap<String, String>()

    /**
     * Makes deletes and changes final: sees to it that nothing is left in a category that is gone,
     * drops pictures and rates nothing uses any more, and empties the write-ahead log, which may
     * still hold what is gone. The database itself overwrites deleted rows with zeros.
     * A locked database is left alone, and a clean-up that fails is no failure of what came before
     * it: both get this the next time the records open.
     *
     * [pictures] is false after a sync, which drops the ones it replaces itself.
     */
    suspend fun clean(pictures: Boolean = true) {
        val database = locker.opened.value ?: return
        try {
            SyncStore(database, "").mend(moved)
            if (pictures) database.images().deleteUnused()
            database.rates().deleteUnused()
            database.useWriterConnection { connection ->
                connection.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("Qashy", "The records were not cleaned up: ${error.javaClass.name}")
        }
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
