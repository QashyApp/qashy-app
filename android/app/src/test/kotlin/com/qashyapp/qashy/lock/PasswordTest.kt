package com.qashyapp.qashy.lock

import org.junit.Assert.assertEquals
import org.junit.Test

class PasswordTest {

    @Test
    fun `strength follows length and variety`() {
        assertEquals(0, passwordStrength("Ab1!xyz"))
        assertEquals(1, passwordStrength("mapleriv"))
        assertEquals(2, passwordStrength("mapleriver"))
        assertEquals(3, passwordStrength("maple river 42"))
    }

    @Test
    fun `a few characters over and over are weak at any length`() {
        assertEquals(1, passwordStrength("aaaaaaaaaaaaaa"))
        assertEquals(1, passwordStrength("aA1!aA1!aA1!aA1!"))
    }
}
