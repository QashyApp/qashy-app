package com.qashyapp.qashy.subs

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderCopyTest {
    private val day = LocalDate.of(2026, 12, 18)

    @Test
    fun onlyWhatReminderNeedsIsCopied() {
        val sub = subscription(day, remindDays = 3, repeatDays = 1, settled = 2).copy(categoryId = "c", logo = "image:x")

        val copied = decode(encode(listOf(sub.forReminding("Food"), subscription(day).forReminding("Netflix"))))

        assertEquals("Food", copied[0].name)
        assertEquals("", copied[0].categoryId)
        assertEquals(null, copied[0].logo)
        assertEquals(sub.due, copied[0].due)
        assertEquals(sub.reminderDays(), copied[0].reminderDays())
        assertEquals(null, copied[1].remindDays)
        assertEquals(null, copied[1].repeatDays)
    }
}
