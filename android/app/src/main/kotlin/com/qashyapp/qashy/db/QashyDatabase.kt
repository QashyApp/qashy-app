package com.qashyapp.qashy.db

import androidx.room3.AutoMigration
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
    val period: String,
    val createdAt: Long,
    val updatedAt: Long,
)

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

@Entity(tableName = "expense", indices = [Index("day")])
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

    @Query("SELECT * FROM budget ORDER BY createdAt")
    fun watch(): Flow<List<Budget>>
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY position, createdAt")
    fun watch(): Flow<List<Category>>

    @Query("SELECT COUNT(*) FROM category")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM category")
    suspend fun lastPosition(): Int

    @Upsert
    suspend fun save(category: Category)

    @Insert
    suspend fun insert(categories: List<Category>)

    @Query("UPDATE expense SET categoryId = :to, updatedAt = :now WHERE categoryId = :from")
    suspend fun moveExpenses(from: String, to: String, now: Long)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun delete(id: String)

    /** Nothing is left pointing at the deleted category. */
    @Transaction
    suspend fun deleteAndMove(id: String, to: String, now: Long) {
        moveExpenses(id, to, now)
        delete(id)
    }
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense WHERE day BETWEEN :from AND :to ORDER BY day DESC, createdAt DESC")
    fun watch(from: Long, to: Long): Flow<List<Expense>>

    /** The earliest day with an expense: as far back as Home can go. */
    @Query("SELECT MIN(day) FROM expense")
    fun watchFirstDay(): Flow<Long?>

    @Query("SELECT categoryId, COUNT(*) AS count FROM expense GROUP BY categoryId")
    fun watchCounts(): Flow<List<CategoryCount>>

    @Query("SELECT * FROM expense WHERE id = :id")
    suspend fun find(id: String): Expense?

    @Query("SELECT * FROM expense WHERE ratePending")
    suspend fun pending(): List<Expense>

    @Upsert
    suspend fun save(expense: Expense)

    @Query("DELETE FROM expense WHERE id = :id")
    suspend fun delete(id: String)
}

data class CategoryCount(val categoryId: String, val count: Int)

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
            "UNION SELECT substr(logo, 7) FROM expense WHERE logo LIKE 'image:%')",
    )
    suspend fun deleteUnused()
}

@Dao
interface RateDao {
    @Query("SELECT * FROM rate WHERE currency = :currency AND home = :home AND day = :day")
    suspend fun find(currency: String, home: String, day: Long): Rate?

    /** The most recent one there is, for when the day's own can't be fetched. */
    @Query("SELECT * FROM rate WHERE currency = :currency AND home = :home ORDER BY day DESC LIMIT 1")
    suspend fun latest(currency: String, home: String): Rate?

    @Upsert
    suspend fun save(rate: Rate)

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

@Database(
    entities = [Budget::class, Category::class, Expense::class, Image::class, Rate::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class QashyDatabase : RoomDatabase() {
    abstract fun budgets(): BudgetDao
    abstract fun categories(): CategoryDao
    abstract fun expenses(): ExpenseDao
    abstract fun images(): ImageDao
    abstract fun rates(): RateDao
}
