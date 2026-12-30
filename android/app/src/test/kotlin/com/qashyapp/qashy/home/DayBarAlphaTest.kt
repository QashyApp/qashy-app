package com.qashyapp.qashy.home

import org.junit.Assert.assertEquals
import org.junit.Test

class DayBarAlphaTest {
    @Test
    fun `every bar is full strength within budget`() {
        DayState.entries.forEach { state ->
            assertEquals(1f, dayBarAlpha(state, over = false, hasToday = true), 0f)
        }
    }

    @Test
    fun `over budget today stays full red while past bars wash`() {
        assertEquals(1f, dayBarAlpha(DayState.Today, over = true, hasToday = true), 0f)
        assertEquals(0.55f, dayBarAlpha(DayState.Past, over = true, hasToday = true), 0f)
        // Days to come are stubs, drawn by another branch.
        assertEquals(1f, dayBarAlpha(DayState.Ahead, over = true, hasToday = true), 0f)
    }

    @Test
    fun `a past period has no today to stand out, so none wash`() {
        DayState.entries.forEach { state ->
            assertEquals(1f, dayBarAlpha(state, over = true, hasToday = false), 0f)
        }
    }
}
