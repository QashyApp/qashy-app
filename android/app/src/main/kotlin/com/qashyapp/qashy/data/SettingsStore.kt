package com.qashyapp.qashy.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.qashyapp.qashy.backup.BackupSettings
import com.qashyapp.qashy.lock.LockDelay
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

enum class ThemeMode { Light, Dark }

enum class Accent { Blue, Marigold, Jade, Orchid }

/** How a budget is drawn. */
enum class BudgetLook { Ring, Tank, Days }

/** How a budget widget is drawn: Home's looks, and two of its own. */
enum class WidgetLook { Ring, Number, Accent, Tank, Days }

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
    val budgetLook: BudgetLook = BudgetLook.Ring,
    /** The budget Home shows. Null, or one that is gone, leaves the choice to Home. */
    val homeBudget: String? = null,
    /** Whether a finished period keeps the amount it had. */
    val preserveHistory: Boolean = true,
    /** The last day a subscription reminder went out, so that none goes out twice. */
    val remindedDay: Long? = null,
    /** Under a password lock: whether a copy outside it lets reminders go on. */
    val lockedReminders: Boolean = true,
    /** Under a password lock: whether a copy outside it lets widgets show while locked. */
    val lockedWidgets: Boolean = false,
    /** The look picked for each budget widget, by its id. One without follows Home's. */
    val widgetLooks: Map<Int, WidgetLook> = emptyMap(),
    /** Whether this phone checks for its group now and then with Qashy closed. */
    val backgroundSync: Boolean = false,
    /** Whether this phone stays ready to sync, under a notification that says so. */
    val instantSync: Boolean = false,
) {
    fun widgetLook(id: Int): WidgetLook = widgetLooks[id] ?: when (budgetLook) {
        BudgetLook.Ring -> WidgetLook.Ring
        BudgetLook.Tank -> WidgetLook.Tank
        BudgetLook.Days -> WidgetLook.Days
    }
}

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
private val BUDGET_LOOK = stringPreferencesKey("budget_look")
private val HOME_BUDGET = stringPreferencesKey("home_budget")
private val PRESERVE_HISTORY = booleanPreferencesKey("preserve_history")
private val REMINDED_DAY = longPreferencesKey("reminded_day")
private val LOCKED_REMINDERS = booleanPreferencesKey("locked_reminders")
private val LOCKED_WIDGETS = booleanPreferencesKey("locked_widgets")
private val BACKGROUND_SYNC = booleanPreferencesKey("background_sync")
private val INSTANT_SYNC = booleanPreferencesKey("instant_sync")
private const val WIDGET_LOOK = "widget_look_"

private fun widgetLook(id: Int) = stringPreferencesKey("$WIDGET_LOOK$id")

/** Settings live outside the database, so they can be read while it is still locked. */
class SettingsStore(context: Context) {
    private val store = context.settingsDataStore

    val settings: Flow<Settings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    suspend fun finishSetup(currency: String, biometricLock: Boolean, lockedReminders: Boolean, lockedWidgets: Boolean) {
        store.edit {
            it[CURRENCY] = currency
            it[BIOMETRIC_LOCK] = biometricLock
            it[LOCKED_REMINDERS] = lockedReminders
            it[LOCKED_WIDGETS] = lockedWidgets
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

    suspend fun setBackgroundSync(on: Boolean) {
        store.edit { it[BACKGROUND_SYNC] = on }
    }

    suspend fun setInstantSync(on: Boolean) {
        store.edit { it[INSTANT_SYNC] = on }
    }

    /** The settings a backup brought, all at once. */
    suspend fun restore(backup: BackupSettings) {
        store.edit {
            it[CURRENCY] = backup.currency
            it[THEME] = backup.theme.name
            it[ACCENT] = backup.accent.name
            it[BUDGET_LOOK] = backup.budgetLook.name
            if (backup.homeBudget == null) it.remove(HOME_BUDGET) else it[HOME_BUDGET] = backup.homeBudget
            it[PRESERVE_HISTORY] = backup.preserveHistory
        }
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

    suspend fun setBudgetLook(look: BudgetLook) {
        store.edit { it[BUDGET_LOOK] = look.name }
    }

    suspend fun setHomeBudget(id: String?) {
        store.edit { if (id == null) it.remove(HOME_BUDGET) else it[HOME_BUDGET] = id }
    }

    /** For a sync group's records, which are in the group's currency. */
    suspend fun setCurrency(currency: String) {
        store.edit { it[CURRENCY] = currency }
    }

    suspend fun setPreserveHistory(on: Boolean) {
        store.edit { it[PRESERVE_HISTORY] = on }
    }

    suspend fun setRemindedDay(day: Long) {
        store.edit { it[REMINDED_DAY] = day }
    }

    suspend fun setLockedReminders(on: Boolean) {
        store.edit { it[LOCKED_REMINDERS] = on }
    }

    suspend fun setLockedWidgets(on: Boolean) {
        store.edit { it[LOCKED_WIDGETS] = on }
    }

    suspend fun setWidgetLook(id: Int, look: WidgetLook) {
        store.edit { it[widgetLook(id)] = look.name }
    }

    /** For widgets that have been taken off the home screen. */
    suspend fun forgetWidgetLooks(ids: IntArray) {
        store.edit { preferences -> ids.forEach { preferences.remove(widgetLook(it)) } }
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
            budgetLook = enumOr(this[BUDGET_LOOK], defaults.budgetLook),
            homeBudget = this[HOME_BUDGET],
            preserveHistory = this[PRESERVE_HISTORY] ?: defaults.preserveHistory,
            remindedDay = this[REMINDED_DAY],
            lockedReminders = this[LOCKED_REMINDERS] ?: defaults.lockedReminders,
            lockedWidgets = this[LOCKED_WIDGETS] ?: defaults.lockedWidgets,
            backgroundSync = this[BACKGROUND_SYNC] ?: defaults.backgroundSync,
            instantSync = this[INSTANT_SYNC] ?: defaults.instantSync,
            widgetLooks = asMap().entries.mapNotNull { (key, value) ->
                val id = key.name.removePrefix(WIDGET_LOOK).takeIf { it != key.name }?.toIntOrNull()
                val look = WidgetLook.entries.firstOrNull { it.name == value }
                if (id == null || look == null) null else id to look
            }.toMap(),
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}
