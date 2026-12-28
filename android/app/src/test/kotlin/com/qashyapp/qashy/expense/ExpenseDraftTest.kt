package com.qashyapp.qashy.expense

import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.money.MOST_MINOR
import com.qashyapp.qashy.rates.Found
import com.qashyapp.qashy.rates.Rates
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun aCopyTakesAllButTheDateAndTheOldRate() {
        val old = dollars.copy(name = "Book", day = today.toEpochDay() - 40, subscriptionId = "s")
        val draft = draft().apply { copy(old) }
        assertEquals(today, draft.day)
        assertEquals("Book", draft.name.text.toString())
        assertEquals(Conversion(3_200, "3.2", pending = false, Source.Rate), draft.conversion(rate))
    }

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
    fun anotherDayKeepsAFigureTypedByHand() {
        val draft = draft()
        draft.chooseCurrency("USD")
        draft.type("10")
        draft.corrected = BigDecimal("34.50")
        draft.chooseDay(today.minusDays(3))
        assertEquals(Conversion(3_450, null, pending = false, Source.Typed), draft.conversion(rate))

        // So does one that was saved before.
        val saved = draft(dollars.copy(rate = null))
        saved.chooseDay(today.minusDays(3))
        assertEquals(Conversion(3_300, null, pending = false, Source.Typed), saved.conversion(rate))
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

    @Test
    fun aCorrectionIsJudgedByWhatItComesTo() {
        assertEquals(3_742L, typedMinor(" 37,42 ", "ILS"))
        assertEquals(1L, typedMinor("0.005", "ILS"))
        // Positive as typed, and nothing in the currency.
        assertEquals(0L, typedMinor("0.001", "ILS"))
        assertEquals(0L, typedMinor("0.4", "JPY"))
        assertEquals(400L, typedMinor("0.4", "KWD"))
        assertEquals(MOST_MINOR + 1, typedMinor("1e999999999", "ILS"))
        assertNull(typedMinor("-3", "ILS"))
        assertNull(typedMinor("three", "ILS"))
    }

    @Test
    fun aCorrectionTakesThousandsMarkedEitherWay() {
        assertEquals(125_000L, typedMinor("1,250", "ILS"))
        assertEquals(1_250L, typedMinor("1,250", "JPY"))
        assertEquals(125_050L, typedMinor("1,250.50", "ILS"))
        assertEquals(125_050L, typedMinor("1.250,50", "ILS"))
        assertEquals(125_000_000L, typedMinor("1,250,000", "ILS"))
        assertEquals(125_000_050L, typedMinor("1,250,000.50", "ILS"))
        assertEquals(125_000L, typedMinor("1,250.", "ILS"))
        // A comma that can't be between thousands is a decimal one, and so is any point by itself.
        assertEquals(250L, typedMinor("0,250", "KWD"))
        assertEquals(1_250L, typedMinor("1,250", "KWD"))
        assertEquals(1_250_000_000L, typedMinor("1,250,000", "KWD"))
        assertEquals(125_000L, typedMinor("1250,00", "ILS"))
        assertEquals(125L, typedMinor("1.250", "ILS"))
        // Marks that make no sense are no amount, rather than a guess.
        for (odd in listOf("1,2.50", "1,25,0", "1.250,000.5", "1,250.5,0", ",", ".")) assertNull(odd, typedMinor(odd, "ILS"))
    }

    @Test
    fun theRateCanTakeOverFromAFigureThatWasSaved() {
        val typed = dollars.copy(rate = null)
        val draft = draft(typed)
        assertEquals(Conversion(3_300, null, pending = false, Source.Typed), draft.conversion(rate))
        draft.useRate()
        assertEquals(Conversion(3_200, "3.2", pending = false, Source.Rate), draft.conversion(rate))
        assertEquals(Conversion(0, null, pending = true, Source.Waiting), draft.conversion(null))
        // A new correction still wins.
        draft.corrected = BigDecimal("35")
        assertEquals(Conversion(3_500, null, pending = false, Source.Typed), draft.conversion(rate))
    }

    @Test
    fun lettingGoOfACorrectionGoesBackToTheRateItWasSavedAt() {
        val draft = draft(dollars)
        draft.corrected = BigDecimal("35")
        draft.useRate()
        assertEquals(Conversion(3_300, "3.3", pending = false, Source.Kept), draft.conversion(rate))
    }

    @Test
    fun aCurrencyWithFewerDecimalsShowsWhatIsSaved() {
        val draft = draft()
        draft.chooseCurrency("KWD")
        draft.type("1.235")
        draft.chooseCurrency("USD")
        assertEquals("1.24", draft.expression)
        assertEquals(124L, draft.originalMinor)
    }

    @Test
    fun whatComesToMoreThanCanBeHeldIsNotSaved() = runBlocking {
        val draft = draft()
        draft.category = "c"
        draft.chooseCurrency("USD")
        draft.type("999999999")
        draft.found = Found(BigDecimal("1000000000000"), settled = true)
        assertEquals(MOST_MINOR + 1, draft.conversion().amount)
        assertNull(draft.build(Rates({ error("No rate is looked up") })))
    }
}
