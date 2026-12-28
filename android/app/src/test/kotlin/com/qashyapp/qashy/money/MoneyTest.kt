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

    @Test
    fun aLittleIsNeverRoundedToNothing() {
        assertEquals("₪0.30", formatRounded(30, "ILS"))
        assertEquals("₪1", formatRounded(50, "ILS"))
        assertEquals("₪0", formatRounded(0, "ILS"))
        assertEquals("¥1", formatRounded(1, "JPY"))
    }

    @Test
    fun pastTheMostItStopsRatherThanThrows() {
        assertEquals(MOST_MINOR, toMinor(BigDecimal("10000000000000"), "ILS"))
        for (huge in listOf("10000000000000.01", "1e30", "1e999999999")) {
            assertEquals(huge, MOST_MINOR + 1, toMinor(BigDecimal(huge), "ILS"))
            assertEquals(huge, -(MOST_MINOR + 1), toMinor(BigDecimal("-$huge"), "ILS"))
        }
        assertEquals(0, toMinor(BigDecimal("1e-999999999"), "ILS"))
        assertEquals(1, toMinor(BigDecimal("0.005"), "ILS"))
    }

    @Test
    fun totalsStopRatherThanWrapRound() {
        assertEquals(Long.MAX_VALUE, addCapped(Long.MAX_VALUE, 1))
        assertEquals(Long.MIN_VALUE, addCapped(Long.MIN_VALUE, -1))
        assertEquals(3, addCapped(1, 2))
        assertEquals(Long.MAX_VALUE, timesCapped(MOST_MINOR, 100_000))
        assertEquals(Long.MIN_VALUE, timesCapped(-MOST_MINOR, 100_000))
        assertEquals(-6, timesCapped(-2, 3))
    }
}
