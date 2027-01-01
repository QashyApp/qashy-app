package com.qashyapp.qashy.db

import androidx.room3.AutoMigration
import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/** A spending limit. Money is in minor units and times are milliseconds since 1970. */
@Entity(tableName = "budget")
data class Budget(
    @PrimaryKey val id: String,
    val amountMinor: Long,
    /** "week", "month" or "custom". */
    val period: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Empty when unnamed: what it counts, or its period, names it. */
    @ColumnInfo(defaultValue = "") val name: String = "",
    /** A custom period's first and last day, counted as [Expense.day] is. */
    val firstDay: Long? = null,
    val lastDay: Long? = null,
    /** A custom period that starts again, the same length, when it ends. */
    @ColumnInfo(defaultValue = "0") val repeats: Boolean = false,
    /** The day carry-over was switched on, or null while it is off. */
    val carryFrom: Long? = null,
)

/** A category a budget counts. A budget with none of these counts all spending. */
@Entity(tableName = "budget_category", primaryKeys = ["budgetId", "categoryId"])
data class BudgetCategory(val budgetId: String, val categoryId: String)

/** What a budget's amount was until the day it changed. Kept only while history is preserved. */
@Entity(tableName = "budget_limit", primaryKeys = ["budgetId", "until"])
data class BudgetLimit(val budgetId: String, val until: Long, val amountMinor: Long)

/**
 * The category of what was given none. It is built in: made when first needed and never offered for
 * picking, and an ordinary record otherwise, so that backups and other phones know it.
 */
const val UNCATEGORIZED = "uncategorized"

/** Its place is after any category of one's own, where a phone that lists it with the rest shows it. */
val uncategorized = Category(UNCATEGORIZED, "Uncategorized", "icon:none", 1_000_000, 0, 0)

@Entity(tableName = "category")
data class Category(
    @PrimaryKey val id: String,
    val name: String,
    /** "icon:…", "logo:…" or "image:…". */
    val logo: String,
    val position: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "expense", indices = [Index("day"), Index("categoryId"), Index("subscriptionId"), Index("ratePending")])
data class Expense(
    @PrimaryKey val id: String,
    val categoryId: String,
    /** Empty when unnamed: the category's name shows. */
    val name: String,
    /** Null: the category's shows. */
    val logo: String?,
    /** In the home currency, as of the day it was spent. */
    val amountMinor: Long,
    /** What it was paid in, and how much in that currency. */
    val currency: String,
    val originalMinor: Long,
    /** Home units for one unit of [currency], as a decimal string. */
    val rate: String?,
    /** [amountMinor] is a stand-in until that day's rate can be fetched. */
    val ratePending: Boolean,
    /** The calendar day, counted from 1970-01-01. No time zone can move it. */
    val day: Long,
    val createdAt: Long,
    val updatedAt: Long,
    /** The subscription it paid: empty once that one is deleted, null for any other expense. */
    val subscriptionId: String? = null,
)

/** Something paid again and again. A charge becomes an [Expense] only when marked paid. */
@Entity(tableName = "subscription")
data class Subscription(
    @PrimaryKey val id: String,
    val categoryId: String,
    /** Empty when unnamed: the category's name shows. */
    val name: String,
    /** Null: the category's shows. */
    val logo: String?,
    val currency: String,
    /** The price, in [currency]. */
    val priceMinor: Long,
    /** "week" or "month". */
    val unit: String,
    /** A charge every this many [unit]s. A year is 12 months. */
    val every: Int,
    /** A day it fell due, counted as [Expense.day] is. The rest are counted from it. */
    val anchorDay: Long,
    /** How many charges since the anchor have been paid or skipped. */
    val settled: Int,
    val paused: Boolean,
    /** How many days before a charge to be reminded, or null for no reminder. */
    val remindDays: Int?,
    /** Days between repeats of the reminder until the due day, or null for none. */
    val repeatDays: Int?,
    val createdAt: Long,
    val updatedAt: Long,
)

/** A picture of the user's own, kept in the database so it is encrypted and deleted with it. */
@Entity(tableName = "image")
class Image(
    @PrimaryKey val id: String,
    val bytes: ByteArray,
)

/** A rate already fetched, so it is asked for once. */
@Entity(tableName = "rate", primaryKeys = ["currency", "home", "day"])
data class Rate(
    val currency: String,
    val home: String,
    val day: Long,
    val rate: String,
    /** False while the day's own rate may still be published. */
    val settled: Boolean,
)

