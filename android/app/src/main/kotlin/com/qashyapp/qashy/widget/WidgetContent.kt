package com.qashyapp.qashy.widget

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.qashyapp.qashy.budget.BudgetKind
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.budget.Spending
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.budget.gone
import com.qashyapp.qashy.budget.isOver
import com.qashyapp.qashy.budget.kind
import com.qashyapp.qashy.budget.periodOn
import com.qashyapp.qashy.budget.standing
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.DayTotal
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.time.DayOfWeek
import java.time.LocalDate

/** What the widgets show, and so all that is kept of it outside a password. */
class WidgetContent(val currency: String, val budget: BudgetFigures?, val subs: List<SubFigure>)

/** The Home budget as last read, with what it takes to move it on to a later day. */
data class BudgetFigures(
    /** How often it comes round, its amount and whether it carries over: no id and no name. */
    val budget: Budget,
    /** A day of the period these figures are of: its first. */
    val first: LocalDate,
    /** That period's own amount, and what was carried into it. */
    val amount: Long,
    val carried: Long,
    /** What was spent on each day from [first] on. */
    val spent: Map<Long, Long>,
) {
    /**
     * How the budget stands on [today]. Periods that have ended since are closed the way the app
     * closes them: nothing can have been logged meanwhile, as the app stayed locked.
     */
    fun standing(today: LocalDate, weekStart: DayOfWeek): Standing {
        var period = budget.periodOn(first, weekStart)
        var amount = amount
        var carried = carried
        fun daily() = period.all.map { spent[it.toEpochDay()] ?: 0 }.toList()
        while (today.isAfter(period.last) && !budget.isOver(today)) {
            val next = budget.periodOn(period.last.plusDays(1), weekStart)
            if (!next.first.isAfter(period.first)) break
            carried = if (budget.carryFrom != null) amount + carried - daily().sum() else 0
            amount = budget.amountMinor
            period = next
        }
        return Standing(budget.kind, period, amount, carried, daily(), period.gone(today))
    }
}

/** The figures of [plan] on [today], cut down to what a widget needs. */
fun figures(plan: Plan, totals: List<DayTotal>, today: LocalDate, weekStart: DayOfWeek): BudgetFigures {
    val standing = plan.standing(today, today, Spending(totals), weekStart)
    val first = standing.period.first
    val counted = totals.filter {
        it.day >= first.toEpochDay() && (plan.categories.isEmpty() || it.categoryId in plan.categories)
    }
    return BudgetFigures(
        budget = plan.budget.copy(id = "", name = "", createdAt = 0, updatedAt = 0),
        first = first,
        amount = standing.amount,
        carried = standing.carried,
        spent = counted.groupBy { it.day }.mapValues { (_, days) -> days.sumOf { it.total } },
    )
}

/** An upcoming charge, as a widget writes it. */
class SubFigure(
    val name: String,
    /** Already written out, in the home currency where there is a rate. */
    val amount: String,
    val due: LocalDate,
    val tile: Bitmap?,
)

/** Raised when the layout below changes; an older copy is then dropped. */
private const val FORMAT = 1

internal fun encode(content: WidgetContent): ByteArray = ByteArrayOutputStream().also { bytes ->
    DataOutputStream(bytes).apply {
        writeByte(FORMAT)
        writeUTF(content.currency)
        writeBoolean(content.budget != null)
        content.budget?.let { figures ->
            val budget = figures.budget
            writeUTF(budget.period)
            writeLong(budget.amountMinor)
            writeBoolean(budget.repeats)
            writeOptional(budget.firstDay)
            writeOptional(budget.lastDay)
            writeOptional(budget.carryFrom)
            writeLong(figures.first.toEpochDay())
            writeLong(figures.amount)
            writeLong(figures.carried)
            writeInt(figures.spent.size)
            figures.spent.forEach { (day, total) ->
                writeLong(day)
                writeLong(total)
            }
        }
        writeInt(content.subs.size)
        content.subs.forEach { sub ->
            writeUTF(sub.name)
            writeUTF(sub.amount)
            writeLong(sub.due.toEpochDay())
            val picture = sub.tile?.let { tile ->
                ByteArrayOutputStream().also { tile.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            }
            writeInt(picture?.size ?: 0)
            picture?.let(::write)
        }
    }
}.toByteArray()

/** Null for a copy written in another format. */
internal fun decodeContent(bytes: ByteArray): WidgetContent? {
    val input = DataInputStream(ByteArrayInputStream(bytes))
    if (input.readByte().toInt() != FORMAT) return null
    val currency = input.readUTF()
    val budget = if (!input.readBoolean()) {
        null
    } else {
        val stored = Budget(
            id = "",
            period = input.readUTF(),
            amountMinor = input.readLong(),
            repeats = input.readBoolean(),
            firstDay = input.readOptional(),
            lastDay = input.readOptional(),
            carryFrom = input.readOptional(),
            createdAt = 0,
            updatedAt = 0,
        )
        BudgetFigures(
            budget = stored,
            first = LocalDate.ofEpochDay(input.readLong()),
            amount = input.readLong(),
            carried = input.readLong(),
            spent = List(input.readInt()) { input.readLong() to input.readLong() }.toMap(),
        )
    }
    val subs = List(input.readInt()) {
        val name = input.readUTF()
        val amount = input.readUTF()
        val due = LocalDate.ofEpochDay(input.readLong())
        val picture = ByteArray(input.readInt()).also(input::readFully)
        SubFigure(name, amount, due, if (picture.isEmpty()) null else BitmapFactory.decodeByteArray(picture, 0, picture.size))
    }
    return WidgetContent(currency, budget, subs)
}

private fun DataOutputStream.writeOptional(value: Long?) {
    writeBoolean(value != null)
    value?.let(::writeLong)
}

private fun DataInputStream.readOptional(): Long? = if (readBoolean()) readLong() else null
