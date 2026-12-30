package com.qashyapp.qashy.budget

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.qashyapp.qashy.R
import com.qashyapp.qashy.db.Category
import java.util.Locale

/** The amount a budget row shows: the one its period ran under, which a finished one keeps. */
val BudgetRow.shownAmount: Long
    get() = standing.amount

/** What a budget goes by: its name, else what it counts, else how often it comes round. */
@Composable
fun budgetTitle(name: String, counted: Set<String>, kind: BudgetKind, categories: List<Category>): String {
    if (name.isNotBlank()) return name.trim()
    val names = categories.filter { it.id in counted }.map { it.name }
    return when {
        names.size > 1 -> stringResource(R.string.list_and, names.dropLast(1).joinToString(", "), names.last())
        names.size == 1 -> names.single()
        kind == BudgetKind.Week -> stringResource(R.string.weekly)
        kind == BudgetKind.Month -> stringResource(R.string.monthly)
        else -> stringResource(R.string.custom)
    }
}

@Composable
fun budgetTitle(plan: Plan, categories: List<Category>): String =
    budgetTitle(plan.budget.name, plan.categories, plan.budget.kind, categories)

/** Where the word "budget" comes next, one named "Food budget" doesn't say it twice. */
fun String.beforeBudget(): String = if (endsWith(" budget", ignoreCase = true)) dropLast(" budget".length) else this

/** The title in the middle of a sentence that goes on to say "budget", as in "of your ₪500 weekly budget". */
@Composable
fun budgetInSentence(plan: Plan, categories: List<Category>): String {
    val title = budgetTitle(plan, categories)
    // Only the name of how often it comes round is Qashy's own word: the rest are names.
    val own = plan.budget.name.isBlank() && categories.none { it.id in plan.categories }
    return if (own) title.lowercase(Locale.ENGLISH) else title.beforeBudget()
}
