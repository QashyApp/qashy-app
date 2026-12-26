package com.qashyapp.qashy.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeTest {
    private fun edit(number: Long, phone: String = "a") = Version(number, phone, deleted = false)

    private fun delete(number: Long, phone: String = "a") = Version(number, phone, deleted = true)

    @Test
    fun theHigherNumberWins() {
        assertTrue(edit(2).beats(edit(1)))
        assertFalse(edit(1).beats(edit(2)))
        assertTrue(edit(1).beats(null))
    }

    @Test
    fun aDeleteBeatsAnEditWhateverTheNumbers() {
        assertTrue(delete(1).beats(edit(2)))
        assertFalse(edit(2).beats(delete(1)))
    }

    @Test
    fun whatIsAlreadyHereDoesNotArriveAgain() {
        assertFalse(edit(1).beats(edit(1)))
        assertFalse(delete(2).beats(delete(1)))
    }

    @Test
    fun equalNumbersAreSettledTheSameWayOnBothPhones() {
        assertTrue(edit(5, "b").beats(edit(5, "a")))
        assertFalse(edit(5, "a").beats(edit(5, "b")))
    }

    @Test
    fun whatUndoBringsBackBeatsItsOwnDelete() {
        val deleted = Version(2, "a", deleted = true, born = 1)
        val brought = Version(3, "a", deleted = false, born = 3)
        assertTrue(brought.beats(deleted))
        assertFalse(deleted.beats(brought))
        // An edit made without knowing of the delete does not.
        assertFalse(Version(4, "b", deleted = false, born = 1).beats(deleted))
    }

    // The coffee: the tablet's clock is an hour fast, and the phone corrects it afterwards.
    @Test
    fun aChangeMadeAfterSeeingAnotherWinsDespiteAFastClock() {
        val fast = nextNumber(now = 1300, seen = 0)
        val correction = nextNumber(now = 1210, seen = fast)
        assertEquals(1301, correction)
        assertTrue(edit(correction, "phone").beats(edit(fast, "tablet")))
        // Once the clock is past everything seen, it is the number again.
        assertEquals(1402, nextNumber(now = 1402, seen = correction))
    }
}
