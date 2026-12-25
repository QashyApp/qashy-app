package com.qashyapp.qashy.budget

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.qashyapp.qashy.R
import com.qashyapp.qashy.db.Category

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
