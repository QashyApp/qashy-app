package com.qashyapp.qashy.subs

import com.qashyapp.qashy.db.Subscription
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val TODAY: LocalDate = LocalDate.of(2026, 12, 25)

/** A monthly charge of ₪50 first due on [anchor]. */
fun subscription(
    anchor: LocalDate,
    unit: String = MONTH,
    every: Int = 1,
    settled: Int = 0,
    paused: Boolean = false,
    remindDays: Int? = null,
    repeatDays: Int? = null,
    currency: String = "ILS",
    priceMinor: Long = 5_000,
    id: String = anchor.toString(),
) = Subscription(
    id = id,
    categoryId = "c",
    name = "Netflix",
    logo = null,
    currency = currency,
    priceMinor = priceMinor,
    unit = unit,
    every = every,
    anchorDay = anchor.toEpochDay(),
    settled = settled,
    paused = paused,
    remindDays = remindDays,
    repeatDays = repeatDays,
    createdAt = 1,
    updatedAt = 1,
)

private fun day(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

class CyclesTest {
    @Test
    fun aChargeOnThe31stFallsOnTheLastDayOfAShorterMonthAndComesBack() {
        val sub = subscription(day(10, 31))

        assertEquals(listOf(day(10, 31), day(11, 30), day(12, 31), day(1, 31, 2027), day(2, 28, 2027), day(3, 31, 2027)), (0..5).map(sub::chargeDay))
    }

    @Test
    fun paidAndSkippedChargesMoveTheDueDayOn() {
        assertEquals(day(12, 18), subscription(day(10, 18), settled = 2).due)
        assertEquals(day(12, 25), subscription(day(12, 11), unit = WEEK, settled = 2).due)
    }

    @Test
    fun missedChargesAreAllStillToPay() {
        val sub = subscription(day(10, 18))

        assertEquals(3, sub.chargesThrough(day(12, 31)))
        assertEquals(1, sub.copy(settled = 2).chargesThrough(day(12, 31)))
        assertEquals(0, sub.copy(paused = true).chargesThrough(day(12, 31)))
        assertEquals(3, subscription(day(12, 11), unit = WEEK).chargesThrough(day(12, 30)))
    }

    @Test
    fun aYearOfChargesDoesNotLoseAgorot() {
        assertEquals(60_000.0, yearly(5_000, MONTH, 1), 0.0)
        assertEquals(5_000.0, yearly(5_000, MONTH, 12), 0.0)
        assertEquals(260_000.0, yearly(5_000, WEEK, 1), 0.0)
        assertEquals(20_000.0, yearly(5_000, MONTH, 3), 0.0)
    }

    @Test
    fun theTimelineGoesFromWhatIsDueToWhatIsPaused() {
        val due = subscription(day(12, 25))
        val soon = subscription(day(1, 1, 2027))
        val next = subscription(day(1, 2, 2027))
        val later = subscription(day(2, 1, 2027))
        val paused = subscription(day(12, 20), paused = true)

        val timeline = listOf(paused, later, next, soon, due).timeline(TODAY)

        assertEquals(listOf(Group.Due, Group.NextWeek, Group.NextMonth, Group.Later, Group.Paused), timeline.map { it.first })
        assertEquals(listOf(listOf(due), listOf(soon), listOf(next), listOf(later), listOf(paused)), timeline.map { it.second })
        assertEquals(Group.ThisMonth, subscription(day(12, 25)).group(day(12, 1)))
    }

    @Test
    fun remindersGoOutAheadAndOnTheDay() {
        val sub = subscription(day(12, 28), remindDays = 3)

        assertEquals(listOf(day(12, 25), day(12, 28)), sub.reminderDays())
        assertEquals(day(12, 25), listOf(sub).nextReminder(TODAY))
        assertEquals(day(12, 28), listOf(sub).nextReminder(TODAY.plusDays(1)))
        // Still unpaid, it doesn't hold back the next one.
        assertEquals(day(1, 25, 2027), listOf(sub).nextReminder(day(12, 29)))
        assertEquals(emptyList<LocalDate>(), sub.copy(paused = true).reminderDays())
        assertEquals(emptyList<LocalDate>(), sub.copy(remindDays = null).reminderDays())
        assertNull(listOf(sub.copy(paused = true), sub.copy(remindDays = null)).nextReminder(TODAY))
    }

    @Test
    fun anUnpaidChargeStandsAsideForTheNext() {
        // Unpaid since October, on the 31st, which November doesn't have.
        val sub = subscription(day(10, 31), remindDays = 3)
        assertEquals(day(11, 30), sub.from(day(11, 1)).due)
        assertEquals(day(12, 31), sub.from(TODAY).due)
        assertEquals(day(2, 28, 2027), sub.from(day(2, 1, 2027)).due)
        assertEquals(day(12, 28), listOf(sub).nextReminder(TODAY))
        // One due that very day stays, and so does one still to come.
        assertEquals(sub, sub.from(day(10, 31)))
        assertEquals(sub, sub.from(day(9, 1)))
        // Weekly, reminded of further ahead than it comes round: only days still to come count.
        val weekly = subscription(day(12, 11), unit = WEEK, remindDays = 10)
        assertEquals(day(12, 25), listOf(weekly).nextReminder(TODAY))
        // After today's due reminder, the next charge's early day is already in the window.
        assertEquals(day(12, 29), listOf(weekly).nextReminder(TODAY.plusDays(1)))
        // The next charge's early reminder is not held back by the unpaid one.
        assertEquals(day(12, 22), listOf(weekly).nextReminder(day(12, 22)))
    }

    @Test
    fun aReminderForTheNextChargeIsNotSkippedWhileAnOlderOneIsUnpaid() {
        // Last week's charge was never paid; today's is the next one, due today.
        val dueToday = subscription(TODAY.minusDays(7), unit = WEEK, remindDays = 3)
        val upcoming = listOf(dueToday).map { it.from(TODAY) }
        assertEquals(TODAY, upcoming.single().due)
        assertEquals(TODAY, upcoming.nextReminder(TODAY))
        // Once today's has gone out, the next alarm is the next reminder, not today again.
        assertEquals(TODAY.plusDays(4), upcoming.nextReminder(TODAY.plusDays(1)))

        // The same when today is the first reminder before a later next charge.
        val early = subscription(TODAY.minusDays(11), unit = WEEK, remindDays = 3).from(TODAY)
        assertEquals(TODAY.plusDays(3), early.due)
        assertEquals(TODAY, listOf(early).nextReminder(TODAY))
    }

    @Test
    fun aRepeatedReminderStopsAtTheDueDay() {
        val sub = subscription(day(12, 28), remindDays = 5, repeatDays = 2)

        assertEquals(listOf(day(12, 23), day(12, 25), day(12, 27), day(12, 28)), sub.reminderDays())
        // A repeat that lands on the due day is that day's one reminder.
        assertEquals(listOf(day(12, 26), day(12, 27), day(12, 28)), sub.copy(remindDays = 2, repeatDays = 1).reminderDays())
    }

    @Test
    fun onlyRepeatsThatWouldAddSomethingAreOffered() {
        assertEquals(emptyList<Int>(), repeatsFor(1))
        assertEquals(listOf(1, 2), repeatsFor(3))
        assertEquals(listOf(1, 2, 3, 7), repeatsFor(8))
    }
}
