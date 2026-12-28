package com.qashyapp.qashy.setup

import com.qashyapp.qashy.data.BarStyle
import com.qashyapp.qashy.data.Corners
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.PlusPlace
import com.qashyapp.qashy.data.Style
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadyLooksTest {
    @Test
    fun `the ready-made looks change the style and the bar alone`() {
        val mine = Look(corners = Corners.Sharp, names = false)
        assertEquals(mine.copy(style = Style.Glass, bar = BarStyle.Pill, plus = PlusPlace.Beside), mine.inGlass())
        assertEquals(mine, mine.inGlass().inFlat(mine))
    }

    @Test
    fun `flat goes back to the bar it was, unless that was glass`() {
        val mine = Look(bar = BarStyle.Pill, plus = PlusPlace.Middle)
        assertEquals(mine, mine.inGlass().inFlat(mine))
        assertEquals(Look(), Look().inGlass().inFlat(Look().inGlass()))
    }
}
