package com.qashyapp.qashy.home

import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.budget.Spending
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import com.qashyapp.qashy.db.DayTotal
import com.qashyapp.qashy.db.Expense
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SummaryTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val december = YearMonth.of(2026, 12)

    private fun plan(amount: Long, period: String, since: LocalDate = LocalDate.of(2026, 10, 5)): Plan {
        val at = since.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        return Plan(Budget("b", amount, period, at, at))
    }

    private fun expense(amount: Long, day: LocalDate) = DayTotal(day.toEpochDay(), "c", amount)

    private fun summarize(month: YearMonth, plan: Plan?, vararg spent: DayTotal) =
        summarize(month, today, DayOfWeek.SUNDAY, plan, Spending(spent.toList()), ZoneOffset.UTC)

    @Test
    fun aMonthlyBudgetShowsWhatIsLeftAndThePace() {
        val summary = summarize(december, plan(600_000, "month"), expense(324_400, today))
        val standing = summary.standing!!
        assertEquals(275_600, standing.left)
        assertEquals(13, standing.daysLeft)
        assertEquals(21_200, standing.perDay)
        // 18 of 31 days gone: an even pace would have left 251,613.
        assertEquals(23_987, standing.ahead)
    }

    @Test
    fun aWeeklyBudgetCountsItsWeekOnly() {
        val summary = summarize(
            december,
            plan(150_000, "week"),
            expense(1_000, LocalDate.of(2026, 12, 12)),
            expense(2_000, LocalDate.of(2026, 12, 13)),
            expense(3_000, today),
        )
        // The week began on Sunday the 13th.
        val standing = summary.standing!!
        assertEquals(5_000, standing.spent)
        assertEquals(6_000, summary.spent)
        assertEquals(1, standing.daysLeft)
    }

    @Test
    fun aWeekCanBeginInTheMonthBefore() {
        val first = LocalDate.of(2026, 10, 1)
        val summary = summarize(
            YearMonth.from(first),
            first,
            DayOfWeek.SUNDAY,
            plan(150_000, "week"),
            Spending(listOf(expense(700, LocalDate.of(2026, 9, 28)), expense(300, first))),
            ZoneOffset.UTC,
        )
        assertEquals(1_000, summary.standing!!.spent)
        assertEquals(300, summary.spent)
    }

    @Test
    fun aPastMonthShowsHowItsMonthlyBudgetEnded() {
        val summary = summarize(
            YearMonth.of(2026, 11),
            plan(600_000, "month"),
            expense(540_500, LocalDate.of(2026, 11, 3)),
        )
        val standing = summary.standing!!
        assertEquals(59_500, standing.left)
        assertNull(standing.daysLeft)
        assertNull(standing.elapsed)
    }

    @Test
    fun aPastMonthKeepsTheAmountItHad() {
        // It was 500,000 until the 2nd of December.
        val until = LocalDate.of(2026, 12, 2).toEpochDay()
        val changed = plan(600_000, "month").copy(limits = listOf(BudgetLimit("b", until, 500_000)))
        assertEquals(500_000, summarize(YearMonth.of(2026, 11), changed).standing!!.amount)
        assertEquals(600_000, summarize(december, changed).standing!!.amount)
    }

    @Test
    fun aPastMonthIsNotJudgedByAWeeklyOrALaterBudget() {
        val spent = expense(100, LocalDate.of(2026, 11, 3))
        assertNull(summarize(YearMonth.of(2026, 11), plan(600_000, "week"), spent).standing)
        assertNull(summarize(YearMonth.of(2026, 11), plan(600_000, "month", since = today), spent).standing)
        assertNull(summarize(YearMonth.of(2026, 11), null, spent).standing)
        assertEquals(100, summarize(YearMonth.of(2026, 11), null, spent).spent)
    }

    @Test
    fun expensesWithoutAnyRateAreSaidToBeLeftOut() {
        fun spent(day: LocalDate, category: String = "c", rate: String? = null, pending: Boolean = true) =
            Expense("e", category, "", null, 0, "USD", 1_000, rate, pending, day.toEpochDay(), 0, 0)
        val early = LocalDate.of(2026, 12, 2)
        val expenses = listOf(
            spent(today),
            spent(today, category = "fun"),
            spent(early),
            // An estimate is counted, and so is a figure typed in.
            spent(today, rate = "3.2"),
            spent(today, pending = false),
        )
        assertEquals(3, unpriced(expenses, left = null, only = setOf("c")))
        // What is left of a budget speaks for what the budget counts.
        val week = summarize(december, plan(1_000, "week")).standing
        assertEquals(2, unpriced(expenses, week, emptySet()))
        assertEquals(1, unpriced(expenses, week, setOf("c")))
    }

    @Test
    fun overBudgetHasNothingLeftPerDay() {
        val standing = summarize(december, plan(1_000, "month"), expense(1_500, today)).standing!!
        assertEquals(-500, standing.left)
        assertEquals(0, standing.perDay)
    }
}
