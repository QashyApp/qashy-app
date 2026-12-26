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
    ledger.pendingExpenses().forEach { expense ->
        val found = rate(expense.currency, home, LocalDate.ofEpochDay(expense.day)) ?: return@forEach
        val amount = convert(expense.originalMinor, expense.currency, home, found.rate)
        val rate = found.rate.toPlainString()
        if (amount > MOST_MINOR || (amount == expense.amountMinor && rate == expense.rate && !found.settled)) return@forEach
        if (!ledger.isOpen) return
        // The fetch may have taken a while: an expense edited, deleted or locked away since is left alone.
        ledger.fillRate(expense, amount, rate, pending = !found.settled)
    }
}