@Dao
interface BudgetDao {
    @Insert
    suspend fun insert(budget: Budget)

    @Query("SELECT * FROM budget ORDER BY createdAt")
    suspend fun all(): List<Budget>

    @Query("SELECT * FROM budget WHERE id = :id")
    suspend fun find(id: String): Budget?

    @Query("SELECT * FROM budget ORDER BY createdAt")
    fun watch(): Flow<List<Budget>>

    @Query("SELECT * FROM budget_category")
    fun watchCategories(): Flow<List<BudgetCategory>>

    @Query("SELECT * FROM budget_limit")
    fun watchLimits(): Flow<List<BudgetLimit>>

    @Query("SELECT * FROM budget_category WHERE budgetId = :id")
    suspend fun categoriesOf(id: String): List<BudgetCategory>

    @Query("SELECT * FROM budget_limit WHERE budgetId = :id")
    suspend fun limitsOf(id: String): List<BudgetLimit>

    @Query("SELECT * FROM budget_category")
    suspend fun allCategories(): List<BudgetCategory>

    @Query("SELECT * FROM budget_limit")
    suspend fun allLimits(): List<BudgetLimit>

    @Upsert
    suspend fun save(budget: Budget)

    @Insert
    suspend fun insertCategories(categories: List<BudgetCategory>)

    /** The first amount noted for a day stands: it is the one that was in force before it. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLimits(limits: List<BudgetLimit>)

    @Query("DELETE FROM budget_category WHERE budgetId = :id")
    suspend fun deleteCategories(id: String)

    @Query("DELETE FROM budget_limit WHERE budgetId = :id")
    suspend fun deleteLimits(id: String)

    @Query("DELETE FROM budget_limit")
    suspend fun deleteAllLimits()

    @Query("DELETE FROM budget WHERE id = :id")
    suspend fun deleteBudget(id: String)

    /** A budget with all that belongs to it, replacing what was there. */
    @Transaction
    suspend fun put(budget: Budget, categories: List<BudgetCategory>, limits: List<BudgetLimit>) {
        save(budget)
        deleteCategories(budget.id)
        insertCategories(categories)
        deleteLimits(budget.id)
        insertLimits(limits)
    }

    @Transaction
    suspend fun delete(id: String) {
        deleteBudget(id)
        deleteCategories(id)
        deleteLimits(id)
    }
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY position, createdAt")
    fun watch(): Flow<List<Category>>

    @Query("SELECT * FROM category ORDER BY position, createdAt, id")
    suspend fun all(): List<Category>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun find(id: String): Category?

    @Query("SELECT name FROM category WHERE id = :id")
    suspend fun name(id: String): String?

