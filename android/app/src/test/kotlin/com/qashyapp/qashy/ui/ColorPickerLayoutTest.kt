package com.qashyapp.qashy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorPickerLayoutTest {
    @Test
    fun `one row of five keeps its old full width size`() {
        val layout = readyLayout(5, 320f)
        assertTrue(layout.single)
        assertEquals(5, layout.columns)
        assertEquals((320f - 8f * 4) / 5f, layout.size, 0.0001f)
    }

    @Test
    fun `nine accents wrap into two rows at a finger's width`() {
        val layout = readyLayout(9, 320f)
        assertFalse(layout.single)
        assertEquals(6, layout.columns)
        assertTrue(layout.size >= READY_TARGET)
        assertTrue(layout.columns * layout.size + (layout.columns - 1) * 8f <= 320f + 0.001f)
    }

    @Test
    fun `a narrow phone still gets finger sized swatches`() {
        val layout = readyLayout(9, 280f)
        assertFalse(layout.single)
        assertEquals(5, layout.columns)
        assertTrue(layout.size >= READY_TARGET)
        assertTrue(layout.columns * layout.size + (layout.columns - 1) * 8f <= 280f + 0.001f)
    }

    @Test
    fun `an empty list lays out nothing`() {
        val layout = readyLayout(0, 320f)
        assertTrue(layout.single)
        assertEquals(0, layout.columns)
    }
}
