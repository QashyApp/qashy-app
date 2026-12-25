package com.qashyapp.qashy.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockDelayTest {

    @Test
    fun `right away locks at once`() {
        assertTrue(shouldLock(leftAt = 1_000, now = 1_000, delay = LockDelay.Now))
    }

    @Test
    fun `a delay waits for its full length`() {
        assertFalse(shouldLock(leftAt = 0, now = 59_999, delay = LockDelay.OneMinute))
        assertTrue(shouldLock(leftAt = 0, now = 60_000, delay = LockDelay.OneMinute))
    }

    @Test
    fun `a clock that went backwards locks`() {
        assertTrue(shouldLock(leftAt = 5_000, now = 10, delay = LockDelay.FiveMinutes))
    }
}
