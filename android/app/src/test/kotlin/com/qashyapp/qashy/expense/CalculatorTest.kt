package com.qashyapp.qashy.expense

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorTest {
    private fun type(keys: String, decimals: Int = 2, from: String = "") =
        keys.fold(from) { typed, key -> Calculator.press(typed, key, decimals) }

    private fun total(expression: String) = Calculator.total(expression, 2).toPlainString()

    @Test
    fun aPercentageIsOfTheTotalSoFar() {
        assertEquals("51.50", total("50+3%"))
        assertEquals("90.00", total("100-10%"))
        assertEquals("126.00", total("100+20+5%"))
    }

    @Test
    fun thousandsAreMarkedButNeverWhatFollowsAPoint() {
        assertEquals("800,000", Calculator.grouped("800000"))
        assertEquals("999", Calculator.grouped("999"))
        assertEquals("1,234.5678+1,000-999,999.%", Calculator.grouped("1234.5678+1000-999999.%"))
    }

    @Test
    fun clearingTakesTheWholeExpression() {
        assertEquals("", Calculator.press("12.5+3", Calculator.CLEAR, 2))
    }

    @Test
    fun addsExactlyWhereBinaryFractionsWouldNot() {
        assertEquals("0.30", total("0.1+0.2"))
        assertEquals("10.01", total("10.004+0.001"))
    }

    @Test
    fun aHalfRoundsUp() {
        // 0.5% of 1.00 is half an agora.
        assertEquals("1.01", total("1+0.5%"))
    }

    @Test
    fun anUnfinishedSumCountsWhatIsThere() {
        assertEquals("50.00", total("50+"))
        assertEquals("0.00", total(""))
    }

    @Test
    fun keysThatMakeNoSenseDoNothing() {
        assertEquals("", type("+"))
        assertEquals("5", type("5%"))
        assertEquals("5-", type("5+-"))
        assertEquals("5.25", type("5.2.57"))
        assertEquals("50+3%", type("50+3%9"))
        assertEquals("123456789", type("1234567890"))
        assertEquals("7", type("07"))
        assertEquals("0.5", type(".5"))
    }

    @Test
    fun aCurrencyWithoutDecimalsTakesNone() {
        assertEquals("125", type("12.5", decimals = 0))
    }

    @Test
    fun aCurrencyWithFewerDecimalsShowsWhatItWillSave() {
        assertEquals("1.24", Calculator.fit("1.235", 2))
        assertEquals("13", Calculator.fit("12.50", 0))
        assertEquals("12", Calculator.fit("12.", 0))
        // Nothing, or less, is no amount.
        assertEquals("", Calculator.fit("5-9.5", 0))
        assertEquals("", Calculator.fit("0.4", 0))
        // What fits is left as typed.
        assertEquals("10+3%", Calculator.fit("10+3%", 0))
        assertEquals("1.23+4.5%", Calculator.fit("1.23+4.5%", 2))
        assertEquals("1.23", Calculator.fit("1.23", 3))
        // Even one restored from a backup, past what can be typed.
        assertEquals("1234567891", Calculator.fit("1234567890.5", 0))
    }

    @Test
    fun equalsReplacesTheSumWithItsResult() {
        assertEquals("51.50", type("50+3%="))
        assertEquals("20", type("15+5="))
        assertEquals("", type("5-9="))
    }

    @Test
    fun deleteTakesBackOneKey() {
        assertEquals("50+", type("50+3<"))
    }

    @Test
    fun percentagesCantRunPastTheMost() {
        val typed = type("9999999+9999999%=+9999999%")
        assertTrue(Calculator.total(typed, 2) <= BigDecimal(999_999_999))
        // What is there can still be taken back, key by key.
        assertEquals("", type("<".repeat(typed.length), from = typed))
    }
}
