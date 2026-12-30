package com.qashyapp.qashy.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class NearbyRetryTest {
    @Test
    fun backoffGrowsAndIsCapped() {
        assertEquals(1_000L, retryMillis(1))
        assertEquals(2_000L, retryMillis(2))
        assertEquals(4_000L, retryMillis(3))
        assertEquals(8_000L, retryMillis(4))
        assertEquals(16_000L, retryMillis(5))
        assertEquals(30_000L, retryMillis(6))
        assertEquals(30_000L, retryMillis(100))
    }
}
