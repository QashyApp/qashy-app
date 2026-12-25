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
class Gate(
    private val passwordOn: () -> Boolean,
    private val closeDatabase: suspend () -> Unit,
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {

    /** Null until the first look at the settings. */
    var locked by mutableStateOf<Boolean?>(null)
        private set

    private var leftAt: Long? = null
    private var prompting = false

    /** A return that happened while the phone's prompt was up, to be judged when it closes. */
    private var returned: Settings? = null

    fun start(settings: Settings) {
        if (locked == null) locked = needsLock(settings)
    }

    /** Noted even during a prompt: someone can walk away with it open. */
    fun leave() {
        leftAt = now()
        returned = null
    }

    fun comeBack(settings: Settings) {
        // The phone's PIN screen counts as leaving, so wait for its answer.
        if (prompting) {
            returned = settings
            return
        }
        val left = leftAt ?: return
        leftAt = null
        if (needsLock(settings) && shouldLock(left, now(), settings.lockDelay)) lock()
    }

    fun promptOpened() {
        prompting = true
    }

    /** Passing the prompt proves who is there, so the time away no longer matters. */
    fun promptClosed(passed: Boolean) {
        prompting = false
        if (passed) leftAt = null
        returned?.let(::comeBack)
        returned = null
    }

    fun open() {
        locked = false
    }

    private fun lock() {
        locked = true
        // Queued at once, so a quick unlock can't run before it and be undone.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { closeDatabase() }
    }

    private fun needsLock(settings: Settings) =
        passwordOn() || (settings.setupDone && settings.biometricLock)
}
