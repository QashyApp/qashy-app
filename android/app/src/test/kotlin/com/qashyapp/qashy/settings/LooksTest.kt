package com.qashyapp.qashy.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class LooksTest {
    private fun rows(vararg widths: Int) = twoRows(widths.toList(), room = 100, gap = 10)

    @Test
    fun `the first row fills, then the second`() {
        assertEquals(listOf(0, 0), rows(40, 50))
        assertEquals(listOf(0, 0, 1, 1), rows(40, 50, 40, 50))
    }

    @Test
    fun `past two rows each joins the shorter one`() {
        // Rows of 100 and 90: the fifth joins the second, which is then the longer, and so on.
        assertEquals(listOf(0, 0, 1, 1, 1, 0, 0), rows(45, 45, 40, 40, 50, 30, 30))
    }

    @Test
    fun `adding one leaves the others where they were`() {
        val widths = listOf(45, 45, 40, 40, 50, 30, 30, 80, 20, 60)
        for (count in 1 until widths.size) {
            assertEquals(twoRows(widths.take(count), 100, 10), twoRows(widths, 100, 10).take(count))
        }
    }

    @Test
    fun `one wider than the room still has its own row`() {
        assertEquals(listOf(0, 1, 0), rows(150, 160, 20))
    }
}
