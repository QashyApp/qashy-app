package com.qashyapp.qashy.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** How many decimals a currency has: 2 for shekels, 0 for yen. */
fun fractionDigits(code: String): Int = Currency.getInstance(code).defaultFractionDigits.coerceAtLeast(0)

fun currencySymbol(code: String): String = Currency.getInstance(code).getSymbol(Locale.US)

/** Money is stored as a whole number of the currency's smallest unit: ₪12.50 is 1250, ¥12 is 12. */
fun toMinor(amount: BigDecimal, code: String): Long =
    amount.movePointRight(fractionDigits(code)).setScale(0, RoundingMode.HALF_UP).longValueExact()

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

/** Rounded to whole units, for totals and estimates. */
fun formatRounded(minor: Long, code: String): String =
    format(fromMinor(minor, code).setScale(0, RoundingMode.HALF_UP), code, 0)

private fun format(amount: BigDecimal, code: String, digits: Int): String =
    NumberFormat.getCurrencyInstance(Locale.US).run {
        currency = Currency.getInstance(code)
        maximumFractionDigits = digits
        minimumFractionDigits = digits
        format(amount)
    }

/** "312.50" with cents, "312" without: an amount as it would have been typed. */
fun BigDecimal.plain(): String =
    if (stripTrailingZeros().scale() <= 0) toBigInteger().toString() else toPlainString()
