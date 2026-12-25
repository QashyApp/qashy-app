package com.qashyapp.qashy.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

enum class ThemeMode { Light, Dark }

enum class Accent { Blue, Marigold, Jade, Orchid }

data class Settings(
    val setupDone: Boolean = false,
    val currency: String = "ILS",
    val theme: ThemeMode = ThemeMode.Dark,
    val accent: Accent = Accent.Blue,
)

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

private val SETUP_DONE = booleanPreferencesKey("setup_done")
private val CURRENCY = stringPreferencesKey("currency")
private val THEME = stringPreferencesKey("theme")
private val ACCENT = stringPreferencesKey("accent")

/** Settings live outside the database, so they can be read while it is still locked. */
class SettingsStore(context: Context) {
    private val store = context.settingsDataStore

    val settings: Flow<Settings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    suspend fun finishSetup(currency: String) {
        store.edit {
            it[CURRENCY] = currency
            it[SETUP_DONE] = true
        }
    }

    suspend fun setTheme(theme: ThemeMode) {
        store.edit { it[THEME] = theme.name }
    }

    suspend fun setAccent(accent: Accent) {
        store.edit { it[ACCENT] = accent.name }
    }

    private fun Preferences.toSettings(): Settings {
        val defaults = Settings()
        return Settings(
            setupDone = this[SETUP_DONE] ?: defaults.setupDone,
            currency = this[CURRENCY] ?: defaults.currency,
            theme = enumOr(this[THEME], defaults.theme),
            accent = enumOr(this[ACCENT], defaults.accent),
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}
