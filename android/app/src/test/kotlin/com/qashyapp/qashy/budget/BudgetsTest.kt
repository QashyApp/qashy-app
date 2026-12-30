package com.qashyapp.qashy.budget

import com.qashyapp.qashy.backup.MOST_PERIOD_DAYS
import com.qashyapp.qashy.backup.plan
import com.qashyapp.qashy.backup.toJson
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import com.qashyapp.qashy.db.DayTotal
import com.qashyapp.qashy.home.DayState
import com.qashyapp.qashy.home.dayBars
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetsTest {
    private val sunday = DayOfWeek.SUNDAY
    private val today = date(12, 18)

    private fun date(month: Int, day: Int) = LocalDate.of(2026, month, day)

    private fun budget(
        amount: Long = 1_000,
        period: String = "month",
        id: String = "b",
        first: LocalDate? = null,
        last: LocalDate? = null,
        repeats: Boolean = false,
        carryFrom: LocalDate? = null,
    ) = Budget(
        id, amount, period, 0, 0,
        firstDay = first?.toEpochDay(),
        lastDay = last?.toEpochDay(),
        repeats = repeats,
        carryFrom = carryFrom?.toEpochDay(),
    )

    private fun spent(amount: Long, day: LocalDate, category: String = "food") = DayTotal(day.toEpochDay(), category, amount)

    private fun Plan.on(day: LocalDate, vararg totals: DayTotal) =
        standing(day, today, Spending(totals.toList()), sunday)

    @Test
    fun aBudgetCountsOnlyItsCategories() {
        val plan = Plan(budget(), categories = setOf("food"))
        val standing = plan.on(today, spent(100, today), spent(70, today, "fun"))
        assertEquals(100, standing.spent)
    }

    @Test
    fun aCustomPeriodThatRepeatsMovesOnByItsOwnLength() {
        val ten = budget(period = "custom", first = date(12, 1), last = date(12, 10), repeats = true)
        assertEquals(Days(date(12, 1), date(12, 10)), ten.periodOn(date(12, 10), sunday))
        assertEquals(Days(date(12, 11), date(12, 20)), ten.periodOn(today, sunday))
        // Before it starts, there is only the first one to show.
        assertEquals(Days(date(12, 1), date(12, 10)), ten.periodOn(date(11, 5), sunday))
    }

    @Test
    fun aOneOffStaysWhereItWasAndFinishes() {
        val trip = budget(period = "custom", first = date(12, 1), last = date(12, 10))
        assertEquals(Days(date(12, 1), date(12, 10)), trip.periodOn(today, sunday))
        assertTrue(trip.isOver(today))
        assertTrue(!trip.isOver(date(12, 10)))
        assertNull(Plan(trip).on(today).daysLeft)
    }

    @Test
    fun oneThatHasNotStartedHasAllOfItsDaysToCome() {
        val trip = budget(period = "custom", first = date(12, 24), last = date(12, 31))
        val standing = Plan(trip).on(today)
        assertEquals(0, standing.gone)
        assertEquals(8, standing.daysLeft)
    }

    @Test
    fun carryOverAddsWhatWasLeftAndTakesWhatWasOverspent() {
        val plan = Plan(budget(carryFrom = date(10, 20)))
        // October leaves 600, November overspends by 200.
        val standing = plan.on(
            today,
            spent(5_000, date(9, 30)),
            spent(400, date(10, 1)),
            spent(1_200, date(11, 15)),
            spent(100, today),
        )
        assertEquals(400, standing.carried)
        assertEquals(1_400, standing.limit)
        assertEquals(1_300, standing.left)
    }

    @Test
    fun nothingIsCarriedIntoThePeriodItWasSwitchedOnIn() {
        val plan = Plan(budget(carryFrom = today))
        assertEquals(0, plan.on(today, spent(100, date(11, 1))).carried)
        assertEquals(0, plan.on(date(11, 1)).carried)
    }

    @Test
    fun anOldPeriodCarriesOnTheAmountItHad() {
        val plan = Plan(budget(carryFrom = date(11, 1)), limits = listOf(BudgetLimit("b", date(12, 2).toEpochDay(), 300)))
        assertEquals(300, plan.on(today).carried)
    }

    @Test
    fun aChangedAmountNotesTheOldOne() {
        val old = Plan(budget(1_000))
        val saved = revise(old, budget(2_000), emptySet(), carries = false, today, preserveHistory = true)
        assertEquals(listOf(BudgetLimit("b", today.toEpochDay(), 1_000)), saved.limits)
        // Changed again the same day: what was in force before today still stands.
        val again = revise(saved, budget(3_000), emptySet(), carries = false, today, preserveHistory = true)
        assertEquals(saved.limits, again.limits)
    }

    @Test
    fun withoutHistoryNothingOldIsKept() {
        val old = Plan(budget(1_000), limits = listOf(BudgetLimit("b", 1, 500)))
        assertEquals(emptyList<BudgetLimit>(), revise(old, budget(2_000), emptySet(), false, today, false).limits)
        assertEquals(old.limits, revise(old, budget(1_000), emptySet(), false, today, true).limits)
    }

    @Test
    fun carryOverCountsFromWhenItWasSwitchedOn() {
        val on = revise(null, budget(), emptySet(), carries = true, today, preserveHistory = true)
        assertEquals(today.toEpochDay(), on.budget.carryFrom)
        val later = revise(on, budget(2_000), emptySet(), carries = true, today.plusDays(40), preserveHistory = true)
        assertEquals(today.toEpochDay(), later.budget.carryFrom)
        assertNull(revise(later, budget(), emptySet(), carries = false, today, true).budget.carryFrom)
    }

    @Test
    fun newPeriodsStartHistoryAndCarryOverAgain() {
        val old = Plan(budget(carryFrom = date(10, 1)), limits = listOf(BudgetLimit("b", 1, 500)))
        val weekly = revise(old, budget(2_000, "week"), emptySet(), carries = true, today, preserveHistory = true)
        assertEquals(emptyList<BudgetLimit>(), weekly.limits)
        assertEquals(today.toEpochDay(), weekly.budget.carryFrom)
    }

    @Test
    fun aOneOffCarriesNothing() {
        val trip = budget(period = "custom", first = date(12, 1), last = date(12, 10))
        assertNull(revise(null, trip, emptySet(), carries = true, today, true).budget.carryFrom)
    }

    @Test
    fun aFinishedBudgetShowsTheAmountItsPeriodHad() {
        val trip = Plan(budget(1_000, "custom", first = date(12, 1), last = date(12, 10)))
        val edited = revise(trip, trip.budget.copy(amountMinor = 2_000), emptySet(), carries = false, today, preserveHistory = true)
        val standing = edited.on(today, spent(1_500, date(12, 5)))

        assertEquals(-500, standing.left)
        assertEquals(1_000, BudgetRow(edited, standing, onHome = false).shownAmount)
        val unfiltered = revise(trip, trip.budget.copy(amountMinor = 2_000), emptySet(), carries = false, today, preserveHistory = false)
        assertEquals(2_000, BudgetRow(unfiltered, unfiltered.on(today), onHome = false).shownAmount)
    }

    @Test
    fun homeShowsTheDefaultElseOneThatCountsEverything() {
        val food = Plan(budget(id = "food"), categories = setOf("food"))
        val all = Plan(budget(id = "all"))
        val trip = Plan(budget(id = "trip", period = "custom", first = date(12, 1), last = date(12, 10)))
        val plans = listOf(food, trip, all)
        assertEquals(food, plans.chosen("food", today))
        assertEquals(all, plans.chosen(null, today))
        assertEquals(all, plans.chosen("gone", today))
        // A finished one gives up its place.
        assertEquals(all, plans.chosen("trip", today))
        assertEquals(food, listOf(trip, food).chosen(null, today))
        assertNull(listOf(trip).chosen("trip", today))
    }

    @Test
    fun dayBarsShowTheDaysSpentAndStubsForThoseToCome() {
        val week = Plan(budget(700, "week")).on(today, spent(200, date(12, 14)))
        val bars = dayBars(week, today, headroom = 2.2f)
        assertEquals(7, bars.size)
        assertEquals(DayState.Today, bars[5].state)
        assertEquals(DayState.Ahead, bars[6].state)
        // 200 of a top of 220; the day to come is as low as a bar gets.
        assertEquals(200f / 220f, bars[1].height, 0.001f)
        assertEquals(4f / 118f, bars[6].height, 0.001f)
    }

    @Test
    fun aLongPeriodPutsSeveralDaysInABar() {
        val year = budget(period = "custom", first = date(1, 1), last = date(12, 31))
        val bars = dayBars(Plan(year).on(today), today, headroom = 2.2f)
        assertEquals(92, bars.size)
        assertEquals(1, bars.count { it.state == DayState.Today })
    }

    @Test
    fun aBarOfSeveralDaysIsReadAgainstAsManyDays() {
        // 183 days, 100 each, two to a bar with one left over at the end.
        val half = Plan(budget(18_300, period = "custom", first = date(1, 1), last = date(7, 2)))
        val everyDay = Days(date(1, 1), date(7, 2)).all.map { spent(100, it) }.toList()
        val ended = dayBars(half.on(today, *everyDay.toTypedArray()), today, headroom = 4f)
        assertEquals(92, ended.size)
        ended.forEach { assertEquals(0.25f, it.height, 0.001f) }

        // Seen on the first day of a bar, whose second day is still to come.
        val first = date(3, 2)
        val running = dayBars(half.standing(first, first, Spending(listOf(spent(100, first))), sunday), first, headroom = 4f)
        val now = running.single { it.state == DayState.Today }
        assertEquals(0.125f, now.height, 0.001f)
    }

    @Test
    fun aLimitUsedUpBeforehandStillTellsTheDaysApart() {
        val standing = Standing(BudgetKind.Week, Days(date(12, 13), date(12, 19)), 700, -1_000, listOf(0, 100, 0, 0, 0, 50, 0), 6)
        val bars = dayBars(standing, today, headroom = 2.2f)
        assertEquals(100f / 220f, bars[1].height, 0.001f)
        assertEquals(50f / 220f, bars[5].height, 0.001f)
    }

    @Test
    fun aSpanStopsAtWhatABackupTakes() {
        val draft = BudgetDraft(null, "ILS", today, wasOnHome = false)
        "100".forEach(draft::press)
        draft.kind = BudgetKind.Custom
        draft.chooseFirst(LocalDate.of(1950, 1, 1))
        draft.chooseLast(LocalDate.of(2090, 1, 1))
        val most = LocalDate.of(1950, 1, 1).plusDays(MOST_PERIOD_DAYS - 1L)
        assertEquals(most, draft.last)
        val made = draft.build(today, preserveHistory = true)
        assertEquals(made, plan(made.toJson()))
        // Moving the start back brings the end along.
        draft.chooseFirst(LocalDate.of(1940, 1, 1))
        assertEquals(LocalDate.of(1940, 1, 1).plusDays(MOST_PERIOD_DAYS - 1L), draft.last)
        // One made too long before this is put right by saving it again.
        val long = made.copy(budget = made.budget.copy(lastDay = most.toEpochDay() + 5_000))
        assertEquals(most, BudgetDraft(long, "ILS", today, wasOnHome = false).last)
    }
}