    @Query("SELECT COUNT(*) FROM category")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM category WHERE id != '$UNCATEGORIZED'")
    suspend fun lastPosition(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(category: Category)

    @Upsert
    suspend fun save(category: Category)

    @Insert
    suspend fun insert(categories: List<Category>)

    @Query("UPDATE expense SET categoryId = :to, updatedAt = :now WHERE categoryId = :from")
    suspend fun moveExpenses(from: String, to: String, now: Long)

    @Query("DELETE FROM budget_category WHERE categoryId = :id")
    suspend fun dropFromBudgets(id: String)

    @Query("UPDATE subscription SET categoryId = :to, updatedAt = :now WHERE categoryId = :from")
    suspend fun moveSubscriptions(from: String, to: String, now: Long)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE change SET movedTo = :to WHERE kind = 'category' AND id = :id")
    suspend fun noteMove(id: String, to: String)

    /** Nothing is left pointing at the deleted category. */
    @Transaction
    suspend fun deleteAndMove(id: String, to: String, now: Long) {
        moveExpenses(id, to, now)
        moveSubscriptions(id, to, now)
        dropFromBudgets(id)
        delete(id)
        noteMove(id, to)
    }
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense WHERE day BETWEEN :from AND :to ORDER BY day DESC, createdAt DESC")
    fun watch(from: Long, to: Long): Flow<List<Expense>>

    /** The earliest day with an expense: as far back as Home can go. */
    @Query("SELECT MIN(day) FROM expense")
    fun watchFirstDay(): Flow<Long?>

    /** What every budget is worked out from. */
    @Query("SELECT day, categoryId, SUM(amountMinor) AS total FROM expense GROUP BY day, categoryId")
    fun watchTotals(): Flow<List<DayTotal>>

    @Query("SELECT day, categoryId, SUM(amountMinor) AS total FROM expense GROUP BY day, categoryId")
    suspend fun totals(): List<DayTotal>

    @Query(
        "SELECT currency FROM (SELECT currency, createdAt FROM expense " +
            "UNION ALL SELECT currency, createdAt FROM subscription) " +
            "GROUP BY currency ORDER BY MAX(createdAt) DESC LIMIT 4",
    )
    fun watchRecentCurrencies(): Flow<List<String>>

    /** What was paid towards subscriptions each day. */
    @Query("SELECT day, SUM(amountMinor) AS total FROM expense WHERE subscriptionId IS NOT NULL GROUP BY day")
    fun watchSubscriptionTotals(): Flow<List<DaySum>>

    @Query("SELECT categoryId, COUNT(*) AS count FROM expense GROUP BY categoryId")
    fun watchCounts(): Flow<List<CategoryCount>>

    @Query("SELECT * FROM expense WHERE id = :id")
    suspend fun find(id: String): Expense?

    @Query("SELECT * FROM expense WHERE ratePending")
    suspend fun pending(): List<Expense>

    @Query("SELECT COUNT(*) FROM expense WHERE ratePending")
    fun watchPendingCount(): Flow<Int>

    @Upsert
    suspend fun save(expense: Expense)

    /** Only the rate's fields, and only while everything they come from is as it was. */
    @Query(
        "UPDATE expense SET amountMinor = :amountMinor, rate = :rate, ratePending = :pending, updatedAt = :now " +
            "WHERE id = :id AND ratePending AND amountMinor = :was AND rate IS :wasRate " +
            "AND currency = :currency AND originalMinor = :originalMinor AND day = :day",
    )
    suspend fun fillRate(
        id: String,
        amountMinor: Long,
        rate: String,
        pending: Boolean,
        now: Long,
        was: Long,
        wasRate: String?,
        currency: String,
        originalMinor: Long,
        day: Long,
    ): Int

    @Query("DELETE FROM expense WHERE id = :id")
    suspend fun delete(id: String)
}

data class CategoryCount(val categoryId: String, val count: Int)

data class DayTotal(val day: Long, val categoryId: String, val total: Long)

data class DaySum(val day: Long, val total: Long)

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscription ORDER BY createdAt")
    fun watch(): Flow<List<Subscription>>

    @Query("SELECT * FROM subscription")
    suspend fun all(): List<Subscription>

    @Query("SELECT * FROM subscription WHERE id = :id")
    suspend fun find(id: String): Subscription?

    @Upsert
    suspend fun save(subscription: Subscription)

    @Upsert
    suspend fun saveExpense(expense: Expense)

    @Query("DELETE FROM expense WHERE id = :id")
    suspend fun deleteExpense(id: String)

    @Query("DELETE FROM subscription WHERE id = :id")
    suspend fun deleteRow(id: String)

    @Query("SELECT id FROM expense WHERE subscriptionId = :id")
    suspend fun paymentIds(id: String): List<String>

    @Query("UPDATE expense SET subscriptionId = '' WHERE subscriptionId = :id")
    suspend fun forgetPayments(id: String)

    @Query("UPDATE expense SET subscriptionId = :id WHERE id IN (:expenses)")
    suspend fun linkPayments(id: String, expenses: List<String>)

    @Query("SELECT EXISTS (SELECT 1 FROM expense WHERE id = :id)")
    suspend fun hasExpense(id: String): Boolean

    /**
     * A charge paid: the expense and the next due day are saved together or not at all. A charge
     * that was paid before keeps the expense it made then, edits and all, and only the due day moves
     * on. True when the expense is new.
     */
    @Transaction
    suspend fun pay(expense: Expense, next: Subscription): Boolean {
        val paid = hasExpense(expense.id)
        if (!paid) saveExpense(expense)
        save(next)
        return !paid
    }

    /**
     * A subscription saved together with the charges it made before now. A charge that has its
     * expense already keeps it. Returns the ids of the expenses that are new.
     */
    @Transaction
    suspend fun saveWithPayments(subscription: Subscription, payments: List<Expense>): List<String> {
        val new = payments.filterNot { hasExpense(it.id) }
        new.forEach { saveExpense(it) }
        save(subscription)
        return new.map { it.id }
    }

