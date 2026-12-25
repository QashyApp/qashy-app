package com.qashyapp.qashy.setup

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import kotlinx.coroutines.launch

enum class LockChoice { Standard, Password }

enum class BudgetPeriod(val step: Int, val presets: List<Int>, val start: Int) {
    Week(step = 50, presets = listOf(500, 800, 1200), start = 800),
    Month(step = 250, presets = listOf(2000, 3500, 5000), start = 3500),
}

const val MIN_PASSWORD = 8

/** 0 too short, 1 weak, 2 good, 3 strong. */
fun passwordStrength(password: CharSequence): Int {
    if (password.length < MIN_PASSWORD) return 0
    val kinds = listOf(
        password.any { it.isLowerCase() },
        password.any { it.isUpperCase() },
        password.any { it.isDigit() },
        password.any { !it.isLetterOrDigit() },
    ).count { it }
    return when {
        password.length >= 14 || (password.length >= 12 && kinds >= 3) -> 3
        password.length >= 10 || kinds >= 3 -> 2
        else -> 1
    }
}

/**
 * The answers given during first setup. So far only the currency is saved: the lock is applied once
 * the database exists, and the budget once budgets do.
 */
class SetupViewModel(private val store: SettingsStore) : ViewModel() {
    var currency by mutableStateOf(Settings().currency)

    var lock by mutableStateOf(LockChoice.Standard)
    var biometricLock by mutableStateOf(false)
    var biometricUnlock by mutableStateOf(false)
    val password = TextFieldState()
    val repeated = TextFieldState()

    var period by mutableStateOf(BudgetPeriod.Month)
        private set
    var amount by mutableIntStateOf(BudgetPeriod.Month.start)
    var hasBudget by mutableStateOf(false)

    fun choosePeriod(value: BudgetPeriod) {
        if (value == period) return
        period = value
        amount = value.start
    }

    fun step(direction: Int) {
        amount = (amount + direction * period.step).coerceAtLeast(period.step)
    }

    fun finish() {
        password.clearText()
        repeated.clearText()
        viewModelScope.launch { store.finishSetup(currency) }
    }
}
