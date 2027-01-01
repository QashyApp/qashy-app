package com.qashyapp.qashy.setup

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.qashyapp.qashy.Drafts
import com.qashyapp.qashy.backup.Backup
import com.qashyapp.qashy.backup.BackupOpener
import com.qashyapp.qashy.backup.Backups
import com.qashyapp.qashy.backup.Documents
import com.qashyapp.qashy.backup.LockChoices
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.money.toMinor
import com.qashyapp.qashy.sync.PairState
import com.qashyapp.qashy.sync.PairingFlow
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LockChoice { Standard, Password }

/** The screens of first setup. [progress] is how far along the bar at the top is. */
enum class Step(val progress: Int) : NavKey {
    Welcome(0), Currency(1), Lock(2), Password(2), Budget(3), Look(4),

    /** "Choose yourself": every part of the look, under its own heading. */
    Custom(0), Done(0)
}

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
    /** Starts adding this phone to another's sync group. */
    private val pairUp: (suspend () -> PairingFlow)? = null,
    private val drafts: Drafts? = null,
    private val onFinishing: () -> Unit = {},
) : ViewModel() {
    /**
     * Where setup stands. It lives beside the answers, so that neither outlasts the other: were the
     * screen kept and the answers lost, setup could finish with a lock nobody chose.
     */
    val steps = mutableStateListOf(Step.Welcome)

    fun go(next: Step) {
        // A second tap while the screen is still sliding must not add the step twice.
        if (next != steps.last()) steps.add(next)
    }

    /** Not while setup is finishing, nor once the password is on, as another could no longer be chosen. */
    fun back() {
        if (steps.size > 1 && !saving && !locker.passwordOn.value) steps.removeLastOrNull()
    }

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

    fun openPairing() {
        val start = pairUp ?: return
        if (pairingJob?.isActive == true) return
        pairingJob = viewModelScope.launch {
            try {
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
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // A closed database leaves pairing closed until tried again.
            }
        }
    }

    init {
        // Cut off after copying from another phone: its records are here, so setup carries on from them.
        viewModelScope.launch {
            if (locker.passwordOn.value || !locker.hasRecords) return@launch
            try {
                if (locker.database().sync().members().isNotEmpty()) takeCopy()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Setup goes on from the start, and copying again picks the group up.
            }
        }
    }

    private fun restoreDraft() {
        // While a backup is waiting to be applied, resuming setup without it would be wrong.
        val source: () -> String? = { if (restored != null) null else stateJson() }
        val saved = drafts?.setup(source) ?: return
        val state = SetupState.read(saved) ?: return
        applyState(state.afterRestore(locker.passwordOn.value))
    }

    private fun stateJson(): String = SetupState(
        steps = steps.toList(),
        currency = currency,
        lock = lock,
        biometricLock = biometricLock,
        biometricUnlock = biometricUnlock,
        lockedReminders = lockedReminders,
        lockedWidgets = lockedWidgets,
        period = period,
        picked = picked,
        hasBudget = hasBudget,
        copied = copied,
    ).toJson().toString()

    private fun applyState(state: SetupState) {
        steps.clear()
        steps.addAll(state.steps)
        currency = state.currency
        lock = state.lock
        biometricLock = state.biometricLock
        biometricUnlock = state.biometricUnlock
        lockedReminders = state.lockedReminders
        lockedWidgets = state.lockedWidgets
        period = state.period
        picked = state.picked
        hasBudget = state.hasBudget
        state.copied?.let { copied = it }
        password.clearText()
        repeated.clearText()
    }

    fun closePairing() {
        val flow = pairing
        // Once the handover is past cancellation, let it finish.
        if (flow != null && !flow.cancel()) return
        pairingJob?.cancel()
        pairing = null
    }

    private suspend fun takeCopy() = withContext(NonCancellable) {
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
    /** The amount as picked, and the currency it was picked in: in another it means something else. */
    private var picked by mutableStateOf<Pair<String, Int>?>(null)
    var amount: Int
        get() = picked?.takeIf { it.first == currency }?.second ?: (period.start * scale)
        set(value) {
            picked = currency to value
        }

    /** The amounts setup offers for [period], large enough for the currency. */
    val presets: List<Int> get() = period.presets.map { it * scale }

    private val scale: Int
        get() = when (currency) {
            "JPY" -> 100
            "KRW" -> 1_000
            "IDR", "VND" -> 10_000
            else -> 1
        }

    var hasBudget by mutableStateOf(false)

    init {
        restoreDraft()
    }

    fun choosePeriod(value: BudgetPeriod) {
        if (value == period) return
        period = value
        picked = null
    }

    fun step(direction: Int) {
        val step = period.step * scale
        amount = (amount + direction * step).coerceIn(step, 999_999_999)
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
        if (lock == LockChoice.Password) {
            // On already when an earlier try got this far.
            if (!locker.passwordOn.value) locker.setPassword(password.text)
            // Dismissing the prompt just leaves the shortcut off.
            if (biometricUnlock && !locker.shortcutOn.value && biometrics.hasBiometrics) {
                try {
                    biometrics.unlock(promptTitle, dismiss, locker.newShortcutCipher())?.let { locker.saveShortcut(it) }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // A shortcut the phone can't make is left off, and can be tried again in Settings.
                }
            }
        }
        val backup = restored
        val lockChoices = LockChoices(
            biometricLock = lock == LockChoice.Standard && biometricLock && biometrics.hasScreenLock,
            lockedReminders = lockedReminders,
            lockedWidgets = lockedWidgets,
        )
        if (backup != null) {
            // The restore finishes setup itself, so that being cut off can't leave one without the other.
            backups.restore(backup, lockChoices)
        } else if (copied == null) {
            firstBudget()
        }
        password.clearText()
        repeated.clearText()
        // The opened backup is in the database now, and nothing of it stays here.
        restored = null
        opener.forget()
        // An app restored or copied already has its expenses, so it just opens.
        if (backup != null) {
            drafts?.forgetSetup()
            return
        }
        if (copied == null) onFinishing()
        store.finishSetup(
            currency,
            lockChoices.biometricLock,
            lockChoices.lockedReminders,
            lockChoices.lockedWidgets,
        )
        drafts?.forgetSetup()
    }

    /**
     * Puts the chosen budget in. Setup that was cut off and done again must not leave two, nor touch
     * budgets that came with records of their own.
     */
    internal suspend fun firstBudget() {
        val database = locker.database()
        val there = database.budgets().all()
        val counts = database.backup().counts()
        // With nothing else here, a budget can only be what an earlier try left.
        val untouched = counts.expenses == 0 && counts.subscriptions == 0 && database.sync().members().isEmpty()
        if (untouched) {
            there.forEach { database.budgets().delete(it.id) }
        } else if (there.isNotEmpty()) {
            return
        }
        if (!hasBudget) return
        val now = System.currentTimeMillis()
        database.budgets().insert(
            Budget(UUID.randomUUID().toString(), toMinor(amount, currency), period.name.lowercase(), now, now),
        )
    }
}
