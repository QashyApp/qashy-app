package com.qashyapp.qashy.ui

import android.icu.util.Calendar
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Such as "12 Dec", with the year only when it isn't this one. */
fun shortDate(day: LocalDate, today: LocalDate): String =
    day.format(if (day.year == today.year) dayMonth else dayMonthYear)

/** Such as "12 Dec", without the year. */
fun dayMonthDate(day: LocalDate): String = day.format(dayMonth)

/** What a budget widget writes at its two ends, and the most room either has. */
internal data class WidgetEnds(val first: String?, val last: String?, val room: Float)

/**
 * The dates at a budget widget's ends. Both keep their year where they fit; otherwise just day
 * and month, each only while it stays readable in its half. One that can't is left out.
 */
internal fun widgetDayLabels(
    first: LocalDate,
    last: LocalDate,
    today: LocalDate,
    room: Float,
    gap: Float,
    squeeze: Float = 0.75f,
    widthOf: (String) -> Float,
): WidgetEnds {
    val fullFirst = shortDate(first, today)
    val fullLast = shortDate(last, today)
    if (widthOf(fullFirst) + widthOf(fullLast) + gap <= room) return WidgetEnds(fullFirst, fullLast, room)
    val half = ((room - gap) / 2f).coerceAtLeast(0f)
    fun fits(label: String) = widthOf(label) * squeeze <= half
    val shortFirst = dayMonthDate(first)
    val shortLast = dayMonthDate(last)
    return WidgetEnds(shortFirst.takeIf(::fits), shortLast.takeIf(::fits), half)
}

/** How long from [now] until just after the next midnight, on a day that may be longer or shorter than others. */
fun millisUntilTomorrow(now: ZonedDateTime): Long =
    Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone)).toMillis() + 1_000

/** The first day of the week where the phone is. */
fun regionWeekStart(): DayOfWeek {
    // Calendar counts from Sunday as 1.
    val first = Calendar.getInstance(Locale.getDefault()).firstDayOfWeek
    return DayOfWeek.SUNDAY.plus((first - 1).toLong())
}
