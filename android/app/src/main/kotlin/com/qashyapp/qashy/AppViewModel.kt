package com.qashyapp.qashy

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.data.StartTab
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.data.readTrial
import com.qashyapp.qashy.data.trialJson
import com.qashyapp.qashy.lock.Gate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AppViewModel(
    private val store: SettingsStore,
    private val gate: Gate,
    prepare: suspend () -> Unit,
    private val eraseAll: suspend () -> Unit,
) : ViewModel() {

    private val kept: StateFlow<Settings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** A look being tried in setup, or in the offer of one: shown at once, written only if kept. */
    private val trying = MutableStateFlow<Settings?>(null)

    /** Null until the first read from disk. What is being tried shows in place of what is kept. */
    val settings: StateFlow<Settings?> = combine(kept, trying) { kept, tried ->
        if (kept == null || tried == null) kept else kept.dressedAs(tried)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The look on this phone, whatever is being tried. */
    val keptLook: Look get() = kept.value?.look ?: Look()

    val screens = Screens()

    /** Half-typed sheets and setup answers, kept by the activity's saved instance state. */
    val drafts = Drafts()
    private var attached = false

    /** Takes the activity's saved instance state once, after Android rebuilt the process. */
    fun attach(state: Bundle?) {
        if (attached) return
        attached = true
        val values = if (state == null) emptyMap() else DRAFT_KEYS.mapNotNull { key ->
            state.getString(key)?.let { key to it }
        }.toMap()
        drafts.load(values)
        state?.getString(KEY_TRIAL)?.let { trying.value = readTrial(it) }
        state?.getString(KEY_BEFORE)?.let { beforeOwn = readTrial(it) }
    }

    /** What Android keeps for a rebuilt process. Never image bytes or passwords. */
    fun saveState(): Bundle = Bundle().apply {
        drafts.strings().forEach { (key, value) -> putString(key, value) }
        trying.value?.let { putString(KEY_TRIAL, it.trialJson()) }
        beforeOwn?.let { putString(KEY_BEFORE, it.trialJson()) }
    }

    init {
        viewModelScope.launch {
            store.restores.filter { it > 0 }.collect {
                drafts.clear()
                dropTried()
            }
        }
        viewModelScope.launch {
            prepare()
            val now = store.settings.first()
            if (now.setupDone) drafts.forgetSetup()
            // Whoever found Glass by themselves isn't offered it.
            if (now.setupDone && !now.lookOffered && now.look.style == Style.Glass) {
                store.setLookOffered()
                // Seen before the app opens, or the offer would show for a moment.
                settings.first { it?.lookOffered == true }
            }
            gate.start(now)
        }
    }

    /** Lets the app in after the lock screen. */
    fun enter() {
        val locks = gate.locks.value
        viewModelScope.launch {
            // Opening the records may have finished a cut-off restore, which the screens must know first.
            val now = store.settings.first()
            settings.first { it?.setupDone == now.setupDone }
            // Locked again in the meantime, it stays so.
            if (gate.locks.value == locks) gate.open()
        }
    }

    fun erase() {
        dropTried()
        drafts.clear()
        viewModelScope.launch {
            // First, so that nothing still on its way can write what it holds into a new database.
            screens.startAfresh()
            eraseAll()
            settings.first { it?.setupDone == false }
            gate.open()
        }
    }

    /** Records whose settings were lost get new ones. */
    fun recover(currency: String, biometricLock: Boolean, recovered: () -> Unit) {
        viewModelScope.launch {
            store.recover(currency, biometricLock)
            drafts.clear()
            dropTried()
            recovered()
        }
    }

    fun setTheme(theme: ThemeMode) {
        viewModelScope.launch { runCatchingWrite { store.setTheme(theme) } }
    }

    fun setAccent(accent: Accent, custom: Int?) {
        viewModelScope.launch { runCatchingWrite { store.setAccent(accent, custom) } }
    }

    fun setBackground(custom: Int?) {
        viewModelScope.launch { runCatchingWrite { store.setBackground(custom) } }
    }

    fun setStartTab(tab: StartTab) {
        viewModelScope.launch { runCatchingWrite { store.setStartTab(tab) } }
    }

    fun setLook(change: (Look) -> Look) {
        viewModelScope.launch { runCatchingWrite { store.setLook(change) } }
    }

    private suspend fun runCatchingWrite(write: suspend () -> Unit) {
        try {
            write()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // A setting that could not be written stays as it was.
        }
    }

    fun tryOn(change: Settings.() -> Settings) {
        val now = settings.value ?: return
        trying.value = now.change()
    }

    /** As things were on the way into "Choose yourself". Null anywhere else. */
    var beforeOwn by mutableStateOf<Settings?>(null)
        private set

    fun openOwn() {
        beforeOwn = settings.value
    }

    /** Leaving "Choose yourself" without saving puts everything back. */
    fun leaveOwn() {
        val from = beforeOwn ?: return
        beforeOwn = null
        trying.value = from
    }

    /** Writes what was tried. [offer] also notes that the look has been asked about. */
    fun keepLook(offer: Boolean = false) {
        // The offer stays on its page until the app takes its place.
        if (!offer) beforeOwn = null
        viewModelScope.launch {
            try {
                trying.value?.let { tried ->
                    store.setAppearance(tried)
                    // Shown until what is kept has caught up, so that the old look never flashes back.
                    withTimeoutOrNull(2_000) { kept.first { it?.dressedAs(tried) == it } }
                    trying.compareAndSet(tried, null)
                }
                if (offer) store.setLookOffered()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                trying.value = null
            }
        }
    }

    /** Forgets what was tried and not kept. */
    fun dropTried() {
        beforeOwn = null
        trying.value = null
    }

    private fun Settings.dressedAs(other: Settings) =
        copy(
            theme = other.theme,
            accent = other.accent,
            customAccent = other.customAccent,
            customBackground = other.customBackground,
            budgetLook = other.budgetLook,
            look = other.look,
        )

    override fun onCleared() = screens.clear()

    private companion object {
        const val KEY_TRIAL = "trial"
        const val KEY_BEFORE = "beforeOwn"
    }
}
