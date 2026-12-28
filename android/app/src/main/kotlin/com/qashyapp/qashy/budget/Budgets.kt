package com.qashyapp.qashy.budget

import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import com.qashyapp.qashy.db.DayTotal
import com.qashyapp.qashy.money.addCapped
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** A stretch of days, both ends included. */
data class Days(val first: LocalDate, val last: LocalDate) {
    val count: Int get() = ChronoUnit.DAYS.between(first, last).toInt() + 1
    val all: Sequence<LocalDate> get() = generateSequence(first) { it.plusDays(1) }.take(count)

    operator fun contains(day: LocalDate) = !day.isBefore(first) && !day.isAfter(last)
}

/** The days of the period gone by on [today], which counts: none before it, and null once past. */
fun Days.gone(today: LocalDate): Int? = when {
    today.isAfter(last) -> null
    today.isBefore(first) -> 0
    else -> Days(first, today).count
}

fun YearMonth.days() = Days(atDay(1), atEndOfMonth())

fun weekOf(day: LocalDate, start: DayOfWeek): Days {
    val first = day.with(TemporalAdjusters.previousOrSame(start))
    return Days(first, first.plusDays(6))
}

enum class BudgetKind {
    Week, Month, Custom;

    val stored: String get() = name.lowercase()
}

val Budget.kind: BudgetKind get() = BudgetKind.entries.firstOrNull { it.stored == period } ?: BudgetKind.Month

/** A budget with what it counts and what its amount used to be. */
data class Plan(
    val budget: Budget,
    /** Empty: all spending. */
    val categories: Set<String> = emptySet(),
    val limits: List<BudgetLimit> = emptyList(),
)

/** What was spent, day by day and category by category. */
class Spending(totals: List<DayTotal>) {
    private val days = totals.groupBy { it.day }

    fun on(day: LocalDate, only: Set<String>): Long =
        days[day.toEpochDay()]?.sumOf { if (only.isEmpty() || it.categoryId in only) it.total else 0 } ?: 0

    fun over(stretch: Days, only: Set<String>): Long = stretch.all.sumOf { on(it, only) }
}

/** The period that [day] belongs to. A one-off custom budget has only the one. */
fun Budget.periodOn(day: LocalDate, weekStart: DayOfWeek): Days = when (kind) {
    BudgetKind.Week -> weekOf(day, weekStart)
    BudgetKind.Month -> YearMonth.from(day).days()
    BudgetKind.Custom -> {
        val first = firstDay?.let(LocalDate::ofEpochDay) ?: day
        val stretch = Days(first, lastDay?.let(LocalDate::ofEpochDay)?.takeIf { !it.isBefore(first) } ?: first)
        if (!repeats || day.isBefore(first)) {
            stretch
        } else {
            val later = ChronoUnit.DAYS.between(first, day) / stretch.count * stretch.count
            Days(stretch.first.plusDays(later), stretch.last.plusDays(later))
        }
    }
}

/** True once a one-off budget's days have all gone by. */
fun Budget.isOver(today: LocalDate): Boolean =
    kind == BudgetKind.Custom && !repeats && lastDay != null && today.toEpochDay() > lastDay

/** The amount that was in force when [period] ended, or is in force now. */
fun Plan.amountFor(period: Days): Long =
    limits.filter { it.until > period.last.toEpochDay() }.minByOrNull { it.until }?.amountMinor ?: budget.amountMinor

/** What the periods since carry-over was switched on left over, less what they overspent. */
fun Plan.carriedInto(period: Days, spending: Spending, weekStart: DayOfWeek): Long {
    val since = budget.carryFrom ?: return 0
    var earlier = budget.periodOn(LocalDate.ofEpochDay(since), weekStart)
    var carried = 0L
    while (earlier.last.isBefore(period.first)) {
        carried = addCapped(carried, amountFor(earlier) - spending.over(earlier, categories))
        earlier = budget.periodOn(earlier.last.plusDays(1), weekStart)
    }
    return carried
}

/** How a budget stands in one period. Amounts are minor units of the home currency. */
data class Standing(
    val kind: BudgetKind,
    val period: Days,
    /** The period's own amount, without what was carried into it. */
    val amount: Long,
    val carried: Long,
    /** What was spent on each of the period's days. */
    val daily: List<Long>,
    /** The days gone by, today included: none before it starts, and null once it is over. */
    val gone: Int?,
) {
    val spent: Long = daily.sum()
    val limit: Long get() = amount + carried
    val left: Long get() = limit - spent

    /** The days after today. */
    val daysLeft: Int? get() = gone?.let { period.count - it }

    /** The part of the period that has gone by. */
    val elapsed: Float? get() = gone?.let { it.toFloat() / period.count }

    /** How much is left beyond an even pace. Negative is over the pace. */
    val ahead: Long get() = if (limit <= 0) left else left - Math.round(limit * (1.0 - (elapsed ?: 1f)))

    /** What can still be spent on each remaining day. */
    val perDay: Long get() = (left / maxOf(1, daysLeft ?: 1)).coerceAtLeast(0)

    val share: Float get() = if (limit <= 0) 1f else spent.toFloat() / limit
}

/** How this budget stands in the period that [day] belongs to. */
fun Plan.standing(day: LocalDate, today: LocalDate, spending: Spending, weekStart: DayOfWeek): Standing {
    val period = budget.periodOn(day, weekStart)
    return Standing(
        kind = budget.kind,
        period = period,
        amount = amountFor(period),
        carried = carriedInto(period, spending, weekStart),
        daily = period.all.map { spending.on(it, categories) }.toList(),
        gone = period.gone(today),
    )
}

/** The budget Home shows: the default, else one that counts everything, never a finished one. */
fun List<Plan>.chosen(default: String?, today: LocalDate): Plan? {
    val live = filterNot { it.budget.isOver(today) }
    return live.firstOrNull { it.budget.id == default }
        ?: live.firstOrNull { it.categories.isEmpty() }
        ?: live.firstOrNull()
}

/** True while [other] comes round on the same days, so that the past still lines up. */
private fun Budget.hasPeriodsOf(other: Budget) =
    kind == other.kind && firstDay == other.firstDay && lastDay == other.lastDay && repeats == other.repeats

/**
 * A budget as saved over [old]: what was typed, plus what it keeps of its past.
 *
 * With [preserveHistory], a changed amount notes what it was until today, so that the periods
 * which have ended keep it. Carry-over counts from the day it was switched on. Both start again
 * when the periods themselves change.
 */
fun revise(
    old: Plan?,
    budget: Budget,
    categories: Set<String>,
    carries: Boolean,
    today: LocalDate,
    preserveHistory: Boolean,
): Plan {
    val samePeriods = old != null && old.budget.hasPeriodsOf(budget)
    val day = today.toEpochDay()
    val limits = when {
        !preserveHistory || old == null || !samePeriods -> emptyList()
        // The first amount noted for a day is the one that was in force before it.
        old.budget.amountMinor == budget.amountMinor || old.limits.any { it.until == day } -> old.limits
        else -> old.limits + BudgetLimit(budget.id, day, old.budget.amountMinor)
    }
    val carryFrom = when {
        !carries || (budget.kind == BudgetKind.Custom && !budget.repeats) -> null
        samePeriods -> old?.budget?.carryFrom ?: day
        else -> day
    }
    return Plan(budget.copy(carryFrom = carryFrom), categories, limits)
}
