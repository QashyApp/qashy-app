package com.qashyapp.qashy.budget

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.qashyapp.qashy.R
import com.qashyapp.qashy.ui.ComingSoon
import com.qashyapp.qashy.ui.TabScreen

@Composable
fun BudgetScreen() {
    TabScreen(stringResource(R.string.tab_budget)) { ComingSoon(stringResource(R.string.budget_coming)) }
}
