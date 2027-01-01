package com.qashyapp.qashy.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** [amount] as it should read right now: a change is counted through, not jumped to. */
@Composable
fun rolling(amount: Long): Long {
    var shown by remember { mutableLongStateOf(amount) }
    LaunchedEffect(amount) {
        val from = shown
        if (from != amount) {
            // The wait lets a closing sheet get out of the way first.
            animate(0f, 1f, animationSpec = tween(700, delayMillis = 150)) { step, _ ->
                shown = from + Math.round((amount.toDouble() - from.toDouble()) * step.toDouble())
            }
        }
    }
    return shown
}
