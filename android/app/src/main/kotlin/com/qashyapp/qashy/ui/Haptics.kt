package com.qashyapp.qashy.ui

import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** The small buzz for something saved, deleted or paid. Follows the phone's touch feedback setting. */
@Composable
fun rememberConfirm(): () -> Unit {
    val view = LocalView.current
    return remember(view) { { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) } }
}
