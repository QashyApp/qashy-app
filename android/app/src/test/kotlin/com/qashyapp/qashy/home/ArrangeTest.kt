package com.qashyapp.qashy.home

import com.qashyapp.qashy.data.HomeBlock
import com.qashyapp.qashy.data.HomeBlock.Budget
import com.qashyapp.qashy.data.HomeBlock.Budgets
import com.qashyapp.qashy.data.HomeBlock.Categories
import com.qashyapp.qashy.data.HomeBlock.Due
import com.qashyapp.qashy.data.HomeBlock.Expenses
import com.qashyapp.qashy.data.HomeBlock.Upcoming
import com.qashyapp.qashy.data.HomeLayout
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import org.junit.Assert.assertEquals
import org.junit.Test

class ArrangeTest {
    private val usual = HomeLayout()

    @Test
    fun `Home starts as it was before there were blocks`() {
        assertEquals(listOf(Budget, Due, Expenses), usual.shown)
    }

    @Test
    fun `moving what is up leaves what is put away where it was`() {
        val moved = usual.ordered(listOf(Expenses, Budget, Due))
        assertEquals(listOf(Expenses, Budget, Upcoming, Categories, Budgets, Due), moved.order)
        assertEquals(listOf(Expenses, Budget, Due), moved.shown)
    }

    private fun read(vararg order: HomeBlock, hidden: Set<HomeBlock>? = emptySet()) =
        HomeLayout.read(order.toList(), hidden)

    @Test
    fun `an order read back has each block once, and the ones it lacks in their places`() {
        assertEquals(HomeLayout(), HomeLayout.read(null, null))
        assertEquals(HomeBlock.entries, read().order)
        assertEquals(HomeBlock.entries.size, read(Expenses, Expenses).order.distinct().size)
        assertEquals(HomeBlock.entries, read(Budget, Upcoming, Categories, Budgets, Expenses).order)
        assertEquals(HomeBlock.entries.size, read(Expenses, Budget).order.distinct().size)
    }

    @Test
    fun `a block an order knows nothing of starts as it would have`() {
        assertEquals(setOf(Upcoming, Categories, Budgets), read(Expenses, Budget).hidden)
        assertEquals(emptySet<HomeBlock>(), read(*HomeBlock.entries.toTypedArray()).hidden)
        assertEquals(setOf(Due, Upcoming), read(Due, Expenses, Budget, Categories, Budgets, hidden = setOf(Due)).hidden)
    }

    private val order = listOf("a", "b", "c", "d")

    private fun dragged(at: Int, by: Float) = traded(order, at, by, give = 10f) { if (it == "c") 100 else 60 }

    @Test
    fun `a block trades places once it is past half of the next one`() {
        assertEquals(order to 30f, dragged(0, 30f))
        assertEquals(listOf("b", "a", "c", "d") to -29f, dragged(0, 31f))
        // Half of a taller one is further.
        assertEquals(order to 50f, dragged(1, 50f))
        assertEquals(listOf("a", "c", "b", "d") to -49f, dragged(1, 51f))
    }

    @Test
    fun `one long pull passes several, and stops at the ends`() {
        assertEquals(listOf("b", "c", "d", "a") to 10f, dragged(0, 300f))
        assertEquals(listOf("d", "a", "b", "c") to -10f, dragged(3, -300f))
        assertEquals(order to -10f, dragged(0, -40f))
        assertEquals(order to -10f, dragged(3, -10f))
    }

    private fun category(id: String, position: Int) = Category(id, id, "icon:home", position, 0, 0)

    private fun spent(category: String, amount: Long) =
        Expense("$category$amount", category, "", null, amount, "ILS", amount, null, false, 0, 0, 0)

    @Test
    fun `the categories that took the most come first, four of them`() {
        val categories = listOf("food", "home", "fun", "bus", "health").mapIndexed { at, id -> category(id, at) }
        val expenses = listOf(
            spent("food", 100), spent("home", 500), spent("food", 200), spent("fun", 50),
            spent("bus", 300), spent("health", 10), spent("gone", 900),
        )
        assertEquals(
            listOf("home" to 500L, "food" to 300L, "bus" to 300L, "fun" to 50L),
            topCategories(expenses, categories).map { it.first.id to it.second },
        )
    }
}
