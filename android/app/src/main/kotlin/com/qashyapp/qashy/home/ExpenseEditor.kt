package com.qashyapp.qashy.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.category.CategorySheet
import com.qashyapp.qashy.expense.ExpenseSheet
import com.qashyapp.qashy.rates.Rates

/** The expense sheet, while there is an expense being added or changed. */
@Composable
fun ExpenseEditor(model: HomeViewModel, categories: CategoriesViewModel, rates: Rates) {
    // Read ahead of any sheet: it opens scrolled to the chosen category.
    val all by model.categories.collectAsStateWithLifecycle(emptyList())
    val draft = model.draft ?: return
    var making by rememberSaveable { mutableStateOf(false) }
    // A sheet that comes back after a failed save is a new one, ready to be tapped.
    key(draft.failures) {
        ExpenseSheet(
            draft,
            all,
            model.today,
            rates,
            onNewCategory = { making = true },
            onSave = { model.save(draft, it) },
            onDelete = {
                draft.editing?.let { expense ->
                    model.close()
                    model.delete(expense, expense.name.ifEmpty { all.firstOrNull { it.id == expense.categoryId }?.name.orEmpty() })
                }
            },
            onDismiss = model::close,
        )
    }
    if (making) {
        CategorySheet(
            category = null,
            others = all,
            expenses = 0,
            model = categories,
            onSave = { name, logo, picture ->
                val before = draft.category
                draft.category = categories.save(null, name, logo, picture) {
                    draft.category = before
                    draft.failures++
                }
                making = false
            },
            onDelete = {},
            onDismiss = { making = false },
        )
    }
}
