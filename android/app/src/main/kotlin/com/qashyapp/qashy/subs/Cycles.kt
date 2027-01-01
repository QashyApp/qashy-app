package com.qashyapp.qashy.subs

import com.qashyapp.qashy.db.Subscription
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** How often a subscription comes round, as the add sheet offers it. */
enum class Cycle { Week, Month, Year, Custom }

const val WEEK = "week"
const val MONTH = "month"

val Subscription.cycle: Cycle
    get() = when {
        unit == WEEK && every == 1 -> Cycle.Week
        unit == MONTH && every == 1 -> Cycle.Month
        unit == MONTH && every == 12 -> Cycle.Year
        else -> Cycle.Custom
    }

/** The day of the [index]th charge from the anchor. */
fun Subscription.chargeDay(index: Int): LocalDate = chargeDay(LocalDate.ofEpochDay(anchorDay), unit, every, index)

/**
 * The day of the [index]th charge from [anchor]. Each is counted from the anchor, so one on the 31st
 * falls on the last day of a shorter month and returns to the 31st after it.
 */
fun chargeDay(anchor: LocalDate, unit: String, every: Int, index: Int): LocalDate {
    val step = every.coerceAtLeast(1)
    val units = index.toLong() * step
    return if (unit == WEEK) anchor.plusWeeks(units) else anchor.plusMonths(units)
}

/** The next charge that is neither paid nor skipped. */
val Subscription.due: LocalDate get() = chargeDay(settled)

fun Subscription.isDue(today: LocalDate): Boolean = !paused && !due.isAfter(today)

/** How many charges are still to pay up to [last], overdue ones included. */
fun Subscription.chargesThrough(last: LocalDate): Int =
    if (paused) 0 else generateSequence(settled) { it + 1 }.takeWhile { !chargeDay(it).isAfter(last) }.count()

/** What [priceMinor] charged this often comes to in a year. */
fun yearly(priceMinor: Long, unit: String, every: Int): Double =
    priceMinor * (if (unit == WEEK) 52.0 else 12.0) / every.coerceAtLeast(1)

/** Where a subscription sits on the timeline. */
enum class Group { Due, NextWeek, ThisMonth, NextMonth, Later, Paused }

fun Subscription.group(today: LocalDate): Group = when {
    paused -> Group.Paused
    !due.isAfter(today) -> Group.Due
    !due.isAfter(today.plusDays(7)) -> Group.NextWeek
    YearMonth.from(due) == YearMonth.from(today) -> Group.ThisMonth
    YearMonth.from(due) == YearMonth.from(today).plusMonths(1) -> Group.NextMonth
    else -> Group.Later
}

/** The timeline: each group that has something in it, soonest first. */
fun List<Subscription>.timeline(today: LocalDate): List<Pair<Group, List<Subscription>>> =
    sortedWith(compareBy<Subscription>({ it.due }, { it.createdAt }))
        .groupBy { it.group(today) }
        .toList()
        .sortedBy { it.first }

/** The frequencies worth offering for a reminder [days] ahead: those that would add one. */
fun repeatsFor(days: Int): List<Int> = listOf(1, 2, 3, 7).filter { it < days }

/**
 * The days a reminder of this charge goes out: some days before it, again every so often if
 * asked to, and on the day itself.
 */
fun Subscription.reminderDays(): List<LocalDate> {
    val before = remindDays ?: return emptyList()
    if (paused || every <= 0) return emptyList()
    val due = due
    val first = due.minusDays(before.toLong())
    val early = repeatDays?.let { step ->
        generateSequence(first) { it.plusDays(step.toLong()) }.takeWhile { it.isBefore(due) }.toList()
    } ?: listOf(first)
    return (early + due).distinct()
}

/**
 * This subscription at each charge whose reminders can still go out on or after [from]. A charge
 * left unpaid does not hold back the next one's reminders.
 */
fun Subscription.remindedCharges(from: LocalDate): List<Subscription> {
    val lead = remindDays ?: return emptyList()
    if (paused || every <= 0) return emptyList()
    val charges = ArrayList<Subscription>()
    var index = from(from).settled
    repeat(8) {
        val at = copy(settled = index)
        if (at.reminderDays().any { !it.isBefore(from) }) charges += at
        val nextFirst = at.chargeDay(index + 1).minusDays(lead.toLong())
        if (nextFirst.isAfter(from.plusDays(lead.toLong()))) return charges
        index++
    }
    return charges
}

/** The subscription at its first charge on or after [day], as if any before it had been settled. */
fun Subscription.from(day: LocalDate): Subscription =
    copy(settled = generateSequence(settled) { it + 1 }.first { !chargeDay(it).isBefore(day) })

/** The first day from [from] on which any reminder goes out. One still unpaid doesn't hold up the next. */
fun List<Subscription>.nextReminder(from: LocalDate): LocalDate? =
    flatMap { sub -> sub.remindedCharges(from).flatMap { it.reminderDays() } }.filter { !it.isBefore(from) }.minOrNull()

/** How many days from [today] until [due]; negative once it has passed. */
fun daysUntil(today: LocalDate, due: LocalDate): Int = ChronoUnit.DAYS.between(today, due).toInt()
