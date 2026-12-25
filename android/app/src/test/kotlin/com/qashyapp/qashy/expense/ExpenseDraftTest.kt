package com.qashyapp.qashy.expense

import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.rates.Found
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ExpenseDraftTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val rate = Found(BigDecimal("3.2"), settled = true)

    private fun draft(editing: Expense? = null) = ExpenseDraft(editing, "ILS", today)

    private fun ExpenseDraft.type(keys: String) = keys.forEach(::press)

    private val dollars = Expense(
        "e", "c", "", null,
        amountMinor = 3_300, currency = "USD", originalMinor = 1_000, rate = "3.3", ratePending = false,
        day = today.toEpochDay(), createdAt = 0, updatedAt = 0,
    )

    @Test
    fun aForeignAmountComesHomeAtTheDaysRate() {
        val draft = draft()
        draft.chooseCurrency("USD")
        draft.type("10+3%")
        assertEquals(Conversion(3_296, "3.2", pending = false, Source.Rate), draft.conversion(rate))
    }

    @Test
    fun withoutAnyRateItWaits() {
        val draft = draft()
        draft.chooseCurrency("USD")
        draft.type("10")
        assertEquals(Conversion(0, null, pending = true, Source.Waiting), draft.conversion(null))
    }

    @Test
    fun aTypedFigureWinsUntilTheAmountChanges() {
        val draft = draft()
        draft.chooseCurrency("USD")
        draft.type("10")
        draft.corrected = BigDecimal("34.50")
        assertEquals(Conversion(3_450, null, pending = false, Source.Typed), draft.conversion(rate))
        draft.type("0")
        assertEquals(Source.Rate, draft.conversion(rate).source)
    }

    @Test
    fun editingSomethingElseKeepsTheFigureItWasSavedWith() {
        val draft = draft(dollars)
        draft.category = "other"
        assertEquals(Conversion(3_300, "3.3", pending = false, Source.Kept), draft.conversion(rate))
        draft.press(Calculator.DELETE)
        assertEquals(Source.Rate, draft.conversion(rate).source)
    }

    @Test
    fun aFigureThatWaitedTakesTheDaysRateOnceItArrives() {
        val draft = draft(dollars.copy(ratePending = true))
        assertEquals(3_300, draft.conversion(Found(BigDecimal("3.2"), settled = false)).amount)
        assertEquals(3_200, draft.conversion(rate).amount)
    }

    @Test
    fun yenKeepsNoCents() {
        val draft = draft()
        draft.type("12.50")
        draft.chooseCurrency("JPY")
        assertEquals("13", draft.expression)
    }
}
