package com.qashyapp.qashy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.lock.Gate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(
    private val store: SettingsStore,
    private val gate: Gate,
    prepare: suspend () -> Unit,
    private val eraseAll: suspend () -> Unit,
) : ViewModel() {

    /** Null until the first read from disk. */
    val settings: StateFlow<Settings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val screens = Screens()

    init {
        viewModelScope.launch {
            prepare()
            gate.start(store.settings.first())
        }
    }

    /** Lets the app in after the lock screen. */
    fun enter() {
        viewModelScope.launch {
            // Opening the records may have finished a cut-off restore, which the screens must know first.
            val now = store.settings.first()
            settings.first { it?.setupDone == now.setupDone }
            gate.open()
        }
    }

    fun erase() {
        viewModelScope.launch {
            // First, so that nothing still on its way can write what it holds into a new database.
            screens.startAfresh()
            eraseAll()
            gate.open()
        }
    }

    /** Records whose settings were lost get new ones. */
    fun recover(currency: String, biometricLock: Boolean, recovered: () -> Unit) {
        viewModelScope.launch {
            store.recover(currency, biometricLock)
            recovered()
        }
    }

    fun setTheme(theme: ThemeMode) {
        viewModelScope.launch { store.setTheme(theme) }
    }

    fun setAccent(accent: Accent) {
        viewModelScope.launch { store.setAccent(accent) }
    }

    fun setLook(change: (Look) -> Look) {
        viewModelScope.launch { store.setLook(change) }
    }

    override fun onCleared() = screens.clear()
}
