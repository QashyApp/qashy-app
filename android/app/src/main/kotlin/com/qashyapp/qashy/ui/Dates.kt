package com.qashyapp.qashy.ui

import android.icu.util.Calendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Such as "12 Dec", with the year only when it isn't this one. */
fun shortDate(day: LocalDate, today: LocalDate): String =
    day.format(if (day.year == today.year) dayMonth else dayMonthYear)

/** The first day of the week where the phone is. */
fun regionWeekStart(): DayOfWeek {
    // Calendar counts from Sunday as 1.
    val first = Calendar.getInstance(Locale.getDefault()).firstDayOfWeek
    return DayOfWeek.SUNDAY.plus((first - 1).toLong())
}
