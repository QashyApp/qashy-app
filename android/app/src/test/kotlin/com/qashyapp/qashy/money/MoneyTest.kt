package com.qashyapp.qashy.money

import java.math.BigDecimal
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

    @Test
    fun halfAUnitRoundsUp() {
        assertEquals(1_001, toMinor(BigDecimal("10.005"), "ILS"))
        assertEquals(11, toMinor(BigDecimal("10.5"), "JPY"))
    }

    @Test
    fun conversionMovesBetweenDifferentDecimals() {
        // $10.99 at 3.7005 shekels, and ¥1200 at 0.0231.
        assertEquals(4_067, convert(1_099, "USD", "ILS", BigDecimal("3.7005")))
        assertEquals(2_772, convert(1_200, "JPY", "ILS", BigDecimal("0.0231")))
    }

    @Test
    fun decimalsShowOnlyWhenThereAreAny() {
        assertEquals("₪3,500", formatMoney(350_000, "ILS"))
        assertEquals("₪12.50", formatMoney(1_250, "ILS"))
        assertEquals("¥1,200", formatMoney(1_200, "JPY"))
        assertEquals("₪12", formatRounded(1_249, "ILS"))
    }
}
