package com.qashyapp.qashy.home

import com.qashyapp.qashy.budget.Standing
import java.time.LocalDate

enum class DayState { Past, Today, Ahead }

/** One bar of the day chart, [height] from 0 to 1. A long period puts several days in each. */
data class DayBar(val height: Float, val state: DayState)

private const val MOST_BARS = 92
private const val LOWEST = 4f / 118f

/**
 * What was spent each day so far, then what each day left can take. An even day of the budget
 * reaches one [headroom]th of the way up.
 */
fun dayBars(standing: Standing, today: LocalDate, headroom: Float): List<DayBar> {
    val count = standing.period.count
    val each = (count + MOST_BARS - 1) / MOST_BARS
    val top = maxOf(1f, standing.limit.toFloat() / count * headroom * each)
    return standing.period.all.toList().withIndex().chunked(each).map { days ->
        val value = days.sumOf { (i, day) -> if (day.isAfter(today)) standing.perDay else standing.daily[i] }
        DayBar(
            (value / top).coerceIn(LOWEST, 1f),
            when {
                days.any { it.value == today } -> DayState.Today
                days.first().value.isAfter(today) -> DayState.Ahead
                else -> DayState.Past
            },
        )
    }
}
