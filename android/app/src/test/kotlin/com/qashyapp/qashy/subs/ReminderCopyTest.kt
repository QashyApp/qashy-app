package com.qashyapp.qashy.subs

import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.db.uncategorized
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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

    @Test
    fun anUnnamedChargeWithoutALogoOrCategoryKeepsItsTitle() {
        val sub = subscription(day, remindDays = 3).copy(categoryId = UNCATEGORIZED, name = "", logo = null)
        val copied = decode(encode(listOf(sub.forReminding(uncategorized.name)))).single()
        assertEquals("Uncategorized", copied.name)
        assertNull(copied.logo)
        assertEquals("", copied.categoryId)
    }

    @Test
    fun aCopyReadMonthsLaterStillKnowsTheNextCharge() {
        val copied = decode(encode(listOf(subscription(LocalDate.of(2026, 10, 31), remindDays = 3).forReminding("Food"))))

        // The unpaid one is what is kept.
        assertEquals(LocalDate.of(2026, 10, 31), copied[0].due)
        assertEquals(LocalDate.of(2027, 2, 25), copied.nextReminder(LocalDate.of(2027, 2, 1)))
    }

    @Test
    fun aReminderOnTheDueDayIsKeptApartFromNone() {
        val onDueDay = subscription(day, remindDays = 0).forReminding("Food")
        val none = subscription(day).forReminding("Netflix")
        val copied = decode(encode(listOf(onDueDay, none)))

        assertEquals(0, copied[0].remindDays)
        assertEquals(listOf(copied[0].due), copied[0].reminderDays())
        assertNull(copied[1].remindDays)
    }

    @Test
    fun anOldCopyOnDiskStillReadsWithZeroAsNoReminder() {
        val old = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).apply {
                writeInt(1)
                writeUTF("old")
                writeUTF("Food")
                writeUTF("ILS")
                writeLong(5_000)
                writeUTF(MONTH)
                writeInt(1)
                writeLong(day.toEpochDay())
                writeInt(0)
                // Older copies had no marker and wrote zero for no reminder.
                writeInt(0)
                writeInt(0)
            }
        }.toByteArray()
        val copied = decode(old).single()

        assertEquals("Food", copied.name)
        assertEquals(5_000, copied.priceMinor)
        assertNull(copied.remindDays)
        assertNull(copied.repeatDays)
    }

    @Test
    fun aCopyThatClaimsTooManySubscriptionsIsRefused() {
        val huge = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).apply {
                writeInt(-1)
                writeInt(10_001)
            }
        }.toByteArray()
        assertThrows(IllegalStateException::class.java) { decode(huge) }
    }
}
