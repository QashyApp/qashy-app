package com.qashyapp.qashy.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.qashyapp.qashy.backup.Restoring
import com.qashyapp.qashy.lock.LockDelay
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import org.json.JSONArray

/** [System] is light or dark as the phone is. */
enum class ThemeMode { Light, Dark, System }

/** [Wallpaper] is Material You: every color comes from the phone's wallpaper, as Android picks them. */
enum class Accent { Blue, Marigold, Jade, Orchid, Aqua, Lime, Tangerine, Rose, Sand, Wallpaper }

/** The tab Qashy opens on. */
enum class StartTab { Home, Budget, Subs }

/** How a budget is drawn. */
enum class BudgetLook { Ring, Tank, Days }

data class Settings(
    val setupDone: Boolean = false,
    val currency: String = "ILS",
    val theme: ThemeMode = ThemeMode.Dark,
    val accent: Accent = Accent.Blue,
    /** An accent picked by hand, as 0xRRGGBB, which stands in for [accent]. */
    val customAccent: Int? = null,
    /** A color picked to tint the app's surfaces with, as 0xRRGGBB. Null leaves them as they come. */
    val customBackground: Int? = null,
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
    /** The reminders that have gone out, by subscription, charge and day, so that none goes out twice. */
    val reminded: Set<String> = emptySet(),
    /** Kept by versions before 0.2.2, for all reminders of one day at once. */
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
    /** Set when a restore of the whole phone left its sync group behind, until it joins one again. */
    val pairAgain: Boolean = false,
    val look: Look = Look(),
    /** Whether this phone has been asked to choose its look, in setup or once after updating. */
    val lookOffered: Boolean = false,
    val startTab: StartTab = StartTab.Home,
    /** The looks kept under Appearance, oldest first. */
    val savedLooks: List<SavedLook> = emptyList(),
) {
    /** A widget nobody has dressed yet draws its budget as Home does. */
    fun widgetLook(id: Int): WidgetLook = widgetLooks[id] ?: WidgetLook(
        when (budgetLook) {
            BudgetLook.Ring -> WidgetChart.Ring
            BudgetLook.Tank -> WidgetChart.Tank
            BudgetLook.Days -> WidgetChart.Days
        },
    )
}

/** The app's colors as chosen: an accent or one picked by hand, and what its surfaces are tinted with. */
data class Paints(val accent: Accent, val customAccent: Int? = null, val customBackground: Int? = null)

val Settings.paints: Paints get() = Paints(accent, customAccent, customBackground)

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

private val SETUP_DONE = booleanPreferencesKey("setup_done")
private val CURRENCY = stringPreferencesKey("currency")
private val START_TAB = stringPreferencesKey("start_tab")
private val THEME = stringPreferencesKey("theme")
private val ACCENT = stringPreferencesKey("accent")
private val CUSTOM_ACCENT = intPreferencesKey("custom_accent")
private val CUSTOM_BACKGROUND = intPreferencesKey("custom_background")
private val GROUND = stringPreferencesKey("ground")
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
private val REMINDED = stringSetPreferencesKey("reminded")
private val PAIR_AGAIN = booleanPreferencesKey("pair_again")
private val CORNERS = stringPreferencesKey("corners")
private val SPACING = stringPreferencesKey("spacing")
private val BAR = stringPreferencesKey("bar")
private val PLUS = stringPreferencesKey("plus")
private val NAMES = booleanPreferencesKey("names")
private val EXPENSE_SWIPES = swipeKeys("expense")
private val BUDGET_SWIPES = swipeKeys("budget")
private val SUB_SWIPES = swipeKeys("sub")
private val HOME_ORDER = stringPreferencesKey("home_order")
private val HOME_HIDDEN = stringSetPreferencesKey("home_hidden")
private val STYLE = stringPreferencesKey("style")
private val CLARITY = stringPreferencesKey("clarity")
private val BEND = stringPreferencesKey("bend")
private val LETTERS = stringPreferencesKey("letters")
private val EDGES = stringPreferencesKey("edges")
private val LOOK_OFFERED = booleanPreferencesKey("look_offered")
private val SAVED_LOOKS = stringPreferencesKey("saved_looks")
private const val WIDGET_LOOK = "widget_look_"

