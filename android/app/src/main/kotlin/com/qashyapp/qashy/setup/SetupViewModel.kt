package com.qashyapp.qashy.setup

import androidx.annotation.RequiresApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.backup.Backup
import com.qashyapp.qashy.backup.BackupOpener
import com.qashyapp.qashy.backup.Backups
import com.qashyapp.qashy.backup.Documents
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.money.toMinor
import com.qashyapp.qashy.sync.PairState
import com.qashyapp.qashy.sync.PairingFlow
import com.qashyapp.qashy.sync.SYNC_ANDROID
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class LockChoice { Standard, Password }

enum class BudgetPeriod(val step: Int, val presets: List<Int>, val start: Int) {
    Week(step = 50, presets = listOf(500, 800, 1200), start = 800),
    Month(step = 250, presets = listOf(2000, 3500, 5000), start = 3500),
}

/** The answers given during first setup, applied together at the end. */
class SetupViewModel(
    private val store: SettingsStore,
    private val locker: Locker,
    private val backups: Backups,
    documents: Documents,
    /** Starts adding this phone to another's sync group, where Android is new enough. */
    private val pairUp: (suspend () -> PairingFlow)? = null,
    private val onFinishing: () -> Unit = {},
) : ViewModel() {
    var currency by mutableStateOf(Settings().currency)

    /** A backup to start from, in place of an empty app. Its currency and budgets come with it. */
    var restored by mutableStateOf<Backup?>(null)
        private set
    val opener = BackupOpener(backups, documents, viewModelScope) {
        restored = it
        currency = it.settings.currency
    }

    /** Starting empty after all. */
    fun startFresh() {
        if (restored != null) currency = Settings().currency
        restored = null
    }

    /** Set while the sheet for copying from another phone is up. */
    var pairing by mutableStateOf<PairingFlow?>(null)
        private set
    private var pairingJob: Job? = null

    /** The number of expenses copied from another phone, once copying has happened. */
    var copied by mutableStateOf<Int?>(null)
        private set

    @RequiresApi(SYNC_ANDROID)
    fun openPairing() {
        val start = pairUp ?: return
        if (pairingJob?.isActive == true) return
        pairingJob = viewModelScope.launch {
            // Already in a group: it was copied before Qashy was last closed.
            if (locker.database().sync().members().isNotEmpty()) {
                takeCopy()
                return@launch
            }
            val flow = start()
            pairing = flow
            launch {
                flow.state.first { it is PairState.Done }
                takeCopy()
            }
            flow.run()
        }
    }

    fun closePairing() {
        pairingJob?.cancel()
        pairing = null
    }

    private suspend fun takeCopy() {
        val database = locker.database()
        database.sync().shared().firstOrNull { it.name == SHARED_CURRENCY }?.let { currency = it.value }
        store.setBackgroundSync(true)
        copied = database.backup().counts().expenses
    }

    var lock by mutableStateOf(LockChoice.Standard)
    var biometricLock by mutableStateOf(false)
    var biometricUnlock by mutableStateOf(false)
    var lockedReminders by mutableStateOf(true)
    var lockedWidgets by mutableStateOf(false)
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

    var saving by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun finish(biometrics: Biometrics, promptTitle: String, dismiss: String) {
        if (saving) return
        saving = true
        failed = false
        viewModelScope.launch {
            try {
                apply(biometrics, promptTitle, dismiss)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                failed = true
                saving = false
            }
        }
    }

    private suspend fun apply(biometrics: Biometrics, promptTitle: String, dismiss: String) {
        if (lock == LockChoice.Password && !locker.passwordOn.value) {
            locker.setPassword(password.text)
            // Dismissing the prompt just leaves the shortcut off.
            if (biometricUnlock && biometrics.hasBiometrics) {
                biometrics.unlock(promptTitle, dismiss, locker.newShortcutCipher())?.let { locker.saveShortcut(it) }
            }
        }
        val backup = restored
        if (backup != null) {
            backups.restore(backup)
        } else if (hasBudget && copied == null) {
            val now = System.currentTimeMillis()
            locker.database().budgets().insert(
                Budget(UUID.randomUUID().toString(), toMinor(amount, currency), period.name.lowercase(), now, now),
            )
        }
        password.clearText()
        repeated.clearText()
        // An app restored or copied already has its expenses, so it just opens.
        if (backup == null && copied == null) onFinishing()
        store.finishSetup(
            currency,
            biometricLock = lock == LockChoice.Standard && biometricLock && biometrics.hasScreenLock,
            lockedReminders = lockedReminders,
            lockedWidgets = lockedWidgets,
        )
    }
}
