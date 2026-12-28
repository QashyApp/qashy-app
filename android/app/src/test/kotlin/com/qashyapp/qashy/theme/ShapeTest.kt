package com.qashyapp.qashy.theme

import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.data.Corners
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShapeTest {
    private val sizes = (0..60).map { it.dp }

    @Test
    fun `round leaves the app as it was drawn`() {
        sizes.forEach { assertEquals(it, Corners.Round.of(it)) }
        // Material's sheets and dialogs too.
        assertEquals(Shapes(), materialShapes(Corners.Round))
    }

    @Test
    fun `no corner grows as they get sharper`() {
        sizes.forEach {
            assertTrue(Corners.Soft.of(it) <= it)
            assertTrue(Corners.Sharp.of(it) <= Corners.Soft.of(it))
        }
    }

    @Test
    fun `a change glides from one to the next`() {
        assertEquals(26.dp, corner(32.dp, 0.5f))
        assertEquals(14.dp, corner(32.dp, 1.5f))
        // A spring may run a little past either end.
        assertEquals(32.dp, corner(32.dp, -0.1f))
        assertEquals(8.dp, corner(32.dp, 2.1f))
    }
}
