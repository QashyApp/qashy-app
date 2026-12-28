package com.qashyapp.qashy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetLookTest {
    @Test
    fun `a widget's look comes back as it was`() {
        val looks = listOf(
            WidgetLook(),
            WidgetLook(WidgetChart.Days, filled = true),
            WidgetLook(WidgetChart.Tank, own = OwnLook(Style.Glass, 0)),
            WidgetLook(WidgetChart.Bar, own = OwnLook(Style.Flat, 64, accent = 0, background = 0xFFFFFF)),
            WidgetLook(WidgetChart.Ring, filled = true, kept = OwnLook(Style.Glass, 40, accent = 0x123456)),
        )
        looks.forEach { assertEquals(it, readWidgetLook(it.stored())) }
    }

    @Test
    fun `a look picked from the old list still shows as it did`() {
        assertEquals(WidgetLook(WidgetChart.Bar), readWidgetLook("Number"))
        assertEquals(WidgetLook(WidgetChart.Bar, filled = true), readWidgetLook("Accent"))
        assertEquals(WidgetLook(WidgetChart.Tank), readWidgetLook("Tank"))
        assertNull(readWidgetLook("Pie"))
    }
}
