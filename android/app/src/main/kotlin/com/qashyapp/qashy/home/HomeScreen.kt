package com.qashyapp.qashy.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.qashyapp.qashy.R
import com.qashyapp.qashy.ui.ComingSoon
import com.qashyapp.qashy.ui.TabScreen

@Composable
fun HomeScreen() {
    TabScreen(stringResource(R.string.tab_home)) { ComingSoon(stringResource(R.string.home_coming)) }
}
