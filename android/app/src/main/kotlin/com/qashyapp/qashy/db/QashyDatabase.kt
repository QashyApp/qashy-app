package com.qashyapp.qashy.db

import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase

/** A spending limit. Money is in minor units and times are milliseconds since 1970. */
@Entity(tableName = "budget")
data class Budget(
    @PrimaryKey val id: String,
    val amountMinor: Long,
    val period: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface BudgetDao {
    @Insert
    suspend fun insert(budget: Budget)

    @Query("SELECT * FROM budget ORDER BY createdAt")
    suspend fun all(): List<Budget>
}

@Database(entities = [Budget::class], version = 1)
abstract class QashyDatabase : RoomDatabase() {
    abstract fun budgets(): BudgetDao
}