    /** Takes that back: the [added] expenses go, and the subscription is as it was [before]. */
    @Transaction
    suspend fun unsaveWithPayments(id: String, before: Subscription?, added: List<String>) {
        added.forEach { deleteExpense(it) }
        if (before == null) deleteRow(id) else save(before)
    }

    @Transaction
    suspend fun unpay(expenseId: String, previous: Subscription) {
        deleteExpense(expenseId)
        save(previous)
    }

    /** The expenses it paid stay, no longer saying which subscription it was. Returns their ids. */
    @Transaction
    suspend fun delete(id: String): List<String> {
        val payments = paymentIds(id)
        forgetPayments(id)
        deleteRow(id)
        return payments
    }

    @Transaction
    suspend fun restore(subscription: Subscription, payments: List<String>) {
        save(subscription)
        linkPayments(subscription.id, payments)
    }
}

@Dao
interface ImageDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(image: Image)

    @Query("SELECT * FROM image WHERE id = :id")
    suspend fun find(id: String): Image?

    /** Pictures nothing shows any more. */
    @Query(
        "DELETE FROM image WHERE id NOT IN (" +
            "SELECT substr(logo, 7) FROM category WHERE logo LIKE 'image:%' " +
            "UNION SELECT substr(logo, 7) FROM expense WHERE logo LIKE 'image:%' " +
            "UNION SELECT substr(logo, 7) FROM subscription WHERE logo LIKE 'image:%')",
    )
    suspend fun deleteUnused()

    /** Of these pictures, those nothing shows. */
    @Query(
        "DELETE FROM image WHERE id IN (:ids) AND id NOT IN (" +
            "SELECT substr(logo, 7) FROM category WHERE logo LIKE 'image:%' " +
            "UNION SELECT substr(logo, 7) FROM expense WHERE logo LIKE 'image:%' " +
            "UNION SELECT substr(logo, 7) FROM subscription WHERE logo LIKE 'image:%')",
    )
    suspend fun deleteUnused(ids: List<String>)
}

@Dao
interface RateDao {
    @Query("SELECT * FROM rate WHERE currency = :currency AND home = :home AND day = :day")
    suspend fun find(currency: String, home: String, day: Long): Rate?

    /** The most recent one there is, for when the day's own can't be fetched. */
    @Query("SELECT * FROM rate WHERE currency = :currency AND home = :home ORDER BY day DESC LIMIT 1")
    suspend fun latest(currency: String, home: String): Rate?

    /** The home currency of the newest rate, a fair guess at the one amounts are in. */
    @Query("SELECT home FROM rate ORDER BY day DESC LIMIT 1")
    suspend fun lastHome(): String?

    @Upsert
    suspend fun save(rate: Rate)

    /** What any conversion is worked out from, so that widgets can follow a rate as it arrives. */
    @Query("SELECT currency || ' ' || home || ' ' || day || ' ' || rate FROM rate ORDER BY currency, home, day")
    fun watchAll(): Flow<List<String>>

    /**
     * Drops rates no expense uses, which would still tell on which days something was paid in a
     * currency. The newest of each stays, for when a rate can't be fetched.
     */
    @Query(
        "DELETE FROM rate WHERE " +
            "NOT EXISTS (SELECT 1 FROM expense WHERE expense.currency = rate.currency AND expense.day = rate.day) " +
            "AND day < (SELECT MAX(day) FROM rate AS other WHERE other.currency = rate.currency AND other.home = rate.home)",
    )
    suspend fun deleteUnused()
}

/**
 * A restore's settings, written with its records so that neither can be had without the other, and
 * kept until they are in the settings. At most one row.
 */
@Entity(tableName = "restoring")
data class PendingRestore(@PrimaryKey val one: Int, val settings: String)

/** Every table at once, for a backup. */
data class Tables(
    val categories: List<Category> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val budgetCategories: List<BudgetCategory> = emptyList(),
    val budgetLimits: List<BudgetLimit> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val images: List<Image> = emptyList(),
)

/** How much there is of each thing, to compare a backup with what is on the phone. */
data class Counts(val expenses: Int, val budgets: Int, val subscriptions: Int, val categories: Int)

