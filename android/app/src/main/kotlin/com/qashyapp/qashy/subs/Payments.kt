package com.qashyapp.qashy.subs

import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.money.MOST_MINOR
import com.qashyapp.qashy.money.convert
import com.qashyapp.qashy.rates.Rates
import java.time.LocalDate

/**
 * The expense a subscription's next charge becomes: dated the day it was due, or today when paid
 * ahead of time. Its rate is what is on the phone now, and is fetched later when it isn't that
 * day's own. Its id names the charge, so that two phones marking the same one paid make one expense.
 */
suspend fun Subscription.payment(today: LocalDate, rates: Rates, home: String): Expense {
    val day = minOf(due, today)
    val found = rates.kept(currency, home, day)
    val amount = found?.let { convert(priceMinor, currency, home, it.rate) } ?: 0
    check(amount <= MOST_MINOR) { "More than an expense can hold" }
    val now = System.currentTimeMillis()
    return Expense(
        id = "paid:$id:${due.toEpochDay()}",
        categoryId = categoryId,
        name = name,
        logo = logo,
        amountMinor = amount,
        currency = currency,
        originalMinor = priceMinor,
        rate = found?.rate?.toPlainString()?.takeIf { currency != home },
        ratePending = found == null || !found.settled,
        day = day.toEpochDay(),
        createdAt = now,
        updatedAt = now,
        subscriptionId = id,
    )
}
