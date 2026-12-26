package com.qashyapp.qashy.lock

import com.qashyapp.qashy.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

    private fun unlocked() {
        gate.start(locked)
        gate.open()
    }

    private fun awayFor(seconds: Long) {
        gate.leave(LockDelay.OneMinute)
        time += seconds * 1000
        gate.comeBack(locked)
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
        gate.leave(LockDelay.OneMinute)
        gate.promptClosed(passed = false)
        time += 60_000
        gate.comeBack(locked)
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
        gate.leave(LockDelay.OneMinute)
        time += 90_000
        gate.promptClosed(passed = true)
        gate.comeBack(locked)
        assertFalse(gate.locked!!)
    }

    @Test
    fun underAPasswordTheRecordsShutWhenTheTimeRunsOutWithoutAnyoneComingBack() {
        password = true
        unlocked()
        gate.leave(LockDelay.OneMinute)
        time += 59_000
        gate.expire()
        assertEquals(0, closed)

        time += 1_000
        gate.expire()
        assertEquals(1, closed)
        assertTrue(gate.locked!!)
        gate.comeBack(locked)
        assertEquals(1, closed)
    }

    @Test
    fun lockingRightAwayShutsAPasswordsRecordsOnLeaving() {
        password = true
        unlocked()
        gate.leave(LockDelay.Now)
        assertEquals(1, closed)
    }

    @Test
    fun withoutAPasswordTheRecordsStayOpenForSync() {
        unlocked()
        gate.leave(LockDelay.Now)
        time += 120_000
        gate.expire()
        assertEquals(0, closed)
    }

    @Test
    fun theRecordsStayOpenWhileThePhonesPromptIsUp() {
        password = true
        unlocked()
        gate.promptOpened()
        gate.leave(LockDelay.OneMinute)
        time += 90_000
        gate.expire()
        assertEquals(0, closed)
    }

    @Test
    fun recordsWhoseSettingsAreLostAreNotShownWithoutACheck() {
        Gate({ false }, {}, CoroutineScope(Dispatchers.Unconfined), { time }, unsure = { true }).apply {
            start(Settings())
            assertEquals(true, this.locked)
        }
    }
}
