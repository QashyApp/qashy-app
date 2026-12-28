package com.qashyapp.qashy.lock

import com.qashyapp.qashy.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GateTest {
    private var time = 0L
    private var closed = 0
    private var password = false
    private val gate = Gate({ password }, { closed++ }, CoroutineScope(Dispatchers.Unconfined), { time })

    private val locked = Settings(setupDone = true, biometricLock = true, lockDelay = LockDelay.OneMinute)
    private val rightAway = locked.copy(lockDelay = LockDelay.Now)

    private fun unlocked() {
        gate.start(locked)
        gate.open()
    }

    private fun awayFor(seconds: Long) {
        gate.leave(locked)
        time += seconds * 1000
        gate.comeBack()
    }

    @Test
    fun startsLockedOnlyWhenThereIsALock() {
        gate.start(Settings(setupDone = true))
        assertEquals(false, gate.locked)
    }

    @Test
    fun aPasswordLocksWhateverTheSettingsSay() {
        password = true
        gate.start(Settings())
        assertEquals(true, gate.locked)
    }

    @Test
    fun locksAndClosesTheDatabaseAfterTheDelay() {
        unlocked()
        awayFor(seconds = 59)
        assertFalse(gate.locked!!)
        awayFor(seconds = 60)
        assertTrue(gate.locked!!)
        assertEquals(1, closed)
    }

    @Test
    fun leavingWithAPromptOpenStillLocks() {
        unlocked()
        gate.promptOpened()
        gate.leave(locked)
        gate.promptClosed(passed = false)
        time += 60_000
        gate.comeBack()
        assertTrue(gate.locked!!)
    }

    @Test
    fun aPromptThatIsDismissedAfterALongWaitLocks() {
        unlocked()
        gate.promptOpened()
        awayFor(seconds = 60)
        assertFalse(gate.locked!!)
        gate.promptClosed(passed = false)
        assertTrue(gate.locked!!)
    }

    @Test
    fun passingThePromptForgivesTheTimeOnThePinScreen() {
        unlocked()
        // The phone may answer before or after the app is back.
        gate.promptOpened()
        awayFor(seconds = 90)
        gate.promptClosed(passed = true)
        assertFalse(gate.locked!!)

        gate.promptOpened()
        gate.leave(locked)
        time += 90_000
        gate.promptClosed(passed = true)
        gate.comeBack()
        assertFalse(gate.locked!!)
    }

    @Test
    fun underAPasswordTheRecordsShutWhenTheTimeRunsOutWithoutAnyoneComingBack() {
        password = true
        unlocked()
        gate.leave(locked)
        time += 59_000
        gate.expire()
        assertEquals(0, closed)

        time += 1_000
        gate.expire()
        assertEquals(1, closed)
        assertTrue(gate.locked!!)
        gate.comeBack()
        assertEquals(1, closed)
    }

    @Test
    fun lockingRightAwayShutsAPasswordsRecordsOnLeaving() {
        password = true
        unlocked()
        gate.leave(rightAway)
        assertEquals(1, closed)
    }

    @Test
    fun withoutAPasswordTheRecordsStayOpenForSync() {
        unlocked()
        gate.leave(rightAway)
        time += 120_000
        gate.expire()
        assertEquals(0, closed)
    }

    @Test
    fun theRecordsStayOpenWhileThePhonesPromptIsUp() {
        password = true
        unlocked()
        gate.promptOpened()
        gate.leave(locked)
        time += 90_000
        gate.expire()
        assertEquals(0, closed)
    }

    @Test
    fun aScreenMadeAnewStillJudgesTheTimeAway() {
        unlocked()
        gate.leave(locked)
        time += 60_000
        // It has yet to read the settings.
        gate.comeBack()
        assertTrue(gate.locked!!)
    }

    @Test
    fun leavingBeforeTheSettingsAreReadGoesByTheLastOnesSeen() {
        unlocked()
        gate.leave(null)
        time += 59_000
        gate.comeBack()
        assertFalse(gate.locked!!)
        gate.leave(null)
        time += 60_000
        gate.comeBack()
        assertTrue(gate.locked!!)
    }

    @Test
    fun comingBackInTimeStopsTheTimer() = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        val timed = Gate({ true }, { closed++ }, scope, { time })
        timed.start(locked)
        timed.open()
        timed.leave(locked)
        assertEquals(1, scope.coroutineContext.job.children.count())
        timed.comeBack()
        assertTrue(scope.coroutineContext.job.children.all { it.isCancelled })
    }

    @Test
    fun aPromptDismissedAfterTheTimeRanOutShutsTheRecordsThoughNobodyIsBack() {
        password = true
        unlocked()
        gate.promptOpened()
        gate.leave(locked)
        time += 60_000
        gate.expire()
        assertEquals(0, closed)
        gate.promptClosed(passed = false)
        assertEquals(1, closed)
        assertTrue(gate.locked!!)
    }

    @Test
    fun recordsWhoseSettingsAreLostAreNotShownWithoutACheck() {
        Gate({ false }, {}, CoroutineScope(Dispatchers.Unconfined), { time }, unsure = { true }).apply {
            start(Settings())
            assertEquals(true, this.locked)
        }
    }
}
