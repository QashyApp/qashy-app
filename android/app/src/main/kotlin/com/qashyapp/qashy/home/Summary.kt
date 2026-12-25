package com.qashyapp.qashy.home

import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.Expense
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** A stretch of days, both ends included. */
data class Days(val first: LocalDate, val last: LocalDate) {
    val count: Int get() = ChronoUnit.DAYS.between(first, last).toInt() + 1

    operator fun contains(day: LocalDate) = !day.isBefore(first) && !day.isAfter(last)
}

fun YearMonth.days() = Days(atDay(1), atEndOfMonth())

fun weekOf(day: LocalDate, start: DayOfWeek): Days {
    val first = day.with(TemporalAdjusters.previousOrSame(start))
    return Days(first, first.plusDays(6))
}

/**
 * How a budget stands. Amounts are minor units of the home currency. For a month that is over,
 * [daysLeft] and [elapsed] are null.
 */
data class Standing(
    val limit: Long,
    val spent: Long,
    val weekly: Boolean,
    val daysLeft: Int? = null,
    /** The part of the period that has gone by, today included. */
    val elapsed: Float? = null,
) {
    val left: Long get() = limit - spent

    /** How much is left beyond an even pace. Negative is over the pace. */
    val ahead: Long get() = left - Math.round(limit * (1.0 - (elapsed ?: 1f)))

    /** What can still be spent on each remaining day. */
    val perDay: Long get() = (left / maxOf(1, daysLeft ?: 1)).coerceAtLeast(0)

    val share: Float get() = if (limit <= 0) 1f else spent.toFloat() / limit
}

data class MonthSummary(
    /** Everything logged in the month. */
    val spent: Long,
    /** Null when no budget has anything to say about the month. */
    val standing: Standing?,
)

/** The days whose expenses [summarize] needs, and which [month] shows. */
fun daysNeeded(month: YearMonth, today: LocalDate, weekStart: DayOfWeek): Days {
    val days = month.days()
    if (month != YearMonth.from(today)) return days
    // A week can begin in the month before.
    return Days(minOf(days.first, weekOf(today, weekStart).first), days.last)
}

/**
 * The current month shows what is left of [budget], by the week or the month. A month that is over
 * shows how a monthly budget ended, unless the budget did not exist yet.
 */
fun summarize(
    month: YearMonth,
    today: LocalDate,
    weekStart: DayOfWeek,
    budget: Budget?,
    expenses: List<Expense>,
    zone: ZoneId = ZoneId.systemDefault(),
): MonthSummary {
    fun total(days: Days) = expenses
        .filter { LocalDate.ofEpochDay(it.day) in days }
        .sumOf { it.amountMinor }

    val spent = total(month.days())
    if (budget == null) return MonthSummary(spent, null)
    val weekly = budget.period == "week"

    if (month != YearMonth.from(today)) {
        val since = YearMonth.from(Instant.ofEpochMilli(budget.createdAt).atZone(zone))
        val standing = if (weekly || month < since) null else Standing(budget.amountMinor, spent, weekly = false)
        return MonthSummary(spent, standing)
    }

    val period = if (weekly) weekOf(today, weekStart) else month.days()
    val gone = Days(period.first, today).count
    return MonthSummary(
        spent,
        Standing(
            limit = budget.amountMinor,
            spent = total(period),
            weekly = weekly,
            daysLeft = period.count - gone,
            elapsed = gone.toFloat() / period.count,
        ),
    )
}
