package com.qashyapp.qashy.expense

import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.rates.Rates
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ExpenseDraftDateTest {
    private val day1 = LocalDate.of(2026, 12, 30)
    private val day2 = LocalDate.of(2026, 12, 31)
    private val noRates = Rates({ error("No rate is looked up") })

    private fun ExpenseDraft.amount() {
        "12".forEach(::press)
    }

    private fun expense(day: LocalDate) = Expense(
        "e", "c", "Old", null,
        amountMinor = 1_200, currency = "ILS", originalMinor = 1_200,
        rate = null, ratePending = false, day = day.toEpochDay(), createdAt = 0, updatedAt = 0,
    )

    @Test
    fun aNewDraftLeftOpenFollowsTheNewDayWhenSaved() = runBlocking {
        val draft = ExpenseDraft(null, "ILS", day1)
        draft.amount()
        assertEquals(day1, draft.day)
        // No resume happened: saving on the next day still dates it today.
        val saved = draft.build(noRates, day2)!!
        assertEquals(day2.toEpochDay(), saved.day)
        assertEquals(day2, draft.day)
    }

    @Test
    fun aPickedDayNeverChanges() = runBlocking {
        val draft = ExpenseDraft(null, "ILS", day1)
        draft.amount()
        val picked = day1.minusDays(2)
        draft.chooseDay(picked)
        draft.follow(day2)
        assertEquals(picked, draft.day)
        assertEquals(picked.toEpochDay(), draft.build(noRates, day2)!!.day)
    }

    @Test
    fun pickingTodaysDayPinsItToo() = runBlocking {
        val draft = ExpenseDraft(null, "ILS", day1)
        draft.amount()
        draft.chooseDay(day1)
        draft.follow(day2)
        assertEquals(day1, draft.day)
        assertEquals(day1.toEpochDay(), draft.build(noRates, day2)!!.day)
    }

    @Test
    fun editingKeepsTheExpensesOwnDay() = runBlocking {
        val old = expense(day1.minusDays(5))
        val draft = ExpenseDraft(old, "ILS", day1)
        draft.follow(day2)
        assertEquals(old.day, draft.build(noRates, day2)!!.day)
    }

    @Test
    fun aCopyKeepsItsIntendedDayAsToday() = runBlocking {
        val draft = ExpenseDraft(null, "ILS", day1)
        draft.copy(expense(day1.minusDays(40)))
        draft.follow(day2)
        assertEquals(day1, draft.day)
        assertEquals(day1.toEpochDay(), draft.build(noRates, day2)!!.day)
    }
}
