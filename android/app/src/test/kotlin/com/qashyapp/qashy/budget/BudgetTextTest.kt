package com.qashyapp.qashy.budget

import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetTextTest {
    @Test
    fun `a budget named so does not say it twice`() {
        assertEquals("Food", "Food budget".beforeBudget())
        assertEquals("Food", "Food Budget".beforeBudget())
        assertEquals("Budget", "Budget".beforeBudget())
        assertEquals("Eating out", "Eating out".beforeBudget())
    }
}
