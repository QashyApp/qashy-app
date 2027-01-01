package com.qashyapp.qashy.home

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthPagerTest {
    private val december = YearMonth.of(2026, 12)
    private val january = YearMonth.of(2027, 1)

    @Test
    fun aPastMonthStaysOnItsMonthWhenTheMonthRollsOver() {
        val page = monthPage(YearMonth.of(2026, 11), december)
        assertEquals(1, page)
        val remembered = rememberedMonth(page, december)
        assertEquals("2026-11", remembered)
        // A new month later, the same page number would be December, so it moves back one.
        assertEquals(2, restoredPage(remembered, january, back = 12))
        assertEquals(YearMonth.of(2026, 11), pageMonth(2, january))
    }

    @Test
    fun theCurrentMonthFollowsANewOne() {
        assertNull(rememberedMonth(0, december))
        assertEquals(0, restoredPage(null, january, back = 12))
        assertEquals(january, pageMonth(0, january))
    }

    @Test
    fun rotationKeepsTheMonth() {
        val remembered = rememberedMonth(2, december)
        assertEquals(2, restoredPage(remembered, december, back = 12))
        assertEquals(YearMonth.of(2026, 10), pageMonth(2, december))
    }

    @Test
    fun anOlderFirstMonthDoesNotMoveThePage() {
        val remembered = rememberedMonth(2, december)
        assertEquals(2, restoredPage(remembered, december, back = 20))
        assertEquals(YearMonth.of(2026, 10), pageMonth(2, december))
    }

    @Test
    fun aPastMonthStaysOverSeveralMonths() {
        val remembered = rememberedMonth(monthPage(YearMonth.of(2026, 11), december), december)
        val march = YearMonth.of(2027, 3)
        assertEquals(4, restoredPage(remembered, march, back = 24))
        assertEquals(YearMonth.of(2026, 11), pageMonth(4, march))
    }

    @Test
    fun aMonthBeyondTheOldestShownFallsBackToIt() {
        // Older expenses were deleted, so Home can only reach back to October.
        val remembered = rememberedMonth(3, december)
        assertEquals(2, restoredPage(remembered, december, back = 2))
        assertEquals(YearMonth.of(2026, 10), pageMonth(2, december))
    }

    @Test
    fun aRememberedMonthThatCannotBeReadFallsBackToTheCurrentOne() {
        assertEquals(0, restoredPage("not-a-month", december, back = 12))
    }
}
