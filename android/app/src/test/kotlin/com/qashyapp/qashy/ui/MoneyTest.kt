package com.qashyapp.qashy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    @Test
    fun amountsAreStoredInEachCurrencysSmallestUnit() {
        assertEquals(350_000, toMinor(3_500, "ILS"))
        assertEquals(3_500, toMinor(3_500, "JPY"))
        assertEquals(3_500_000, toMinor(3_500, "KWD"))
    }

    @Test
    fun largeAmountsDoNotOverflow() {
        assertEquals(214_748_364_700, toMinor(Int.MAX_VALUE, "USD"))
    }
}
