package com.qashyapp.qashy.subs

import com.qashyapp.qashy.db.Subscription
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubDraftDateTest {
    private val day1 = LocalDate.of(2026, 12, 30)
    private val day2 = LocalDate.of(2026, 12, 31)

    private fun priced(draft: SubDraft) = draft.apply { "50".forEach(::press) }

    @Test
    fun aNewDraftLeftOpenFollowsTheNewDay() {
        val draft = priced(SubDraft(null, "ILS", day1))
        // Never resumed: saving on the next day uses that day, and has no charge to mark paid.
        assertTrue(draft.past(day2).isEmpty())
        val sub = draft.build(day2)!!
        assertEquals(day2, LocalDate.ofEpochDay(sub.anchorDay))
        assertEquals(day2, sub.due)
        assertEquals(0, sub.settled)
        assertEquals(day2, draft.next)
    }

    @Test
    fun aPickedDayNeverChanges() {
        val draft = priced(SubDraft(null, "ILS", day1))
        val picked = day1.minusDays(3)
        draft.next = picked
        draft.follow(day2)
        assertEquals(picked, draft.next)
        assertEquals(listOf(picked), draft.past(day2))
        val sub = draft.build(day2)!!
        assertEquals(picked, LocalDate.ofEpochDay(sub.anchorDay))
        assertEquals(picked, sub.due)
        assertEquals(picked, draft.next)
    }

    @Test
    fun pickingTodaysDayPinsItToo() {
        val draft = priced(SubDraft(null, "ILS", day1))
        draft.next = day1
        draft.follow(day2)
        assertEquals(day1, draft.next)
    }

    @Test
    fun editingKeepsTheSubscriptionsDayAndAddsNoPastCharge() {
        val sub = subscription(day1.minusDays(10))
        val draft = SubDraft(sub, "ILS", day1)
        draft.follow(day2)
        assertEquals(sub.due, draft.next)
        assertTrue(draft.past(day2).isEmpty())
        val built = draft.build(day2)!!
        assertEquals(sub.due, built.due)
        assertEquals(sub.anchorDay, built.anchorDay)
        assertEquals(sub.settled, built.settled)
    }

    @Test
    fun duplicatingKeepsItsIntendedDate() {
        val future = subscription(day1.plusDays(5))
        val draft = SubDraft(null, "ILS", day1).apply { copy(future, day1) }
        val intended = draft.next
        assertEquals(day1.plusDays(5), intended)
        draft.follow(day2)
        assertEquals(intended, draft.next)
        assertEquals(intended, draft.build(day2)!!.due)
    }

    @Test
    fun upcomingShowsOnlyThisMonthsNextTwoCharges() {
        val today = LocalDate.of(2026, 12, 25)
        fun sub(anchor: LocalDate, id: String = anchor.toString(), paused: Boolean = false): Subscription =
            subscription(anchor, id = id, paused = paused)
        fun state(vararg subs: Subscription) =
            SubsState(subs.map { SubItem(it, 100) }, emptyList(), 0, 0, 0, 0, emptyList())

        val dueToday = sub(today, "dueToday")
        val first = sub(LocalDate.of(2026, 12, 28), "first")
        val second = sub(LocalDate.of(2026, 12, 29), "second")
        val third = sub(LocalDate.of(2026, 12, 30), "third")
        val nextMonth = sub(LocalDate.of(2027, 1, 5), "nextMonth")
        val paused = sub(LocalDate.of(2026, 12, 27), "paused", paused = true)

        assertEquals(
            listOf("first", "second"),
            state(nextMonth, paused, third, dueToday, second, first).upcoming(today).map { it.sub.id },
        )
        assertEquals(
            listOf("first"),
            state(nextMonth, first).upcoming(today).map { it.sub.id },
        )
        assertTrue(state(dueToday, nextMonth).upcoming(today).isEmpty())
    }
}
