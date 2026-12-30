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
        gate.leave()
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
        gate.leave()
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
        gate.leave()
        time += 90_000
        gate.promptClosed(passed = true)
        gate.comeBack()
        assertFalse(gate.locked!!)
    }

    @Test
    fun underAPasswordTheRecordsShutWhenTheTimeRunsOutWithoutAnyoneComingBack() {
        password = true
        unlocked()
        gate.leave()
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
        gate.follow(rightAway)
        gate.leave()
        assertEquals(1, closed)
    }

    @Test
    fun withoutAPasswordTheRecordsStayOpenForSync() {
        unlocked()
        gate.leave()
        time += 120_000
        gate.expire()
        assertEquals(0, closed)
    }

    @Test
    fun theRecordsStayOpenWhileThePhonesPromptIsUp() {
        password = true
        unlocked()
        gate.promptOpened()
        gate.leave()
        time += 90_000
        gate.expire()
        assertEquals(0, closed)
    }

    @Test
    fun aScreenMadeAnewStillJudgesTheTimeAway() {
        unlocked()
        gate.leave()
        time += 60_000
        // It has yet to read the settings.
        gate.comeBack()
        assertTrue(gate.locked!!)
    }

    @Test
    fun leavingBeforeTheSettingsAreReadGoesByTheLastOnesSeen() {
        unlocked()
        gate.leave()
        time += 59_000
        gate.comeBack()
        assertFalse(gate.locked!!)
        gate.leave()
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
        timed.leave()
        assertEquals(1, scope.coroutineContext.job.children.count())
        timed.comeBack()
        assertTrue(scope.coroutineContext.job.children.all { it.isCancelled })
    }

    @Test
    fun aPromptDismissedAfterTheTimeRanOutShutsTheRecordsThoughNobodyIsBack() {
        password = true
        unlocked()
        gate.promptOpened()
        gate.leave()
        time += 60_000
        gate.expire()
        assertEquals(0, closed)
        gate.promptClosed(passed = false)
        assertEquals(1, closed)
        assertTrue(gate.locked!!)
    }

    @Test
    fun settingsArrivingWhileAwayStillLockOnReturn() {
        gate.start(Settings(setupDone = true))
        gate.open()
        gate.leave()
        time += 60_000
        gate.follow(locked)
        gate.comeBack()
        assertTrue(gate.locked!!)
    }

    @Test
    fun shorteningTheDelayWhileAwayUsesTheNewOne() {
        gate.start(locked.copy(lockDelay = LockDelay.FiveMinutes))
        gate.open()
        gate.leave()
        time += 1_000
        gate.follow(locked.copy(lockDelay = LockDelay.Now))
        gate.comeBack()
        assertTrue(gate.locked!!)
    }

    @Test
    fun aPasswordSetJustBeforeLeavingArmsTheTimer() {
        gate.start(Settings(setupDone = true))
        gate.open()
        password = true
        gate.leave()
        time += 60_000
        gate.expire()
        assertEquals(1, closed)
        assertTrue(gate.locked!!)
    }

    @Test
    fun aPasswordTurnedOnWhileAwayArmsTheTimer() {
        val open = locked.copy(biometricLock = false)
        gate.start(open)
        gate.open()
        gate.leave()
        password = true
        gate.follow(open)
        time += 60_000
        gate.expire()
        assertEquals(1, closed)
        assertTrue(gate.locked!!)
    }

    @Test
    fun lengtheningTheDelayWhileAwayRestartsTheTimerForWhatIsLeft() {
        password = true
        gate.start(locked)
        gate.open()
        gate.leave()
        time += 40_000
        gate.follow(locked.copy(lockDelay = LockDelay.FiveMinutes))
        time += 259_000
        gate.expire()
        assertEquals(0, closed)
        time += 1_000
        gate.expire()
        assertEquals(1, closed)
        assertTrue(gate.locked!!)
    }

    @Test
    fun removingThePasswordWhileAwayStopsTheShutdownTimer() {
        password = true
        val open = Settings(setupDone = true)
        gate.start(open)
        gate.open()
        gate.leave()
        password = false
        gate.follow(open)
        time += 60_000
        gate.expire()
        assertEquals(0, closed)
        gate.comeBack()
        assertFalse(gate.locked!!)
    }

    @Test
    fun afterErasingTheLockNoLongerCatchesSomeone() {
        gate.start(locked)
        gate.open()
        gate.leave()
        time += 30_000
        gate.follow(Settings())
        time += 30_000
        gate.comeBack()
        assertFalse(gate.locked!!)
    }

    @Test
    fun settingsBeforeSetupNeverLock() {
        val early = Settings(setupDone = false, biometricLock = true)
        gate.start(early)
        assertFalse(gate.locked!!)
        gate.open()
        gate.leave()
        time += 60_000
        gate.follow(early)
        gate.comeBack()
        assertFalse(gate.locked!!)
    }

    @Test
    fun recordsWhoseSettingsAreLostAreNotShownWithoutACheck() {
        Gate({ false }, {}, CoroutineScope(Dispatchers.Unconfined), { time }, unsure = { true }).apply {
            start(Settings())
            assertEquals(true, this.locked)
        }
    }
}
