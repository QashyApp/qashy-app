package com.qashyapp.qashy.sync

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.data.SHARED_HISTORY
import com.qashyapp.qashy.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Another phone of the group, as Settings lists it. */
data class Device(val id: String, val name: String, val syncedAt: Long?)

/** How the last tap on "Sync now" is going. */
enum class SyncNow { Idle, Busy, Done, Nobody }

private const val SHOWN_MILLIS = 4_000L

/** The sync group in Settings, and the sheet that adds to it. */
class SyncViewModel(
    private val hub: SyncHub,
    ledger: Ledger,
    private val settings: SettingsStore,
    opened: Flow<Boolean>,
) : ViewModel() {
    /** The group without this phone. Empty without a group. */
    val devices: Flow<List<Device>> = ledger.devices

    var now by mutableStateOf(SyncNow.Idle)
        private set

    /** Set while the sheet for adding a device is up. */
    var pairing by mutableStateOf<PairingFlow?>(null)
        private set
    private var job: Job? = null

    init {
        // A password closes the records on locking, and pairing can't go on without them.
        viewModelScope.launch { opened.collect { if (!it) closePairing() } }
    }

    /** Android has just let Qashy see the Wi-Fi: a search that was refused starts over. */
    fun permitted() = hub.restart()

    fun openPairing() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val flow = try {
                hub.pairing(fresh = false, ::shared)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@launch
            }
            pairing = flow
            launch {
                // Unconfirmed still leaves the other phone in the group.
                flow.state.first {
                    it is PairState.Done || (it is PairState.Failed && it.problem == PairProblem.Unconfirmed)
                }
                settings.setBackgroundSync(true)
            }
            flow.run()
        }
    }

    fun closePairing() {
        val flow = pairing
        // Once the handover is past cancellation, let it finish. If a lock left it on a closed
        // database and it ends Failed, close it so Try again can't stay stuck there.
        if (flow != null && !flow.cancel()) {
            viewModelScope.launch {
                val ended = flow.state.first { it is PairState.Failed || it is PairState.Done }
                if (ended is PairState.Failed) closePairing()
            }
            return
        }
        job?.cancel()
        pairing = null
    }

    private suspend fun shared(): Map<String, String> {
        val here = settings.settings.first()
        return mapOf(SHARED_CURRENCY to here.currency, SHARED_HISTORY to here.preserveHistory.toString())
    }

    fun syncNow() {
        if (now == SyncNow.Busy) return
        now = SyncNow.Busy
        viewModelScope.launch {
            now = if (hub.now()) SyncNow.Done else SyncNow.Nobody
            delay(SHOWN_MILLIS)
            now = SyncNow.Idle
        }
    }

    fun setBackground(on: Boolean) {
        viewModelScope.launch {
            settings.setBackgroundSync(on)
            if (!on) settings.setInstantSync(false)
        }
    }

    fun setInstant(on: Boolean) {
        viewModelScope.launch {
            settings.setInstantSync(on)
            if (!on) return@launch
            settings.setBackgroundSync(true)
            // The service reads the setting, so it starts only once that is saved.
            hub.stayReady()
        }
    }

    fun rename(phone: String, name: String) {
        viewModelScope.launch { hub.rename(phone, name) }
    }

    fun remove(phone: String) {
        viewModelScope.launch { hub.remove(phone) }
    }
}
