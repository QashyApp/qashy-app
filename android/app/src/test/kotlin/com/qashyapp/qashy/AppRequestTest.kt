package com.qashyapp.qashy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppRequestTest {
    @Test
    fun requestsAreFoundAgainByName() {
        AppRequest.entries.forEach { assertEquals(it, AppRequest.named(it.name)) }
        assertNull(AppRequest.named(null))
        assertNull(AppRequest.named("SomethingElse"))
    }
}
