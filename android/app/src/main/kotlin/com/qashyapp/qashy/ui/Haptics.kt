package com.qashyapp.qashy.ui

import android.os.Build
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

/** Vibrations Android 14 added, each with the nearest one Android 13 has. */
object Haptics {
    private val newer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /** Passing from one choice to the next. */
    val step = if (newer) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK

    /** The finer one, for each letter or icon a drop passes. */
    val ridge = if (newer) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.TEXT_HANDLE_MOVE

    /** Picking something up to drag it. */
    val lift = if (newer) HapticFeedbackConstants.DRAG_START else HapticFeedbackConstants.LONG_PRESS
}
