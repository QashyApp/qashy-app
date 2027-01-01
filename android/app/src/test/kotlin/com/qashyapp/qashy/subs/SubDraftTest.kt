package com.qashyapp.qashy.subs

import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.db.uncategorized
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SubDraftTest {
    private val today = LocalDate.of(2027, 2, 1)

    private fun copy(of: com.qashyapp.qashy.db.Subscription) =
        SubDraft(null, "ILS", today).apply { copy(of, today) }.build(today)!!

    @Test
    fun aCopyKeepsTheBillingDay() {
        // On the 31st, so that February's charge falls on the 28th.
        val sub = subscription(LocalDate.of(2027, 1, 31), settled = 1)
        val copy = copy(sub)
        assertEquals(LocalDate.of(2027, 2, 28), copy.due)
        assertEquals(LocalDate.of(2027, 3, 31), copy.chargeDay(copy.settled + 1))
    }

    @Test
    fun aCopyDatedBackCountsFromTheDatePicked() {
        // Its next charge is overdue, and that day is picked again for the copy.
        val sub = subscription(LocalDate.of(2026, 9, 5), settled = 4)
        val draft = SubDraft(null, "ILS", today).apply { copy(sub, today) }
        draft.next = sub.due
        assertEquals(listOf(LocalDate.of(2027, 1, 5)), draft.past(today))
        // Saving marks the first charges of what is built, so its first has to be the one listed.
        assertEquals(LocalDate.of(2027, 1, 5), draft.build(today)!!.chargeDay(0))
    }

    @Test
    fun aPriceIsShownAsItWillBeSavedInTheNewCurrency() {
        val draft = SubDraft(null, "KWD", today)
        "1.235".forEach(draft::press)
        draft.chooseCurrency("USD")
        assertEquals("1.24", draft.expression)
        assertEquals(124L, draft.priceMinor)
    }

    @Test
    fun onlyActiveOnesWithoutARateAreCountedAsLeftOut() {
        fun state(vararg items: SubItem) = SubsState(items.toList(), emptyList(), 0, 0, 0, 0, emptyList())
        val sub = subscription(today)
        assertEquals(1, state(SubItem(sub, 100), SubItem(sub, null), SubItem(sub.copy(paused = true), null)).unpriced)
        assertEquals(2, state(SubItem(sub, null), SubItem(sub, null)).unpriced)
        // Too little to come to anything is still counted.
        assertEquals(0, state(SubItem(sub, 0)).unpriced)
    }

    @Test
    fun aCopyOfAnOverdueOneStartsToday() {
        val copy = copy(subscription(LocalDate.of(2027, 1, 15), paused = true, remindDays = 3))
        assertEquals(today, copy.due)
        assertEquals(0, copy.settled)
        assertFalse(copy.paused)
        assertEquals(3, copy.remindDays)
    }

    @Test
    fun aNameALogoAndACategoryAreAllOptional() {
        val draft = SubDraft(null, "ILS", today)
        "50".forEach(draft::press)
        val sub = draft.build(today)!!
        assertEquals("", sub.name)
        assertNull(sub.logo)
        assertEquals(UNCATEGORIZED, sub.categoryId)
        // A price is still needed.
        assertNull(SubDraft(null, "ILS", today).build(today))
    }

    @Test
    fun anUnnamedSubscriptionShowsItsCategoryOrUncategorized() {
        val unnamed = subscription(today).copy(name = "", logo = null, categoryId = UNCATEGORIZED)
        val food = Category("c", "Food", "icon:x", 0, 0, 0)
        assertEquals("Food", SubItem(unnamed.copy(categoryId = "c"), 100).title(food))
        assertEquals("Uncategorized", SubItem(unnamed, 100).title(null))
        assertEquals("Uncategorized", SubItem(unnamed, 100).title(uncategorized))
        assertEquals("Gym", SubItem(unnamed.copy(name = "Gym"), 100).title(uncategorized))
    }
}
