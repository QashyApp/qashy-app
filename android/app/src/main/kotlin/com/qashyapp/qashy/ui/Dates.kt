package com.qashyapp.qashy.ui

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Such as "12 Dec", with the year only when it isn't this one. */
fun shortDate(day: LocalDate, today: LocalDate): String =
    day.format(if (day.year == today.year) dayMonth else dayMonthYear)
