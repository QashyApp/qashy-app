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
 * The current month shows what is left of [plan], whatever its period. A month that is over shows
 * how a monthly budget ended, unless the budget did not exist yet.
 */
fun summarize(
    month: YearMonth,
    today: LocalDate,
    weekStart: DayOfWeek,
    plan: Plan?,
    spending: Spending,
    zone: ZoneId = ZoneId.systemDefault(),
): MonthSummary {
    val standing = when {
        plan == null -> null
        month == YearMonth.from(today) -> plan.standing(today, today, spending, weekStart)
        plan.budget.kind != BudgetKind.Month -> null
        month < YearMonth.from(Instant.ofEpochMilli(plan.budget.createdAt).atZone(zone)) -> null
        else -> plan.standing(month.atDay(1), today, spending, weekStart)
    }
    return MonthSummary(spending.over(month.days(), emptySet()), standing)
}
