package com.qashyapp.qashy.lock

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** Whether the app may be seen. It lives as long as the process, which always starts out locked. */
class Gate(private val locker: Locker, private val scope: CoroutineScope) {

    /** Null until the first look at the settings. */
    var locked by mutableStateOf<Boolean?>(null)
        private set

    /** True while the phone's prompt is up, so that going to it doesn't count as leaving. */
    var prompting = false

    private var leftAt: Long? = null

    fun start(settings: Settings) {
        if (locked == null) locked = needsLock(settings)
    }

    fun leave() {
        if (!prompting) leftAt = SystemClock.elapsedRealtime()
    }

    fun comeBack(settings: Settings) {
        val left = leftAt ?: return
        leftAt = null
        if (needsLock(settings) && shouldLock(left, SystemClock.elapsedRealtime(), settings.lockDelay)) lock()
    }

    fun open() {
        locked = false
    }

    private fun lock() {
        locked = true
        // Queued at once, so a quick unlock can't run before it and be undone.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { locker.lock() }
    }

    private fun needsLock(settings: Settings) =
        locker.passwordOn.value || (settings.setupDone && settings.biometricLock)
}