@Dao
interface BackupDao {
    @Query("SELECT settings FROM restoring")
    suspend fun pending(): String?

    @Upsert
    suspend fun keep(restore: PendingRestore)

    @Query("DELETE FROM restoring")
    suspend fun finished()

    @Query(
        "SELECT (SELECT COUNT(*) FROM expense) AS expenses, (SELECT COUNT(*) FROM budget) AS budgets, " +
            "(SELECT COUNT(*) FROM subscription) AS subscriptions, " +
            "(SELECT COUNT(*) FROM category WHERE id != '$UNCATEGORIZED') AS categories",
    )
    suspend fun counts(): Counts

    @Query("SELECT * FROM category ORDER BY position, createdAt")
    suspend fun categories(): List<Category>

    @Query("SELECT * FROM expense ORDER BY day, createdAt")
    suspend fun expenses(): List<Expense>

    @Query("SELECT * FROM budget ORDER BY createdAt")
    suspend fun budgets(): List<Budget>

    @Query("SELECT * FROM budget_category")
    suspend fun budgetCategories(): List<BudgetCategory>

    @Query("SELECT * FROM budget_limit ORDER BY until")
    suspend fun budgetLimits(): List<BudgetLimit>

    @Query("SELECT * FROM subscription ORDER BY createdAt")
    suspend fun subscriptions(): List<Subscription>

    @Query("SELECT * FROM image")
    suspend fun images(): List<Image>

    @Query("DELETE FROM category")
    suspend fun deleteCategories()

    @Query("DELETE FROM expense")
    suspend fun deleteExpenses()

    @Query("DELETE FROM budget")
    suspend fun deleteBudgets()

    @Query("DELETE FROM budget_category")
    suspend fun deleteBudgetCategories()

    @Query("DELETE FROM budget_limit")
    suspend fun deleteBudgetLimits()

    @Query("DELETE FROM subscription")
    suspend fun deleteSubscriptions()

    @Query("DELETE FROM image")
    suspend fun deleteImages()

    @Query("DELETE FROM rate")
    suspend fun deleteRates()

    @Insert
    suspend fun insertCategories(rows: List<Category>)

    @Insert
    suspend fun insertExpenses(rows: List<Expense>)

    @Insert
    suspend fun insertBudgets(rows: List<Budget>)

    @Insert
    suspend fun insertBudgetCategories(rows: List<BudgetCategory>)

    @Insert
    suspend fun insertBudgetLimits(rows: List<BudgetLimit>)

    @Insert
    suspend fun insertSubscriptions(rows: List<Subscription>)

    @Insert
    suspend fun insertImages(rows: List<Image>)

    /** All of it as it was at one moment. */
    @Transaction
    suspend fun read() = Tables(
        categories(), expenses(), budgets(), budgetCategories(), budgetLimits(), subscriptions(), images(),
    )

    /** Deletes everything and puts [tables] in its place, or changes nothing. */
    @Transaction
    suspend fun replace(tables: Tables) {
        deleteCategories()
        deleteExpenses()
        deleteBudgets()
        deleteBudgetCategories()
        deleteBudgetLimits()
        deleteSubscriptions()
        deleteImages()
        deleteRates()
        insertCategories(tables.categories)
        insertExpenses(tables.expenses)
        insertBudgets(tables.budgets)
        insertBudgetCategories(tables.budgetCategories)
        insertBudgetLimits(tables.budgetLimits)
        insertSubscriptions(tables.subscriptions)
        insertImages(tables.images)
    }
}

@Database(
    entities = [
        Budget::class,
        BudgetCategory::class,
        BudgetLimit::class,
        Category::class,
        Change::class,
        Expense::class,
        Image::class,
        Member::class,
        Peer::class,
        PendingRestore::class,
        Rate::class,
        Shared::class,
        Subscription::class,
        SyncState::class,
    ],
    version = 7,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
    ],
)
abstract class QashyDatabase : RoomDatabase() {
    abstract fun backup(): BackupDao
    abstract fun budgets(): BudgetDao
    abstract fun categories(): CategoryDao
    abstract fun expenses(): ExpenseDao
    abstract fun images(): ImageDao
    abstract fun rates(): RateDao
    abstract fun subscriptions(): SubscriptionDao
    abstract fun sync(): SyncDao
}