private fun widgetLook(id: Int) = stringPreferencesKey("$WIDGET_LOOK$id")

private class SwipeKeys(val left: Preferences.Key<String>, val right: Preferences.Key<String>)

private fun swipeKeys(list: String) =
    SwipeKeys(stringPreferencesKey("${list}_swipe_left"), stringPreferencesKey("${list}_swipe_right"))

/** Settings live outside the database, so they can be read while it is still locked. */
class SettingsStore(context: Context) {
    private val store = context.settingsDataStore

    /** An empty file that says setup has finished here, should the settings themselves be lost. */
    private val marker = File(context.filesDir, "setup")

    /** A restore on its way into the settings, which show it already. */
    private val restoring = MutableStateFlow<Restoring?>(null)

    /** Bumped whenever a backup replaces the records and settings, so open drafts can be dropped. */
    private val restoreCount = MutableStateFlow(0)
    val restores: kotlinx.coroutines.flow.StateFlow<Int> = restoreCount

    private val sharing = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val read = store.data
        .map {
            unreadable = false
            it
        }
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            // The file may be busy for a moment. One that stays unreadable counts as lost, and is tried again.
            if (attempt == 3L) {
                unreadable = true
                emit(emptyPreferences())
            }
            delay(100L shl attempt.coerceAtMost(6).toInt())
            true
        }
        .map { it.toSettings() }

    val settings: Flow<Settings> = combine(read, restoring) { read, from -> if (from == null) read else read.with(from) }
        .shareIn(sharing, SharingStarted.Eagerly, 1)

    val wasSetUp: Boolean get() = marker.exists()

    /** True after the settings file stayed unreadable and empty preferences were shown. */
    @Volatile var unreadable: Boolean = false
        private set

    fun noteSetUp() {
        if (marker.exists()) return
        marker.parentFile?.mkdirs()
        marker.createNewFile()
    }

    fun forgetSetUp() {
        marker.delete()
    }

    suspend fun finishSetup(currency: String, biometricLock: Boolean, lockedReminders: Boolean, lockedWidgets: Boolean) {
        store.edit {
            it[CURRENCY] = currency
            it[BIOMETRIC_LOCK] = biometricLock
            it[LOCKED_REMINDERS] = lockedReminders
            it[LOCKED_WIDGETS] = lockedWidgets
            it[LOOK_OFFERED] = true
            it[SETUP_DONE] = true
        }
        noteSetUp()
    }

    /** New settings for records whose own were lost. Ones that turn out to be there are left alone. */
    suspend fun recover(currency: String, biometricLock: Boolean) {
        store.edit {
            if (it[SETUP_DONE] == true) return@edit
            it[CURRENCY] = currency
            it[BIOMETRIC_LOCK] = biometricLock
            // Off until chosen again: each keeps a copy outside the password.
            it[LOCKED_REMINDERS] = false
            it[LOCKED_WIDGETS] = false
            it[LOOK_OFFERED] = true
            it[SETUP_DONE] = true
        }
        noteSetUp()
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

    /**
     * The settings a backup brought, all at once. They show from the start, as the records they
     * belong to are in already, and keep showing if writing them fails.
     */
    suspend fun restore(from: Restoring) {
        restoring.value = from
        store.edit {
            val backup = from.settings
            it[CURRENCY] = backup.currency
            it[THEME] = backup.theme.name
            it[ACCENT] = backup.accent.name
            it.put(CUSTOM_ACCENT, backup.customAccent)
            it.put(CUSTOM_BACKGROUND, backup.customBackground)
            it[BUDGET_LOOK] = backup.budgetLook.name
            if (backup.homeBudget == null) it.remove(HOME_BUDGET) else it[HOME_BUDGET] = backup.homeBudget
            it[PRESERVE_HISTORY] = backup.preserveHistory
            backup.startTab?.let { tab -> it[START_TAB] = tab.name }
            it.put(backup.look.over(it.look()))
            backup.savedLooks?.let { looks -> it.put(looks) }
            from.lock?.let { lock ->
                it[BIOMETRIC_LOCK] = lock.biometricLock
                it[LOCKED_REMINDERS] = lock.lockedReminders
                it[LOCKED_WIDGETS] = lock.lockedWidgets
                // A backup brings its look, so setup doesn't ask for one.
                it[LOOK_OFFERED] = true
                it[SETUP_DONE] = true
            }
        }
        if (from.lock != null) noteSetUp()
        restoring.value = null
        restoreCount.value++
    }

    /** Back to a fresh install. [forgetSetUp] follows once the records are gone. */
    suspend fun clear() {
        restoring.value = null
        store.edit { it.clear() }
    }

    private fun Settings.with(from: Restoring) = copy(
        setupDone = setupDone || from.lock != null,
        lookOffered = lookOffered || from.lock != null,
        currency = from.settings.currency,
        theme = from.settings.theme,
        accent = from.settings.accent,
        customAccent = from.settings.customAccent,
        customBackground = from.settings.customBackground,
        budgetLook = from.settings.budgetLook,
        homeBudget = from.settings.homeBudget,
        preserveHistory = from.settings.preserveHistory,
        startTab = from.settings.startTab ?: startTab,
        biometricLock = from.lock?.biometricLock ?: biometricLock,
        lockedReminders = from.lock?.lockedReminders ?: lockedReminders,
        lockedWidgets = from.lock?.lockedWidgets ?: lockedWidgets,
        look = from.settings.look.over(look),
        savedLooks = from.settings.savedLooks ?: savedLooks,
    )

    suspend fun setTheme(theme: ThemeMode) {
        store.edit { it[THEME] = theme.name }
    }

    /** [custom] is a color picked by hand, or null for [accent] as it comes. */
    suspend fun setAccent(accent: Accent, custom: Int?) {
        store.edit {
            it[ACCENT] = accent.name
            it.put(CUSTOM_ACCENT, custom)
        }
    }

    suspend fun setBackground(custom: Int?) {
        store.edit { it.put(CUSTOM_BACKGROUND, custom) }
    }

    private fun MutablePreferences.put(key: Preferences.Key<Int>, color: Int?) {
        if (color == null) remove(key) else this[key] = color
    }

    suspend fun setBudgetLook(look: BudgetLook) {
        store.edit { it[BUDGET_LOOK] = look.name }
    }

    /** [change] is made to the look as it is when written, so that two quick choices both hold. */
    suspend fun setLook(change: (Look) -> Look) {
        store.edit { it.put(change(it.look())) }
    }

    /** Theme, accent, budget drawing and look put back as [from] had them, in one step. */
    suspend fun setAppearance(from: Settings) {
        store.edit {
            it[THEME] = from.theme.name
            it[ACCENT] = from.accent.name
            it.put(CUSTOM_ACCENT, from.customAccent)
            it.put(CUSTOM_BACKGROUND, from.customBackground)
            it[BUDGET_LOOK] = from.budgetLook.name
            it.put(from.look)
        }
    }

    /** Keeps what is on now as [name]. Null when a saved look has it already. */
    suspend fun saveLook(name: String): String? {
        var id: String? = null
        store.edit {
            val now = it.toSettings()
            if (now.savedLooks.any(now::wears)) return@edit
            id = UUID.randomUUID().toString().also { new -> it.put(now.savedLooks + now.dress(new, name)) }
        }
        return id
    }

    /** Puts [saved] on, in one step. */
    suspend fun wear(saved: SavedLook) {
        store.edit { it.putOn(saved) }
    }

    /** Puts on a look picked by chance, and hands back what was on and what is. */
    suspend fun mixLook(random: Random): Pair<SavedLook, SavedLook> {
        lateinit var mix: Pair<SavedLook, SavedLook>
        store.edit {
            val now = it.toSettings()
            mix = now.dress() to now.mixed(random).dress()
            it.putOn(mix.second)
        }
        return mix
    }

    private fun MutablePreferences.putOn(saved: SavedLook) {
        val dressed = toSettings().wearing(saved)
        this[THEME] = dressed.theme.name
        this[ACCENT] = dressed.accent.name
        put(CUSTOM_ACCENT, dressed.customAccent)
        put(CUSTOM_BACKGROUND, dressed.customBackground)
        this[BUDGET_LOOK] = dressed.budgetLook.name
        put(dressed.look)
    }

    suspend fun renameLook(id: String, name: String) {
        store.edit {
            it.put(it.toSettings().savedLooks.map { saved -> if (saved.id == id) saved.copy(name = name) else saved })
        }
    }

    /** Takes the look out, and says where it was. Null when it was gone already. */
    suspend fun deleteLook(id: String): Int? {
        var was: Int? = null
        store.edit {
            val looks = it.toSettings().savedLooks
            val index = looks.indexOfFirst { saved -> saved.id == id }
            if (index < 0) return@edit
            was = index
            it.put(looks.filterNot { saved -> saved.id == id })
        }
        return was
    }

    /** A deleted look back where it was, in place of the same one saved again since. */
    suspend fun putBackLook(saved: SavedLook, index: Int) {
        store.edit {
            val looks = it.toSettings().savedLooks
            if (looks.any { other -> other.id == saved.id }) return@edit
            val others = looks.filterNot { other -> other.copy(id = saved.id, name = saved.name) == saved }
            it.put(others.toMutableList().apply { add(index.coerceAtMost(size), saved) })
        }
    }

    /** The list as last read, as every change of any setting reads them all again. */
    @Volatile private var looksRead: Pair<String, List<SavedLook>>? = null

    /** A damaged list is an empty one, rather than a reason not to open. */
    private fun keptLooks(kept: String): List<SavedLook> {
        looksRead?.let { (of, looks) -> if (of == kept) return looks }
        return runCatching { readSavedLooks(JSONArray(kept)) }.getOrDefault(emptyList()).also { looksRead = kept to it }
    }

    private fun MutablePreferences.put(looks: List<SavedLook>) {
        this[SAVED_LOOKS] = looks.toJsonArray().toString()
    }

    suspend fun setLookOffered() {
        store.edit { it[LOOK_OFFERED] = true }
    }

    private fun MutablePreferences.put(look: Look) {
        this[CORNERS] = look.corners.name
        this[SPACING] = look.spacing.name
        this[BAR] = look.bar.name
        this[PLUS] = look.plus.name
        this[NAMES] = look.names
        put(EXPENSE_SWIPES, look.expenses)
        put(BUDGET_SWIPES, look.budgets)
        put(SUB_SWIPES, look.subs)
        this[HOME_ORDER] = look.home.order.joinToString(",") { it.name }
        this[HOME_HIDDEN] = look.home.hidden.mapTo(mutableSetOf()) { it.name }
        this[STYLE] = look.style.name
        this[CLARITY] = look.clarity.name
        this[BEND] = look.bend.name
        this[GROUND] = look.ground.name
        this[LETTERS] = look.letters.name
        this[EDGES] = look.edges.name
    }

    private fun MutablePreferences.put(keys: SwipeKeys, swipes: Swipes) {
        this[keys.left] = swipes.left.name
        this[keys.right] = swipes.right.name
    }

    private fun Preferences.swipes(keys: SwipeKeys, plain: Swipes) =
        Swipes(enumOr(this[keys.left], plain.left), enumOr(this[keys.right], plain.right))

    private fun Preferences.homeLayout(): HomeLayout {
        fun block(name: String) = HomeBlock.entries.firstOrNull { it.name == name }
        return HomeLayout.read(
            this[HOME_ORDER]?.split(',')?.mapNotNull(::block),
            this[HOME_HIDDEN]?.mapNotNullTo(mutableSetOf(), ::block),
        )
    }

    private fun Preferences.look(): Look {
        val plain = Look()
        return Look(
            enumOr(this[CORNERS], plain.corners),
            enumOr(this[SPACING], plain.spacing),
            enumOr(this[BAR], plain.bar),
            enumOr(this[PLUS], plain.plus),
            this[NAMES] ?: plain.names,
            swipes(EXPENSE_SWIPES, plain.expenses),
            swipes(BUDGET_SWIPES, plain.budgets),
            swipes(SUB_SWIPES, plain.subs),
            homeLayout(),
            enumOr(this[STYLE], plain.style),
            enumOr(this[CLARITY], plain.clarity),
            enumOr(this[BEND], plain.bend),
            enumOr(this[GROUND], plain.ground),
            enumOr(this[LETTERS], plain.letters),
            enumOr(this[EDGES], plain.edges),
        )
    }

    suspend fun setHomeBudget(id: String?) {
        store.edit { if (id == null) it.remove(HOME_BUDGET) else it[HOME_BUDGET] = id }
    }

    /** For a sync group's records, which are in the group's currency. */
    suspend fun setCurrency(currency: String) {
        store.edit { it[CURRENCY] = currency }
    }

    suspend fun setStartTab(tab: StartTab) {
        store.edit { it[START_TAB] = tab.name }
    }

    suspend fun setPreserveHistory(on: Boolean) {
        store.edit { it[PRESERVE_HISTORY] = on }
    }

    suspend fun setReminded(keys: Set<String>) {
        store.edit { it[REMINDED] = keys }
    }

    suspend fun setPairAgain(on: Boolean) {
        store.edit { it[PAIR_AGAIN] = on }
    }

    suspend fun setLockedReminders(on: Boolean) {
        store.edit { it[LOCKED_REMINDERS] = on }
    }

    suspend fun setLockedWidgets(on: Boolean) {
        store.edit { it[LOCKED_WIDGETS] = on }
    }

    suspend fun setWidgetLook(id: Int, look: WidgetLook) {
        store.edit { it[widgetLook(id)] = look.stored() }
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
            customAccent = this[CUSTOM_ACCENT],
            customBackground = this[CUSTOM_BACKGROUND],
            biometricLock = this[BIOMETRIC_LOCK] ?: defaults.biometricLock,
            lockDelay = enumOr(this[LOCK_DELAY], defaults.lockDelay),
            hideRecents = this[HIDE_RECENTS],
            blockScreenshots = this[BLOCK_SCREENSHOTS] ?: defaults.blockScreenshots,
            budgetLook = enumOr(this[BUDGET_LOOK], defaults.budgetLook),
            homeBudget = this[HOME_BUDGET],
            preserveHistory = this[PRESERVE_HISTORY] ?: defaults.preserveHistory,
            startTab = enumOr(this[START_TAB], defaults.startTab),
            reminded = this[REMINDED].orEmpty(),
            remindedDay = this[REMINDED_DAY],
            lockedReminders = this[LOCKED_REMINDERS] ?: defaults.lockedReminders,
            lockedWidgets = this[LOCKED_WIDGETS] ?: defaults.lockedWidgets,
            backgroundSync = this[BACKGROUND_SYNC] ?: defaults.backgroundSync,
            instantSync = this[INSTANT_SYNC] ?: defaults.instantSync,
            pairAgain = this[PAIR_AGAIN] ?: defaults.pairAgain,
            look = look(),
            lookOffered = this[LOOK_OFFERED] ?: defaults.lookOffered,
            savedLooks = this[SAVED_LOOKS]?.let(::keptLooks).orEmpty(),
            widgetLooks = asMap().entries.mapNotNull { (key, value) ->
                val id = key.name.removePrefix(WIDGET_LOOK).takeIf { it != key.name }?.toIntOrNull()
                val look = (value as? String)?.let(::readWidgetLook)
                if (id == null || look == null) null else id to look
            }.toMap(),
        )
    }
}
