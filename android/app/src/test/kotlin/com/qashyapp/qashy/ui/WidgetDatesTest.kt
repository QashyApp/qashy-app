package com.qashyapp.qashy.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetDatesTest {
    private val today = LocalDate.of(2026, 12, 30)
    private val first = LocalDate.of(2026, 12, 20)
    private val last = LocalDate.of(2027, 1, 20)

    private val widths = mapOf(
        "20 Dec" to 35.7f,
        "20 Jan 2027" to 62.2f,
        "20 Jan" to 33.9f,
    )

    @Test
    fun `a roomy widget keeps both years as written`() {
        val ends = widgetDayLabels(first, last, today, 160f, 8f) { widths.getValue(it) }
        assertEquals("20 Dec", ends.first)
        assertEquals("20 Jan 2027", ends.last)
        assertEquals(160f, ends.room, 0f)
    }

    @Test
    fun `a narrow widget across a year boundary uses day and month`() {
        val ends = widgetDayLabels(first, last, today, 82f, 8f) { widths.getValue(it) }
        assertEquals("20 Dec", ends.first)
        assertEquals("20 Jan", ends.last)
        assertEquals(37f, ends.room, 0.001f)
        // Each fits its half without squeezing.
        listOfNotNull(ends.first, ends.last).forEach { assertEquals(true, widths.getValue(it) <= ends.room) }
    }

    @Test
    fun `a label too wide for its half is left out`() {
        val uneven = mapOf("20 Dec" to 10f, "20 Jan 2027" to 62.2f, "20 Jan" to 100f)
        val ends = widgetDayLabels(first, last, today, 60f, 8f) { uneven.getValue(it) }
        assertEquals("20 Dec", ends.first)
        assertNull(ends.last)
    }

    @Test
    fun `nothing is drawn when even a short label cannot read`() {
        val ends = widgetDayLabels(first, last, today, 30f, 8f) { 60f }
        assertNull(ends.first)
        assertNull(ends.last)
    }
}
