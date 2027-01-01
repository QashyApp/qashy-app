package com.qashyapp.qashy.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** How many decimals a currency has: 2 for shekels, 0 for yen. */
fun fractionDigits(code: String): Int = Currency.getInstance(code).defaultFractionDigits.coerceAtLeast(0)

fun currencySymbol(code: String): String = Currency.getInstance(code).getSymbol(Locale.US)

/**
 * The most one amount may come to, in the currency's smallest unit: far past any real one, and small
 * enough that the sums worked out from amounts stay numbers.
 */
const val MOST_MINOR = 1_000_000_000_000_000L

/**
 * Money is stored as a whole number of the currency's smallest unit: ₪12.50 is 1250, ¥12 is 12.
 * Past [MOST_MINOR] it gives one step beyond it, so that too much can be told and never wraps round.
 */
fun toMinor(amount: BigDecimal, code: String): Long {
    val beyond = (MOST_MINOR + 1) * amount.signum()
    // Told by its size before it is moved or rounded, either of which writes a huge exponent out in full.
    val digits = amount.precision().toLong() - amount.scale() + fractionDigits(code)
    if (digits > 19) return beyond
    if (digits < 0) return 0
    val minor = amount.movePointRight(fractionDigits(code)).setScale(0, RoundingMode.HALF_UP)
    return if (minor.abs() <= BigDecimal.valueOf(MOST_MINOR)) minor.longValueExact() else beyond
}

/** A sum that stops at the end of what a number holds rather than wrap round to the other. */
fun addCapped(a: Long, b: Long): Long {
    val sum = a + b
    return if ((a xor sum) and (b xor sum) < 0) if (a < 0) Long.MIN_VALUE else Long.MAX_VALUE else sum
}

fun timesCapped(amount: Long, count: Int): Long =
    if (Math.multiplyHigh(amount, count.toLong()) == (amount * count shr 63)) {
        amount * count
    } else if ((amount < 0) == (count < 0)) {
        Long.MAX_VALUE
    } else {
        Long.MIN_VALUE
    }

fun toMinor(whole: Int, code: String): Long = toMinor(BigDecimal(whole), code)

fun fromMinor(minor: Long, code: String): BigDecimal = BigDecimal.valueOf(minor, fractionDigits(code))

/** [minor] of one currency in another, at [rate] units of [to] for one unit of [from]. */
fun convert(minor: Long, from: String, to: String, rate: BigDecimal): Long =
    toMinor(fromMinor(minor, from) * rate, to)

/** Such as ₪3,500 or ₪12.50: the decimals only show when there are any. */
fun formatMoney(minor: Long, code: String): String {
    val digits = fractionDigits(code)
    val whole = minor % BigDecimal.ONE.movePointRight(digits).toLong() == 0L
    return format(fromMinor(minor, code), code, if (whole) 0 else digits)
}

/** A whole amount with its currency symbol, such as ₪3,500. */
fun formatWhole(amount: Int, code: String): String = format(BigDecimal(amount), code, 0)

/** Rounded to whole units, for totals and estimates. What would round to nothing keeps its decimals. */
fun formatRounded(minor: Long, code: String): String {
    val whole = fromMinor(minor, code).setScale(0, RoundingMode.HALF_UP)
    return if (whole.signum() == 0) formatMoney(minor, code) else format(whole, code, 0)
}

private val formats = object : ThreadLocal<NumberFormat>() {
    override fun initialValue(): NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)
}

private fun format(amount: BigDecimal, code: String, digits: Int): String =
    formats.get()!!.run {
        currency = Currency.getInstance(code)
        maximumFractionDigits = digits
        minimumFractionDigits = digits
        format(amount)
    }

/** "312.50" with cents, "312" without: an amount as it would have been typed. */
fun BigDecimal.plain(): String =
    if (stripTrailingZeros().scale() <= 0) toBigInteger().toString() else toPlainString()
