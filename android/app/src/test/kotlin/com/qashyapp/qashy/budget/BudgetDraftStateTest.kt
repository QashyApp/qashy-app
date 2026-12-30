package com.qashyapp.qashy.budget

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetDraftStateTest {
    private val day1 = LocalDate.of(2026, 12, 30)
    private val day2 = LocalDate.of(2026, 12, 31)

    private fun plan(amount: Long = 10_000) = Plan(
        Budget("b", amount, "month", createdAt = 1, updatedAt = 2),
        categories = setOf("food"),
        limits = listOf(BudgetLimit("b", day1.toEpochDay() - 5, 8_000)),
    )

    @Test
    fun everyTypedFieldSurvivesTheRoundTrip() {
        val draft = BudgetDraft(null, "ILS", day1, wasOnHome = false)
        "350".forEach(draft::press)
        draft.name.setTextAndPlaceCursorAtEnd("Food")
        draft.kind = BudgetKind.Custom
        draft.chooseFirst(day1.minusDays(4))
        draft.chooseLast(day1.plusDays(20))
        draft.repeats = true
        draft.limited = true
        draft.categories = setOf("food", "fun")
        draft.carries = true
        draft.onHome = true

        val restored = BudgetDraft.restore(draft.toJson(), null, "ILS", day2)!!

        assertEquals("350", restored.expression)
        assertEquals("Food", restored.name.text.toString())
        assertEquals(BudgetKind.Custom, restored.kind)
        assertEquals(day1.minusDays(4), restored.first)
        assertEquals(day1.plusDays(20), restored.last)
        assertTrue(restored.repeats)
        assertTrue(restored.limited)
        assertEquals(setOf("food", "fun"), restored.categories)
        assertTrue(restored.carries)
        assertTrue(restored.onHome)
        assertEquals("ILS", restored.currency)
    }

    @Test
    fun unpickedNewDatesFollowTodayWhilePickedOnesStay() {
        val open = BudgetDraft(null, "ILS", day1, wasOnHome = false)
        val openJson = JSONObject(open.toJson())
        assertFalse(openJson.getBoolean("firstPicked"))
        assertFalse(openJson.getBoolean("lastPicked"))
        val restoredOpen = BudgetDraft.restore(open.toJson(), null, "ILS", day2)!!
        assertEquals(day2, restoredOpen.first)
        assertEquals(day2.plusDays(13), restoredOpen.last)

        val picked = BudgetDraft(null, "ILS", day1, wasOnHome = false).apply {
            chooseLast(day1.plusDays(30))
        }
        val restoredPicked = BudgetDraft.restore(picked.toJson(), null, "ILS", day2)!!
        assertEquals(day2, restoredPicked.first)
        assertEquals(day1.plusDays(30), restoredPicked.last)
    }

    @Test
    fun editingOnlyReturnsWhileThePlanIsStillTheSameVersionAndMarks() {
        val old = plan()
        val json = BudgetDraft(old, "ILS", day1, wasOnHome = true).toJson()
        val o = JSONObject(json)
        assertEquals("b", o.getString("edit"))
        assertEquals(2L, o.getLong("at"))
        assertFalse(o.has("editing"))

        val same = BudgetDraft.restore(json, old, "ILS", day2)
        assertNotNull(same)
        assertTrue(same!!.onHome)
        // A budget row's updatedAt does not change when a category or past amount is dropped.
        assertNull(BudgetDraft.restore(json, old.copy(budget = old.budget.copy(updatedAt = 3)), "ILS", day1))
        assertNull(BudgetDraft.restore(json, old.copy(categories = setOf("fun")), "ILS", day1))
        assertNull(BudgetDraft.restore(json, old.copy(limits = emptyList()), "ILS", day1))
        assertNull(BudgetDraft.restore(json, null, "ILS", day1))
    }

    @Test
    fun aCopyStaysANewBudgetAndKeepsItsDates() {
        val old = Plan(
            Budget("b", 10_000, "custom", createdAt = 1, updatedAt = 2, firstDay = day1.minusDays(1).toEpochDay(), lastDay = day1.plusDays(5).toEpochDay(), repeats = true),
            categories = setOf("food"),
        )
        val draft = BudgetDraft(null, "ILS", day1, wasOnHome = false).apply { copy(old, day1) }
        val json = draft.toJson()
        assertFalse(JSONObject(json).has("edit"))
        val restored = BudgetDraft.restore(json, null, "ILS", day2)!!
        assertNull(restored.editing)
        assertEquals(day1.minusDays(1), restored.first)
        assertEquals(day1.plusDays(5), restored.last)
        assertEquals("100", restored.expression)
    }

    @Test
    fun aCurrencyChangeDropsEditsAndCarriesNewDrafts() {
        val new = BudgetDraft(null, "ILS", day1, wasOnHome = false)
        assertTrue(new.changeCurrency("USD"))
        assertEquals("USD", new.currency)
        val restoredNew = BudgetDraft.restore(new.toJson(), null, "EUR", day2)!!
        assertEquals("EUR", restoredNew.currency)

        val old = plan()
        val edit = BudgetDraft(old, "ILS", day1, wasOnHome = false)
        assertFalse(edit.changeCurrency("USD"))
        assertEquals("ILS", edit.currency)
        assertNull(BudgetDraft.restore(edit.toJson(), old, "USD", day1))
        val copied = BudgetDraft(null, "ILS", day1, wasOnHome = false).apply { copy(old, day1) }
        assertTrue(copied.changeCurrency("USD"))
        assertEquals("USD", copied.currency)
    }
}
