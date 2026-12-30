package com.qashyapp.qashy.subs

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import com.qashyapp.qashy.logo.PickedImage
import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubDraftStateTest {
    private val day1 = LocalDate.of(2026, 12, 30)
    private val day2 = LocalDate.of(2026, 12, 31)

    private fun drafted() = SubDraft(null, "ILS", day1).apply {
        "50".forEach(::press)
        name.setTextAndPlaceCursorAtEnd("Gym")
        logo = "icon:favorite"
        category = "health"
        cycle = Cycle.Custom
        every = 3
        unit = WEEK
        next = day1.minusMonths(2)
        paid = setOf("paid:s:1")
        remind = true
        remindDays = 5
        repeat = true
        repeatDays = 2
    }

    @Test
    fun everyTypedFieldPastChoicesAndReminderSurvive() {
        val draft = drafted()
        val past = draft.past(day2)
        val json = draft.toJson()
        val o = JSONObject(json)
        assertFalse(o.has("paid"))
        assertFalse(o.has("editing"))
        val restored = SubDraft.restore(json, null, "ILS", day2)!!

        assertEquals("ILS", restored.currency)
        assertEquals("50", restored.expression)
        assertEquals("Gym", restored.name.text.toString())
        assertEquals("icon:favorite", restored.logo)
        assertEquals("health", restored.category)
        assertEquals(Cycle.Custom, restored.cycle)
        assertEquals(3, restored.every)
        assertEquals(WEEK, restored.unit)
        assertEquals(day1.minusMonths(2), restored.next)
        assertEquals(past, restored.past(day2))
        assertTrue(restored.paid.isEmpty())
        assertTrue(restored.remind)
        assertEquals(5, restored.remindDays)
        assertTrue(restored.repeat)
        assertEquals(2, restored.repeatDays)
    }

    @Test
    fun anUnpickedNewDateFollowsTodayAndAPickedOneStays() {
        val open = SubDraft(null, "ILS", day1).apply { "5".forEach(::press) }
        val restoredOpen = SubDraft.restore(open.toJson(), null, "ILS", day2)!!
        assertEquals(day2, restoredOpen.next)
        assertTrue(restoredOpen.past(day2).isEmpty())

        val past = day1.minusDays(10)
        val picked = SubDraft(null, "ILS", day1).apply {
            "5".forEach(::press)
            next = past
        }
        val restoredPicked = SubDraft.restore(picked.toJson(), null, "ILS", day2)!!
        assertEquals(past, restoredPicked.next)
        assertEquals(listOf(past), restoredPicked.past(day2))
    }

    @Test
    fun editingOnlyReturnsWhileTheSubscriptionIsStillTheSameVersion() {
        val old = subscription(day1.minusDays(10), remindDays = 3)
        val json = SubDraft(old, "ILS", day1).toJson()
        val o = JSONObject(json)
        assertEquals(old.id, o.getString("edit"))
        assertFalse(o.has("editing"))
        assertFalse(o.has("dated"))

        assertNotNull(SubDraft.restore(json, old, "ILS", day2))
        assertNull(SubDraft.restore(json, old.copy(name = "Changed", updatedAt = 2), "ILS", day1))
        assertNull(SubDraft.restore(json, null, "ILS", day1))
    }

    @Test
    fun aCopyKeepsItsDuplicateIdentityAndDate() {
        val old = subscription(day1.plusDays(5), paused = true, remindDays = 3)
        val draft = SubDraft(null, "ILS", day1).apply { copy(old, day1) }
        val json = draft.toJson()
        assertFalse(JSONObject(json).has("edit"))
        assertFalse(JSONObject(json).has("dated"))

        val restored = SubDraft.restore(json, null, "ILS", day2)!!
        assertNull(restored.editing)
        val dated = restored.dated!!
        assertEquals(old.unit, dated.unit)
        assertEquals(old.every, dated.every)
        assertEquals(old.anchorDay, dated.anchorDay)
        assertEquals(old.settled, dated.settled)
        assertEquals(old.due, dated.due)
        assertEquals(day1.plusDays(5), restored.next)
        assertFalse(restored.build(day2)!!.paused)
    }

    @Test
    fun aPickedPictureIsDroppedAndFallsBackSafely() {
        val draft = SubDraft(null, "ILS", day1)
        draft.picture = PickedImage("image:new", byteArrayOf(9))
        draft.logo = "image:new"
        val json = draft.toJson()
        assertFalse(json.contains("image:new"))
        assertTrue(JSONObject(json).getBoolean("dropped"))
        val restored = SubDraft.restore(json, null, "ILS", day1)!!
        assertNull(restored.logo)
        assertNull(restored.picture)

        val old = subscription(day1).copy(logo = "image:old")
        val editing = SubDraft(old, "ILS", day1)
        editing.picture = PickedImage("image:new", byteArrayOf(9))
        editing.logo = "image:new"
        val edited = SubDraft.restore(editing.toJson(), old, "ILS", day1)!!
        assertEquals("image:old", edited.logo)
    }

    @Test
    fun aCurrencyChangeDropsEditsAndCarriesNewAndCopiedDrafts() {
        val new = SubDraft(null, "ILS", day1)
        assertTrue(new.changeHome("USD"))
        assertEquals("USD", new.home)
        val copied = SubDraft(null, "ILS", day1).apply { copy(subscription(day1), day1) }
        assertTrue(copied.changeHome("USD"))
        assertEquals("USD", copied.home)

        val old = subscription(day1)
        val edit = SubDraft(old, "ILS", day1)
        assertFalse(edit.changeHome("USD"))
        assertEquals("ILS", edit.home)
        assertNull(SubDraft.restore(edit.toJson(), old, "USD", day1))
        val restoredNew = SubDraft.restore(new.toJson(), null, "EUR", day2)!!
        assertEquals("EUR", restoredNew.home)
        assertEquals("ILS", restoredNew.currency)
    }
}
