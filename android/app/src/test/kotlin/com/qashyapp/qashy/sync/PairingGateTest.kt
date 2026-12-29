package com.qashyapp.qashy.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A pairing attempt is either cancelled before it commits, or commits and refuses cancellation. */
class PairingGateTest {
    @Test
    fun cancelBeforeCommitWins() {
        val gate = PairingGate()
        assertTrue(gate.cancel())
        assertFalse(gate.commit())
        assertTrue(gate.isCancelled())
        assertFalse(gate.isFinishing())
    }

    @Test
    fun commitBeforeCancelLetsTheHandoverFinish() {
        val gate = PairingGate()
        assertTrue(gate.commit())
        assertFalse(gate.cancel())
        assertTrue(gate.isFinishing())
        assertFalse(gate.isCancelled())

        gate.finish()
        assertFalse(gate.isFinishing())
        assertTrue(gate.cancel())
        assertTrue(gate.isCancelled())
    }

    @Test
    fun aFreshAttemptAfterAFailedCommitCanStillCommitOrCancel() {
        val gate = PairingGate()
        assertTrue(gate.commit())
        gate.finish()
        assertTrue(gate.commit())
        assertFalse(gate.cancel())
    }
}
