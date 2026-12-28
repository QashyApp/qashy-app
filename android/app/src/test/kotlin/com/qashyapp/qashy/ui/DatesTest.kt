package com.qashyapp.qashy.ui

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DatesTest {
    private fun hours(at: String) = (millisUntilTomorrow(ZonedDateTime.parse(at)) - 1_000) / 3_600_000.0

    @Test
    fun tomorrowComesRightAfterMidnight() {
        assertEquals(2.5, hours("2026-12-18T21:30+02:00[Asia/Jerusalem]"), 0.0)
        assertEquals(24.0, hours("2026-12-18T00:00+02:00[Asia/Jerusalem]"), 0.0)
    }

    @Test
    fun aDayWhenTheClocksChangeIsLongerOrShorter() {
        assertEquals(23.0, hours("2026-03-27T00:00+02:00[Asia/Jerusalem]"), 0.0)
        assertEquals(25.0, hours("2026-10-25T00:00+03:00[Asia/Jerusalem]"), 0.0)
        // Cairo's clocks skip midnight itself, so its day starts at one.
        assertEquals(24.0, hours("2026-04-23T00:00+02:00[Africa/Cairo]"), 0.0)
    }
}
