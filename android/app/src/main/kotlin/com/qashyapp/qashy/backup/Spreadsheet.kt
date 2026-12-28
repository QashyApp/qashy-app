package com.qashyapp.qashy.backup

import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.money.fromMinor
import java.time.LocalDate

/**
 * The expenses as CSV, oldest first. It starts with a byte order mark, or Excel would misread ₪ and
 * any name that isn't in Latin letters.
 */
fun spreadsheet(expenses: List<Expense>, categories: List<Category>, currency: String): ByteArray {
    val names = categories.associate { it.id to it.name }
    val text = StringBuilder("\uFEFF")
    fun row(vararg cells: String) {
        cells.joinTo(text, ",", postfix = "\r\n")
    }
    row("Date", "Name", "Category", "Amount", "Currency", "Original amount", "Original currency", "Rate")
    expenses.sortedWith(compareBy({ it.day }, { it.createdAt })).forEach {
        row(
            LocalDate.ofEpochDay(it.day).toString(),
            cell(it.name),
            cell(names[it.categoryId].orEmpty()),
            // Empty while it waits for a first rate: a 0 would be added up as if it were the figure.
            if (it.ratePending && it.rate == null) "" else fromMinor(it.amountMinor, currency).toPlainString(),
            currency,
            fromMinor(it.originalMinor, it.currency).toPlainString(),
            it.currency,
            it.rate.orEmpty(),
        )
    }
    return text.toString().toByteArray()
}

/** Text someone typed: quoted if need be, and never read as a formula by a spreadsheet. */
private fun cell(typed: String): String {
    val safe = if (typed.firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$typed" else typed
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${safe.replace("\"", "\"\"")}\"" else safe
}
