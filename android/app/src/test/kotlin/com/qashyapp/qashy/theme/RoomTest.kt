package com.qashyapp.qashy.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomTest {
    @Test
    fun `a total takes the smaller size once it grows past eight characters`() {
        for (compact in listOf(0f, 1f)) {
            val room = Room(compact)
            assertEquals(room.total, room.totalFor("₪12,345"))
            assertEquals(room.total, room.totalFor("₪123,456"))
            assertEquals(room.longTotal, room.totalFor("₪1,234,567"))
            assertTrue(room.longTotal < room.total)
        }
        assertEquals(46f, Room(0f).total.value, 0.001f)
        assertEquals(38f, Room(0f).longTotal.value, 0.001f)
    }
}
