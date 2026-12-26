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

    private var leftAt: Long? = null
    private var wait = LockDelay.OneMinute
    private var timer: Job? = null
    private var prompting = false

    /** A return that happened while the phone's prompt was up, to be judged when it closes. */
    private var returned: Settings? = null

    fun start(settings: Settings) {
        if (locked == null) locked = needsLock(settings)
    }

    /** Noted even during a prompt: someone can walk away with it open. */
    fun leave(lockDelay: LockDelay) {
        leftAt = now()
        wait = lockDelay
        returned = null
        timer?.cancel()
        // Under a password the records are shut when the time runs out, not only on the way back.
        if (passwordOn()) {
            timer = scope.launch {
                delay(lockDelay.millis)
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

    fun comeBack(settings: Settings) {
        // The phone's PIN screen counts as leaving, so wait for its answer.
        if (prompting) {
            returned = settings
            return
        }
        timer?.cancel()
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

    private fun lock(): Job {
        locked = true
        count.value++
        // Queued at once, so a quick unlock can't run before it and be undone.
        return scope.launch(start = CoroutineStart.UNDISPATCHED) { closeDatabase() }
    }

    private fun needsLock(settings: Settings) =
        passwordOn() || unsure() || (settings.setupDone && settings.biometricLock)
}
