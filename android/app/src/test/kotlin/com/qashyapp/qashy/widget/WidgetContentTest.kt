package com.qashyapp.qashy.widget

import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.budget.Spending
import com.qashyapp.qashy.budget.standing
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import com.qashyapp.qashy.db.DayTotal
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetContentTest {
    private val sunday = DayOfWeek.SUNDAY
    private val today = date(2026, 12, 18)

    private fun date(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day)

    private fun budget(
        period: String = "month",
        first: LocalDate? = null,
        last: LocalDate? = null,
        repeats: Boolean = false,
        carryFrom: LocalDate? = null,
    ) = Budget(
        "id", 1_000, period, 5, 6,
        name = "Holiday",
        firstDay = first?.toEpochDay(),
        lastDay = last?.toEpochDay(),
        repeats = repeats,
        carryFrom = carryFrom?.toEpochDay(),
    )

    private fun spent(amount: Long, day: LocalDate, category: String = "food") = DayTotal(day.toEpochDay(), category, amount)

    private val totals = listOf(
        spent(100, date(2026, 11, 20)),
        spent(300, date(2026, 12, 2)),
        spent(250, date(2026, 12, 18)),
        spent(70, date(2026, 12, 18), "fun"),
        // Dated ahead: it belongs to a period that hasn't begun.
        spent(40, date(2027, 1, 3)),
    )

    /** A widget left alone says what the app would say on the same day. */
    private fun assertMovesOnAsTheApp(plan: Plan, vararg days: LocalDate) {
        val kept = figures(plan, totals, today, sunday)
        for (day in listOf(today, *days)) {
            assertEquals("on $day", plan.standing(day, day, Spending(totals), sunday), kept.standing(day, sunday))
        }
    }

    private val later = arrayOf(date(2026, 12, 31), date(2027, 1, 5), date(2027, 3, 9))

    @Test
    fun aMonthStartsFresh() = assertMovesOnAsTheApp(Plan(budget()), *later)

    @Test
    fun whatIsLeftIsCarriedOn() =
        assertMovesOnAsTheApp(Plan(budget(carryFrom = date(2026, 11, 1)), setOf("food")), *later)

    @Test
    fun anOlderAmountStaysWithItsOwnPeriods() = assertMovesOnAsTheApp(
        Plan(
            budget(carryFrom = date(2026, 11, 1)),
            limits = listOf(BudgetLimit("id", date(2026, 12, 1).toEpochDay(), 700)),
        ),
        *later,
    )

    @Test
    fun weeksAndRepeatingStretchesComeRound() {
        assertMovesOnAsTheApp(Plan(budget("week", carryFrom = date(2026, 12, 1))), *later)
        val ten = budget("custom", first = date(2026, 12, 11), last = date(2026, 12, 20), repeats = true)
        assertMovesOnAsTheApp(Plan(ten), *later)
    }

    @Test
    fun aOneOffStaysFinished() {
        val trip = budget("custom", first = date(2026, 12, 14), last = date(2026, 12, 22))
        assertMovesOnAsTheApp(Plan(trip), *later)
    }

    @Test
    fun onlyWhatIsDrawnIsKept() {
        val kept = figures(Plan(budget(), setOf("fun")), totals, today, sunday)

        assertEquals("", kept.budget.id)
        assertEquals("", kept.budget.name)
        assertEquals(mapOf(today.toEpochDay() to 70L), kept.spent)
    }

    @Test
    fun theCopyReadsBackAsItWasWritten() {
        val carrying = budget("custom", date(2026, 12, 1), date(2026, 12, 20), repeats = true, carryFrom = today)
        val kept = figures(Plan(carrying), totals, today, sunday)
        val charge = SubFigure("Netflix", "₪54.90", today, tile = null)

        val read = decodeContent(encode(WidgetContent("ILS", kept, listOf(charge))))!!

        assertEquals("ILS", read.currency)
        assertEquals(kept, read.budget)
        assertEquals("Netflix", read.subs.single().name)
        assertEquals("₪54.90", read.subs.single().amount)
        assertEquals(today, read.subs.single().due)
        assertNull(read.subs.single().tile)
        assertNull(decodeContent(encode(WidgetContent("ILS", null, emptyList())))!!.budget)
    }

    @Test
    fun aCopyInAnotherFormatIsDropped() {
        val bytes = encode(WidgetContent("ILS", null, emptyList()))
        bytes[0] = 99
        assertNull(decodeContent(bytes))
    }
}
