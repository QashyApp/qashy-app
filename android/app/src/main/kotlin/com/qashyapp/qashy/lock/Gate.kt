package com.qashyapp.qashy.lock

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Whether the app may be seen. It lives as long as the process, which always starts out locked. */
class Gate(
    private val passwordOn: () -> Boolean,
    private val closeDatabase: suspend () -> Unit,
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    /** True while records are here whose settings are lost: they are not shown without a check. */
    private val unsure: () -> Boolean = { false },
) {

    /** Null until the first look at the settings. */
    var locked by mutableStateOf<Boolean?>(null)
        private set

    private val count = MutableStateFlow(0)

    /** Counts the lockings. It moves at once, ahead of anything Android hands the app on its return. */
    val locks: StateFlow<Int> = count.asStateFlow()

    /** The last settings seen. A screen made anew has yet to read them when someone comes back. */
    private var known: Settings? = null

    private var leftAt: Long? = null
    private var wait = LockDelay.Now
    private var timer: Job? = null

    /** The phone's prompt is up. */
    var prompting = false
        private set

    /** Someone came back while the phone's prompt was up, to be judged when it closes. */
    private var returned = false

    fun start(settings: Settings) {
        known = settings
        if (locked == null) locked = needsLock(settings)
    }

    /** Noted even during a prompt: someone can walk away with it open. */
    fun leave(settings: Settings?) {
        if (settings != null) known = settings
        leftAt = now()
        wait = known?.lockDelay ?: LockDelay.Now
        returned = false
        timer?.cancel()
        // Under a password the records are shut when the time runs out, not only on the way back.
        if (passwordOn()) {
            timer = scope.launch {
                delay(wait.millis)
                expire()
            }
        }
    }

    /**
     * Shuts the records of a password lock if the time away has run out. A frozen app's timer is
     * late, so background work calls this before it reads. Returns the closing, if it started one.
     */
    fun expire(): Job? {
        val left = leftAt ?: return null
        if (prompting || !passwordOn() || !shouldLock(left, now(), wait)) return null
        leftAt = null
        return lock()
    }

    fun comeBack() {
        // The phone's PIN screen counts as leaving, so wait for its answer.
        if (prompting) {
            returned = true
            return
        }
        timer?.cancel()
        val left = leftAt ?: return
        leftAt = null
        if (known?.let(::needsLock) == true && shouldLock(left, now(), wait)) lock()
    }

    fun promptOpened() {
        prompting = true
    }

    /** Passing the prompt proves who is there, so the time away no longer matters. */
    fun promptClosed(passed: Boolean) {
        prompting = false
        if (passed) leftAt = null
        if (returned) comeBack()
        returned = false
        // The time may have run out under the prompt, with nobody back.
        expire()
    }

    fun open() {
        locked = false
    }

    private fun lock(): Job {
        locked = true
        count.value++
        // Queued at once, so a quick unlock can't run before it and be undone.
        return scope.launch(start = CoroutineStart.UNDISPATCHED) { closeDatabase() }
    }

    private fun needsLock(settings: Settings) =
        passwordOn() || unsure() || (settings.setupDone && settings.biometricLock)
}
