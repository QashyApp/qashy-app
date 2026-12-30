package com.qashyapp.qashy.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Test

class NoticesTest {
    private fun scope() = CoroutineScope(Dispatchers.Unconfined)

    @Test
    fun `replacing or clearing a notice runs its cleanup`() {
        val scope = scope()
        var closed = 0
        val notices = Notices(scope) { closed++ }

        notices.show(Notice(1))
        notices.show(Notice(2))
        assertEquals(1, closed)
        notices.clear()
        assertEquals(2, closed)
        notices.show(Notice(3, undo = {}))
        notices.show(Notice(4))
        assertEquals(3, closed)
        notices.clear()
        scope.cancel()
    }

    @Test
    fun `a still offered Undo keeps cleanup away until it goes`() {
        val scope = scope()
        var closed = 0
        val notices = Notices(scope) { closed++ }

        notices.show(Notice(1, undo = {}))
        notices.show(Notice(2, undo = {}))
        assertEquals(0, closed)
        notices.clear()
        assertEquals(1, closed)
        scope.cancel()
    }

    @Test
    fun `Undo runs before cleanup`() {
        val scope = scope()
        val order = mutableListOf<String>()
        val notices = Notices(scope) { order += "clean" }

        notices.show(Notice(1, undo = { order += "undo" }))
        notices.undo()
        assertEquals(listOf("undo", "clean"), order)
        scope.cancel()
    }
}
