package com.qashyapp.qashy.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.qashyapp.qashy.lock.LockDelay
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
    /** The Standard lock: the phone's fingerprint or PIN before the app is shown. */
    val biometricLock: Boolean = false,
    val lockDelay: LockDelay = LockDelay.OneMinute,
    /** Null until chosen: hidden whenever a lock is on. */
    val hideRecents: Boolean? = null,
    val blockScreenshots: Boolean = false,
)

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

private val SETUP_DONE = booleanPreferencesKey("setup_done")
private val CURRENCY = stringPreferencesKey("currency")
private val THEME = stringPreferencesKey("theme")
private val ACCENT = stringPreferencesKey("accent")
private val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
private val LOCK_DELAY = stringPreferencesKey("lock_delay")
private val HIDE_RECENTS = booleanPreferencesKey("hide_recents")
private val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")

/** Settings live outside the database, so they can be read while it is still locked. */
class SettingsStore(context: Context) {
    private val store = context.settingsDataStore

    val settings: Flow<Settings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    suspend fun finishSetup(currency: String, biometricLock: Boolean) {
        store.edit {
            it[CURRENCY] = currency
            it[BIOMETRIC_LOCK] = biometricLock
            it[SETUP_DONE] = true
        }
    }

    /** For a database that is there although the settings are not: setup must not run over it. */
    suspend fun markSetupDone() {
        store.edit { it[SETUP_DONE] = true }
    }

    suspend fun setBiometricLock(on: Boolean) {
        store.edit { it[BIOMETRIC_LOCK] = on }
    }

    suspend fun setLockDelay(delay: LockDelay) {
        store.edit { it[LOCK_DELAY] = delay.name }
    }

    suspend fun setHideRecents(on: Boolean) {
        store.edit { it[HIDE_RECENTS] = on }
    }

    suspend fun setBlockScreenshots(on: Boolean) {
        store.edit { it[BLOCK_SCREENSHOTS] = on }
    }

    /** Back to a fresh install. */
    suspend fun clear() {
        store.edit { it.clear() }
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
            biometricLock = this[BIOMETRIC_LOCK] ?: defaults.biometricLock,
            lockDelay = enumOr(this[LOCK_DELAY], defaults.lockDelay),
            hideRecents = this[HIDE_RECENTS],
            blockScreenshots = this[BLOCK_SCREENSHOTS] ?: defaults.blockScreenshots,
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}
