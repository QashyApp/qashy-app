package com.qashyapp.qashy.expense

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.rates.Found
import com.qashyapp.qashy.rates.Rates
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseDraftStateTest {
    private val day1 = LocalDate.of(2026, 12, 30)
    private val day2 = LocalDate.of(2026, 12, 31)
    private val rate = Found(BigDecimal("3.2"), settled = true)
    private val noRates = Rates({ error("No rate is looked up") })

    private fun expense(day: LocalDate = day1) = Expense(
        "e", "c", "Old", null,
        amountMinor = 1_200, currency = "ILS", originalMinor = 1_200,
        rate = null, ratePending = false, day = day.toEpochDay(), createdAt = 10, updatedAt = 20,
    )

    @Test
    fun everyTypedFieldAndPickedDateSurvivesTheRoundTrip() = runBlocking {
        val draft = ExpenseDraft(null, "ILS", day1)
        draft.chooseCurrency("USD")
        "12+3%".forEach(draft::press)
        draft.corrected = BigDecimal("40.50")
        draft.chooseDay(day1.minusDays(3))
        draft.name.setTextAndPlaceCursorAtEnd("Coffee")
        draft.logo = "icon:restaurant"
        draft.category = "food"

        val restored = ExpenseDraft.restore(draft.toJson(), null, "ILS", day2)!!

        assertEquals("USD", restored.currency)
        assertEquals("12+3%", restored.expression)
        assertEquals(BigDecimal("40.50"), restored.corrected)
        assertEquals("Coffee", restored.name.text.toString())
        assertEquals("icon:restaurant", restored.logo)
        assertEquals("food", restored.category)
        assertEquals(day1.minusDays(3), restored.day)
        restored.found = rate
        assertEquals(day1.minusDays(3).toEpochDay(), restored.build(noRates, day2)!!.day)
    }

    @Test
    fun anUnpickedNewDateStillFollowsTodayAfterRestore() = runBlocking {
        val draft = ExpenseDraft(null, "ILS", day1)
        "12".forEach(draft::press)

        val restored = ExpenseDraft.restore(draft.toJson(), null, "ILS", day2)!!
        assertEquals(day2, restored.day)
        assertEquals(day2.toEpochDay(), restored.build(noRates, day2)!!.day)
    }

    @Test
    fun pickingTodaysDatePinsItAcrossARestore() {
        val draft = ExpenseDraft(null, "ILS", day1)
        "12".forEach(draft::press)
        draft.chooseDay(day1)

        val restored = ExpenseDraft.restore(draft.toJson(), null, "ILS", day2)!!
        assertEquals(day1, restored.day)
        restored.follow(day2)
        assertEquals(day1, restored.day)
    }

    @Test
    fun choosingTheRateOverATypedFigureSurvives() {
        val old = expense()
        val draft = ExpenseDraft(old, "ILS", day1)
        draft.chooseCurrency("USD")
        "10".forEach(draft::press)
        draft.corrected = BigDecimal("35")
        draft.useRate()

        val restored = ExpenseDraft.restore(draft.toJson(), old, "ILS", day1)!!
        val rate = Found(BigDecimal("3.2"), settled = true)
        assertNull(restored.corrected)
        assertEquals(Source.Rate, restored.conversion(rate).source)
    }

    @Test
    fun anEditSavesOnlyItsIdAndVersionAndReturnsWhileStillTheSame() {
        val old = expense()
        val json = ExpenseDraft(old, "ILS", day1).toJson()
        val o = JSONObject(json)
        assertEquals("e", o.getString("edit"))
        assertEquals(20L, o.getLong("at"))
        assertFalse(o.has("editing"))
        assertFalse(o.has("amountMinor"))
        assertFalse(o.has("createdAt"))

        assertNotNull(ExpenseDraft.restore(json, old, "ILS", day1))
        assertNull(ExpenseDraft.restore(json, old.copy(updatedAt = 21), "ILS", day1))
        assertNull(ExpenseDraft.restore(json, null, "ILS", day1))
    }

    @Test
    fun aPickedPictureIsDroppedAndNeverLeavesABrokenImageReference() {
        val draft = ExpenseDraft(null, "ILS", day1)
        draft.picture = PickedImage("image:new", byteArrayOf(1, 2, 3))
        draft.logo = "image:new"
        val json = draft.toJson()
        assertFalse(json.contains("image:new"))
        assertTrue(JSONObject(json).getBoolean("dropped"))
        val restored = ExpenseDraft.restore(json, null, "ILS", day1)!!
        assertNull(restored.logo)
        assertNull(restored.picture)

        // Editing one with its own picture falls back to the record's own safe id.
        val old = expense().copy(logo = "image:old")
        val editing = ExpenseDraft(old, "ILS", day1)
        editing.picture = PickedImage("image:new", byteArrayOf(1))
        editing.logo = "image:new"
        val edited = ExpenseDraft.restore(editing.toJson(), old, "ILS", day1)!!
        assertEquals("image:old", edited.logo)
    }

    @Test
    fun aNewDraftWithATypedHomeFigureDropsItWhenHomeCurrencyChanged() = runBlocking {
        val draft = ExpenseDraft(null, "ILS", day1)
        draft.chooseCurrency("EUR")
        "10".forEach(draft::press)
        draft.corrected = BigDecimal("37.42")

        val restored = ExpenseDraft.restore(draft.toJson(), null, "USD", day2)!!

        assertEquals("USD", restored.home)
        assertEquals("EUR", restored.currency)
        assertNull(restored.corrected)
        restored.found = Found(BigDecimal("4"), settled = true)
        assertEquals(Source.Rate, restored.conversion().source)
        assertEquals(4_000L, restored.build(noRates, day2)!!.amountMinor)
    }

    @Test
    fun aCurrencyChangeDropsEditsAndCarriesNewDrafts() {
        val draft = ExpenseDraft(null, "ILS", day1)
        draft.chooseCurrency("ILS")
        "50".forEach(draft::press)
        draft.corrected = BigDecimal("50")
        assertTrue(draft.changeHome("USD"))
        assertEquals("USD", draft.home)
        assertEquals("ILS", draft.currency)
        assertNull(draft.corrected)

        val old = expense()
        val edit = ExpenseDraft(old, "ILS", day1)
        assertFalse(edit.changeHome("USD"))
        assertEquals("ILS", edit.home)
        assertNull(ExpenseDraft.restore(edit.toJson(), old, "USD", day1))
        val restoredNew = ExpenseDraft.restore(draft.toJson(), null, "EUR", day2)!!
        assertEquals("EUR", restoredNew.home)
        assertEquals("ILS", restoredNew.currency)
    }
}
