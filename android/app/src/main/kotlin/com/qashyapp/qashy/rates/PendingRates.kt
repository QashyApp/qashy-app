package com.qashyapp.qashy.rates

import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.money.MOST_MINOR
import com.qashyapp.qashy.money.convert
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

/** Fills in the figures that were waiting for their day's rate. */
suspend fun Rates.fillPending(ledger: Ledger, home: String) {
    try {
        fill(ledger, home)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        // Locking closes the database under a fetch that was still on its way.
        if (ledger.isOpen) throw error
    }
}

private suspend fun Rates.fill(ledger: Ledger, home: String) {
    // Asked once for each currency and day, however many expenses share them.
    ledger.pendingExpenses().groupBy { it.currency to it.day }.forEach { (of, expenses) ->
        val (currency, day) = of
        val found = rate(currency, home, LocalDate.ofEpochDay(day)) ?: return@forEach
        val rate = found.rate.toPlainString()
        expenses.forEach { expense ->
            val amount = convert(expense.originalMinor, currency, home, found.rate)
            if (amount > MOST_MINOR || (amount == expense.amountMinor && rate == expense.rate && !found.settled)) return@forEach
            if (!ledger.isOpen) return
            // The fetch may have taken a while: an expense edited, deleted or locked away since is left alone.
            ledger.fillRate(expense, amount, rate, pending = !found.settled)
        }
    }
}
