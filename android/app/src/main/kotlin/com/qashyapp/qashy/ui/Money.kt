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
