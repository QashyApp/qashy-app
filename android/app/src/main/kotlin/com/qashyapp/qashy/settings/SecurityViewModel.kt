package com.qashyapp.qashy.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.lock.LockDelay
import com.qashyapp.qashy.lock.Locker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** What went wrong with the last change, if anything. */
enum class SecurityProblem { WrongPassword, NoScreenLock, NoBiometrics, Failed }

/** Changes to how the app is locked. They run here so that turning the phone can't cut one off. */
class SecurityViewModel(private val locker: Locker, private val store: SettingsStore) : ViewModel() {

    val passwordOn = locker.passwordOn
    val shortcutOn = locker.shortcutOn

    var busy by mutableStateOf(false)
        private set

    var problem by mutableStateOf<SecurityProblem?>(null)

    /** With [fingerprint], it is asked for next, to unlock with from then on. */
    fun setPassword(password: CharSequence, fingerprint: Biometrics?, title: String, dismiss: String, done: () -> Unit) = run {
        locker.setPassword(password)
        // The password takes the place of the Standard lock.
        store.setBiometricLock(false)
        if (fingerprint != null) {
            // The password is set by now: a shortcut that is called off or can't be made is only left off.
            try {
                fingerprint.unlock(title, dismiss, locker.newShortcutCipher())?.let { locker.saveShortcut(it) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // The switch in Settings shows it off, and tries again.
            }
        }
        done()
    }

    fun removePassword(password: CharSequence, done: () -> Unit) = run {
        if (locker.removePassword(password)) done() else problem = SecurityProblem.WrongPassword
    }

    fun changePassword(old: CharSequence, new: CharSequence, done: () -> Unit) = run {
        if (locker.changePassword(old, new)) done() else problem = SecurityProblem.WrongPassword
    }

    fun setShortcut(on: Boolean, biometrics: Biometrics, title: String, dismiss: String) = run {
        when {
            !on -> locker.removeShortcut()
            !biometrics.hasBiometrics -> problem = SecurityProblem.NoBiometrics
            else -> {
                val ready = biometrics.unlock(title, dismiss, locker.newShortcutCipher())
                if (ready != null) locker.saveShortcut(ready)
            }
        }
    }

    /** Turning the lock off asks too, so whoever finds the app open can't quietly remove it. */
    fun setBiometricLock(on: Boolean, biometrics: Biometrics, title: String) = run {
        when {
            !biometrics.hasScreenLock ->
                if (on) problem = SecurityProblem.NoScreenLock else store.setBiometricLock(false)
            biometrics.confirm(title) -> store.setBiometricLock(on)
        }
    }

    fun setLockedReminders(on: Boolean) {
        viewModelScope.launch { store.setLockedReminders(on) }
    }

    fun setLockedWidgets(on: Boolean) {
        viewModelScope.launch { store.setLockedWidgets(on) }
    }

    fun setLockDelay(delay: LockDelay) {
        viewModelScope.launch { store.setLockDelay(delay) }
    }

    fun setHideRecents(on: Boolean) {
        viewModelScope.launch { store.setHideRecents(on) }
    }

    fun setBlockScreenshots(on: Boolean) {
        viewModelScope.launch { store.setBlockScreenshots(on) }
    }

    /** One change at a time. */
    private fun run(change: suspend () -> Unit) {
        if (busy) return
        busy = true
        problem = null
        viewModelScope.launch {
            try {
                change()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Nothing is half written: the database is only replaced once its new copy is whole.
                problem = SecurityProblem.Failed
            } finally {
                busy = false
            }
        }
    }
}
