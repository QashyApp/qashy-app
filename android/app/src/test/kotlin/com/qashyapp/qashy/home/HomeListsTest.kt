package com.qashyapp.qashy.home

import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.db.uncategorized
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeListsTest {
    private fun category(id: String, name: String, position: Int) =
        Category(id, name, "icon:home", position, 0, 0)

    private fun expense(id: String, category: String, name: String = "", amount: Long = 100) =
        Expense(id, category, name, null, amount, "ILS", amount, null, false, 0, 0, 0)

    @Test
    fun uncategorizedStaysOutOfByCategoryAndOtherAmountsStayRight() {
        val categories = listOf(
            category("food", "Food", 0),
            category("home", "Home", 1),
            category("fun", "Fun", 2),
            category("bus", "Bus", 3),
            category("health", "Health", 4),
            uncategorized,
        )
        val expenses = listOf(
            expense("u1", UNCATEGORIZED, amount = 9_000),
            expense("f1", "food", amount = 300),
            expense("h1", "home", amount = 500),
            expense("fun1", "fun", amount = 50),
            expense("bus1", "bus", amount = 300),
            expense("health1", "health", amount = 10),
        )
        assertEquals(
            listOf("home" to 500L, "food" to 300L, "bus" to 300L, "fun" to 50L),
            topCategories(expenses, categories).map { it.first.id to it.second },
        )
    }

    @Test
    fun searchDoesNotMatchTheUncategorizedCategoryName() {
        val categories = listOf(category("food", "Food", 0), uncategorized)
        val foodExpense = expense("f1", "food", name = "Lunch")
        val unnamed = expense("u1", UNCATEGORIZED)
        val named = expense("u2", UNCATEGORIZED, name = "Uncategorized stuff")
        val all = listOf(foodExpense, unnamed, named)

        // An empty search still lists every expense, uncategorized ones included.
        assertEquals(all, searchExpenses(all, categories, ""))
        assertEquals(listOf(foodExpense), searchExpenses(all, categories, "food"))
        assertEquals(listOf(named), searchExpenses(all, categories, "uncategorized"))
        assertEquals(listOf(named), searchExpenses(all, categories, "stuff"))
        assertEquals(listOf(foodExpense), searchExpenses(all, categories, "lunch"))
    }
}
