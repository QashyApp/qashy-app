package com.qashyapp.qashy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.lock.Gate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(private val store: SettingsStore, gate: Gate) : ViewModel() {

    /** Null until the first read from disk. */
    val settings: StateFlow<Settings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { gate.start(store.settings.first()) }
    }

    /** A database that opened although the settings say setup never happened keeps its data. */
    fun markSetupDone() {
        viewModelScope.launch { store.markSetupDone() }
    }

    fun setTheme(theme: ThemeMode) {
        viewModelScope.launch { store.setTheme(theme) }
    }

    fun setAccent(accent: Accent) {
        viewModelScope.launch { store.setAccent(accent) }
    }
}
