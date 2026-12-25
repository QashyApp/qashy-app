package com.qashyapp.qashy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.data.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(private val store: SettingsStore) : ViewModel() {

    /** Null until the first read from disk. */
    val settings: StateFlow<Settings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setTheme(theme: ThemeMode) {
        viewModelScope.launch { store.setTheme(theme) }
    }

    fun setAccent(accent: Accent) {
        viewModelScope.launch { store.setAccent(accent) }
    }
}
