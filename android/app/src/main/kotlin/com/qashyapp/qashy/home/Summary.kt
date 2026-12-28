package com.qashyapp.qashy.home

import com.qashyapp.qashy.budget.BudgetKind
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.budget.Spending
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.budget.days
import com.qashyapp.qashy.budget.kind
import com.qashyapp.qashy.budget.standing
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class MonthSummary(
    /** Everything logged in the month. */
    val spent: Long,
    /** Null when no budget has anything to say about the month. */
    val standing: Standing?,
)

/**
 * How this budget stands for [month]. The current month shows what is left, whatever the period. A
 * month that is over shows how a monthly budget ended, and nothing for one that did not exist yet.
 */
fun Plan.standingFor(
    month: YearMonth,
    today: LocalDate,
    weekStart: DayOfWeek,
    spending: Spending,
    zone: ZoneId = ZoneId.systemDefault(),
): Standing? = when {
    month == YearMonth.from(today) -> standing(today, today, spending, weekStart)
    budget.kind != BudgetKind.Month -> null
    month < YearMonth.from(Instant.ofEpochMilli(budget.createdAt).atZone(zone)) -> null
    else -> standing(month.atDay(1), today, spending, weekStart)
}

fun summarize(
    month: YearMonth,
    today: LocalDate,
    weekStart: DayOfWeek,
    plan: Plan?,
    spending: Spending,
    zone: ZoneId = ZoneId.systemDefault(),
): MonthSummary {
    val standing = plan?.standingFor(month, today, weekStart, spending, zone)
    return MonthSummary(spending.over(month.days(), emptySet()), standing)
}
