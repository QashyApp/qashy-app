package com.qashyapp.qashy.ui

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** A whole amount with its currency symbol, such as ₪3,500. For display only. */
fun formatWhole(amount: Int, code: String): String =
    NumberFormat.getCurrencyInstance(Locale.US).run {
        currency = Currency.getInstance(code)
        maximumFractionDigits = 0
        minimumFractionDigits = 0
        format(amount)
    }

fun currencySymbol(code: String): String = Currency.getInstance(code).getSymbol(Locale.US)

/** Money is stored as a whole number of the currency's smallest unit: ₪12.50 is 1250, ¥12 is 12. */
fun toMinor(whole: Int, currency: String): Long {
    var minor = whole.toLong()
    repeat(Currency.getInstance(currency).defaultFractionDigits.coerceAtLeast(0)) { minor *= 10 }
    return minor
}
