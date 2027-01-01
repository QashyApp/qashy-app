package com.qashyapp.qashy.sync

import android.content.Context
import android.os.Build
import android.util.Log
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Member
import com.qashyapp.qashy.db.QashyDatabase
import com.qashyapp.qashy.lock.Locker
import java.net.ServerSocket
import java.net.Socket
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val LOOK = 4.seconds

/**
 * Syncing, for as long as something keeps it running: the app on screen, the instant switch, or a
 * check-in. It listens for the group's phones, looks for them, and sends them what changes. It can
 * do none of it while a password keeps the records shut.
 */
class SyncHub(
    private val context: Context,
    private val locker: Locker,
    private val ledger: Ledger,
    /** Shuts records whose lock time has run out, before anything is sent or taken in. */
    private val lockIfDue: suspend () -> Unit,
) {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, error ->
            Log.w("Qashy", "Sync stopped: ${error.javaClass.name}")
        },
    )
    private val identity = Identity()
    private val nearby by lazy { Nearby(context) }

    /** Made for each use: erasing deletes the key, and the next pairing makes a new one. */
    private fun channel() = SecureChannel(identity.keyManager(), postQuantum)

    /** One call at a time: two would only send the same things twice. */
    private val calls = Mutex()

    /** The group's phones seen on the Wi-Fi, and others like them. */
    private val found = MutableStateFlow(emptyList<Found>())

    private var holders = 0
    private var running: Job? = null
    private val restarts = MutableStateFlow(0)
    private var announceFailures = 0
    private var announceRetry: Job? = null

    /** Starts over whatever is running, as after being let onto the Wi-Fi. */
    fun restart() {
        restarts.value++
    }

    /** An announcement that failed is tried again after backing off, while the rest keeps looking. */
    private fun announceFailed() {
        announceFailures++
        announceRetry?.cancel()
        announceRetry = scope.launch {
            delay(retryMillis(announceFailures))
            announceRetry = null
            restart()
        }
    }

    /** Keeps sync going until cancelled. Several can ask: it runs once. */
    suspend fun keepRunning(): Nothing {
        holders++
        startServing()
        try {
            awaitCancellation()
        } finally {
            if (--holders == 0) running?.cancel()
        }
    }

    /** Starts [serve] when something wants sync and it is not already running. */
    private fun startServing() {
        if (holders > 0 && running?.isActive != true) running = scope.launch { serve() }
    }

    /** Calls every phone there is to be seen, and says whether any answered. */
    suspend fun now(): Boolean {
        val store = store(locker.opened.value ?: return false)
        // Sync may only just have been asked to run: give the search a moment.
        if (found.value.isEmpty()) withTimeoutOrNull(LOOK) { found.first { it.isNotEmpty() } }
        return found.value.map { call(store, it) }.any { it }
    }

    /** Instant sync, which lasts while the setting is on. */
    fun stayReady() = SyncService.set(context, true)

    suspend fun rename(phone: String, name: String) {
        val clean = Pairing.clean(name)
        if (clean.isEmpty()) return
        val database = locker.opened.value ?: return
        quietly { store(database).rename(phone, clean) }
    }

    /** Adding a device. [fresh] is a phone still in first setup. Needs the records open. */
    suspend fun pairing(fresh: Boolean, settings: suspend () -> Map<String, String>): PairingFlow {
        val store = store(locker.database())
        // A phone filled from another before either was in a group has that one's id.
        if (!identity.exists()) store.renew()
        val name = Pairing.clean(
            android.provider.Settings.Global.getString(context.contentResolver, android.provider.Settings.Global.DEVICE_NAME)
                ?: Build.MODEL,
        )
        return PairingFlow(
            store,
            nearby,
            channel(),
            me = { Member(store.phone(), name, identity.publicKey().encoded, locker.passwordOn.value) },
            ownKey = identity::publicKey,
            settings = settings,
            fresh = fresh,
        )
    }

    /** Takes a phone out of the group, and tells it so if it is in reach. */
    suspend fun remove(phone: String) {
        quietly {
            val store = store(locker.opened.value ?: return@quietly)
            val member = store.members().firstOrNull { it.id == phone } ?: return@quietly
            // Read now: a group left with one phone ends, and the search with it.
            val inReach = found.value
            store.remove(phone)
            calls.withLock {
                inReach.forEach { seen ->
                    quietly {
                        // Only the phone taken out answers to this key. The rest turn the call down.
                        val socket = channel().connectCancellable(seen.address) { it.encoded.contentEquals(member.key) }
                        closing(socket) { dismiss(socket.inputStream, socket.outputStream) }
                    }
                }
            }
        }
    }

    private fun store(database: QashyDatabase) = SyncStore(database, context.getString(R.string.category_other))

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun serve() {
        try {
            combine(locker.opened, restarts) { database, _ -> database }.collectLatest { database ->
                if (database == null) return@collectLatest
                database.sync().watchMemberCount().map { it > 0 }.distinctUntilChanged()
                    // Locking closes the database under the query.
                    .catch { if (locker.opened.value === database) throw it }
                    .collectLatest { grouped ->
                        // Without Android's leave there is no being found; [restart] comes once it is given.
                        if (grouped && nearby.allowed()) try {
                            run(database)
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            Log.w("Qashy", "Sync could not run", error)
                            if (locker.opened.value === database) {
                                delay(retryMillis(1))
                                restart()
                            }
                        }
                    }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("Qashy", "Sync stopped", error)
        } finally {
            // A holder is still waiting: try again rather than stay dead until every holder leaves.
            if (holders > 0) {
                delay(retryMillis(1))
                startServing()
            }
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun run(database: QashyDatabase) = coroutineScope {
        val store = store(database)
        // A password turned on or off reopens the database, which brings this round again.
        store.guard(locker.passwordOn.value)
        val server = withContext(Dispatchers.IO) { ServerSocket(0) }
        // Closing it is what ends the wait for a caller.
        launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                runCatching { server.close() }
            }
        }
        launch(Dispatchers.IO) { server.callers { answer(store, it) } }
        announceRetry?.cancel()
        announceRetry = null
        val announced = nearby.announce(
            Purpose.Sync,
            server.localPort,
            failed = { announceFailed() },
            registered = { announceFailures = 0 },
        )
        try {
            // A new Wi-Fi gets a new name, so that this phone can't be followed from one to the next.
            launch { nearby.moves().collect { restart() } }
            launch {
                nearby.find(Purpose.Sync, announced.name)
                    .retryWhen { cause, attempt ->
                        if (cause !is NearbyFailure) return@retryWhen false
                        Log.w("Qashy", "Could not search the network", cause)
                        found.value = emptyList()
                        delay(retryMillis(attempt.coerceAtMost(10).toInt() + 1))
                        true
                    }
                    .collect { found.value = it }
            }
            // Of two that find each other, one calls.
            launch {
                var known = emptySet<String>()
                found.collect { phones ->
                    phones.filter { it.id !in known && announced.name < it.id }
                        .forEach { phone ->
                            launch {
                                if (!call(store, phone)) {
                                    delay(retryMillis(1))
                                    if (found.value.any { it.id == phone.id }) call(store, phone)
                                }
                            }
                        }
                    known = phones.mapTo(HashSet()) { it.id }
                }
            }
            // A change here goes to every phone there is, a moment after the last one.
            database.sync().watchSeq().distinctUntilChanged().drop(1).debounce(1.seconds)
                .catch { if (locker.opened.value === database) throw it }
                .collect { found.value.forEach { call(store, it) } }
        } finally {
            announced.close()
            announceRetry?.cancel()
            announceRetry = null
            found.value = emptyList()
        }
    }

    private suspend fun answer(store: SyncStore, caller: Socket) = closing(caller) {
        quietly {
            lockIfDue()
            val members = store.members()
            val socket = channel().answer(caller) { key -> members.any { it.key.contentEquals(key.encoded) } }
            closing(socket) {
                val peer = members.first { it.key.contentEquals(socket.peerKey.encoded) }.id
                store.exchange(socket.inputStream, socket.outputStream, peer, calling = false)
            }
            // What another phone deleted is deleted here for good, too.
            ledger.clean(pictures = false)
        }
    }

    private suspend fun call(store: SyncStore, phone: Found): Boolean = calls.withLock {
        quietly {
            lockIfDue()
            val members = store.members()
            val socket = channel().connectCancellable(phone.address) { key -> members.any { it.key.contentEquals(key.encoded) } }
            closing(socket) {
                val peer = members.first { it.key.contentEquals(socket.peerKey.encoded) }.id
                store.exchange(socket.inputStream, socket.outputStream, peer, calling = true)
            }
            ledger.clean(pictures = false)
        }
    }

    /** A phone that can't be reached, or isn't who it should be, is passed over: nothing is taken in. */
    private suspend fun quietly(talk: suspend () -> Unit): Boolean =
        try {
            withContext(Dispatchers.IO) { talk() }
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.i("Qashy", "Did not sync with a phone", error)
            false
        }
}
