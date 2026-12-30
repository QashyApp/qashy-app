package com.qashyapp.qashy.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupStateTest {
    private val state = SetupState(
        steps = listOf(Step.Welcome, Step.Currency, Step.Lock, Step.Password, Step.Budget),
        currency = "USD",
        lock = LockChoice.Password,
        biometricLock = false,
        biometricUnlock = true,
        lockedReminders = true,
        lockedWidgets = true,
        period = BudgetPeriod.Week,
        picked = "USD" to 1_200,
        hasBudget = true,
        copied = null,
    )

    @Test
    fun setupAnswersAndStepsSurviveTheRoundTrip() {
        val text = state.toJson().toString()
        assertEquals(state, SetupState.read(text))
        // Typed passwords are not part of setup's saved state at all.
        assertNull(SetupState::class.java.declaredFields.firstOrNull { it.name.contains("password", ignoreCase = true) })
    }

    @Test
    fun aPasswordSetupResumedPastItsPasswordStepAsksForItAgain() {
        val rewound = state.afterRestore(passwordOn = false)
        assertEquals(listOf(Step.Welcome, Step.Currency, Step.Lock, Step.Password), rewound.steps)

        val atLock = state.copy(steps = listOf(Step.Welcome, Step.Currency, Step.Lock))
        assertEquals(atLock.steps, atLock.afterRestore(passwordOn = false).steps)

        assertEquals(state.steps, state.afterRestore(passwordOn = true).steps)
    }

    @Test
    fun aStandardSetupIsNeverRewound() {
        val standard = state.copy(lock = LockChoice.Standard)
        assertEquals(standard.steps, standard.afterRestore(passwordOn = false).steps)
    }

    @Test
    fun damagedSetupStateIsIgnored() {
        assertNull(SetupState.read("{not json"))
        assertNull(SetupState.read("""{"steps":[]}"""))
    }
}
