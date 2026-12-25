package com.qashyapp.qashy.subs

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.qashyapp.qashy.R
import com.qashyapp.qashy.ui.ComingSoon
import com.qashyapp.qashy.ui.TabScreen

@Composable
fun SubsScreen() {
    TabScreen(stringResource(R.string.tab_subs)) { ComingSoon(stringResource(R.string.subs_coming)) }
}
