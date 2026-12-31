package com.qashyapp.qashy.sync

import com.qashyapp.qashy.db.Member
import java.net.ServerSocket
import java.security.PublicKey
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The cancel/commit rules of one pairing attempt, apart from its socket and state. */
internal class PairingGate {
    private var finishing = false
    private var cancelled = false

    /** False once the handover is past cancellation. */
    @Synchronized
    fun cancel(): Boolean {
        if (finishing) return false
        cancelled = true
        return true
    }

    /** False once a cancel has won. */
    @Synchronized
    fun commit(): Boolean {
        if (cancelled) return false
        finishing = true
        return true
    }

    @Synchronized
    fun finish() {
        finishing = false
    }

    @Synchronized
    fun isFinishing(): Boolean = finishing

    @Synchronized
    fun isCancelled(): Boolean = cancelled
}

/** Where pairing has got to, for the sheet that shows it. */
sealed interface PairState {
    data class Searching(val found: List<Found> = emptyList()) : PairState

    /** [weaker]: this phone's records are behind a password, and the other's would not be. */
    data class Comparing(val name: String, val code: String, val weaker: Boolean, val matched: Boolean) : PairState

    data class Choosing(val name: String, val mine: Standing, val theirs: Standing) : PairState

    /** This phone takes the other's records, once its owner says so. [group] is who already syncs. */
    data class Joining(val name: String, val group: List<String>) : PairState

    /** This phone gives its records, once the other's owner has said so. */
    data class Waiting(val name: String) : PairState

    /** [finishing]: past cancellation (joiner replaced its records, or giver sent its last frame). */
    data class Copying(val name: String, val finishing: Boolean = false) : PairState

    data class Done(val name: String, val formed: Boolean, val took: Boolean) : PairState

    data class Failed(val name: String, val problem: PairProblem) : PairState
}

enum class PairProblem { Lost, Unconfirmed, Together, Apart, Empty, Network }

/**
 * Adding a phone, from looking for it to having the same records. Both phones run this: whichever
 * taps the other calls it, and each owner compares the digits before anything of theirs is told.
 *
 * [fresh] is a phone still in first setup.
 */
class PairingFlow(
    private val store: SyncStore,
    private val nearby: Nearby,
    private val channel: SecureChannel,
    private val me: suspend () -> Member,
    private val ownKey: () -> PublicKey,
    private val settings: suspend () -> Map<String, String>,
    private val fresh: Boolean,
) {
    private sealed interface Action {
        data class Pick(val found: Found) : Action
        data object Match : Action
        data class Keep(val mine: Boolean) : Action
        data object Join : Action
        data object Again : Action
    }

    private val actions = Channel<Action>(Channel.UNLIMITED)
    private val _state = MutableStateFlow<PairState>(PairState.Searching())
    val state: StateFlow<PairState> = _state.asStateFlow()
    private val stateLock = Any()
    private val gate = PairingGate()
    @Volatile private var active: SSLSocket? = null

    fun pick(found: Found) = send(Action.Pick(found))

    fun match() = send(Action.Match)

    fun keep(mine: Boolean) = send(Action.Keep(mine))

    fun join() = send(Action.Join)

    /** Back to looking, after something went wrong. */
    fun again() = send(Action.Again)

    private fun send(action: Action) {
        actions.trySend(action)
    }

    /**
     * Stops pairing and closes its connection, unless the handover is finishing: the joiner has
     * replaced its records, or the giver has sent its last frame. Returns false then, so it can finish.
     */
    fun cancel(): Boolean {
        var socket: SSLSocket? = null
        synchronized(stateLock) {
            if (!gate.cancel()) return false
            socket = active
        }
        socket?.abort()
        return true
    }

    /** Runs until cancelled, which also ends whatever connection is open. */
    suspend fun run(): Unit = withContext(Dispatchers.IO) {
        while (isActive) {
            if (synchronized(stateLock) { gate.isCancelled() }) return@withContext
            // Whatever was tapped last time counts for nothing now.
            while (actions.tryReceive().isSuccess) Unit
            var name = ""
            try {
                val (socket, calling) = find { name = it }
                if (!attach(socket)) {
                    socket.closeNow()
                    throw CancellationException("Pairing cancelled")
                }
                holding(socket) { meet(socket, calling) { name = it } }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Unconfirmed) {
                // Past cancellation, so there is no cancel to look for.
                fail(name, PairProblem.Unconfirmed)
            } catch (error: NearbyFailure) {
                if (synchronized(stateLock) { gate.isCancelled() }) throw CancellationException("Pairing cancelled")
                fail(name, PairProblem.Network)
            } catch (error: Exception) {
                if (synchronized(stateLock) { gate.isCancelled() }) throw CancellationException("Pairing cancelled")
                fail(name, PairProblem.Lost)
            } finally {
                detach()
            }
            if (synchronized(stateLock) { gate.isCancelled() }) return@withContext
            await<Action.Again>()
        }
    }

    private fun attach(socket: SSLSocket): Boolean = synchronized(stateLock) {
        if (gate.isCancelled()) return false
        active = socket
        true
    }

    private fun detach() = synchronized(stateLock) {
        active = null
        gate.finish()
    }

    /** Locks in the handover; from here a cancel request is refused. */
    private fun commit(name: String): Boolean = synchronized(stateLock) {
        if (!gate.commit()) return false
        _state.value = PairState.Copying(name, finishing = true)
        true
    }

    private fun finish(state: PairState) = synchronized(stateLock) {
        gate.finish()
        _state.value = state
    }

    private fun fail(name: String, problem: PairProblem) = synchronized(stateLock) {
        gate.finish()
        _state.value = PairState.Failed(name, problem)
    }

    private fun uncommit(name: String) = synchronized(stateLock) {
        gate.finish()
        val now = _state.value
        if (now is PairState.Copying && now.finishing) _state.value = now.copy(finishing = false)
    }

    private suspend fun holding(socket: SSLSocket, block: suspend () -> Unit) = coroutineScope {
        val closer = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } catch (error: CancellationException) {
                if (!synchronized(stateLock) { gate.isFinishing() }) socket.closeNow()
                throw error
            }
        }
        try {
            block()
        } finally {
            closer.cancel()
            socket.closeNow()
        }
    }

    /** Looks for phones that are adding a device, and can be found by them, until one is met. */
    private suspend fun find(named: (String) -> Unit): Pair<SSLSocket, Boolean> = coroutineScope {
        _state.value = PairState.Searching()
        val server = ServerSocket(0)
        val arrived = Channel<SSLSocket>()
        // Closing it is what ends the wait for a caller.
        launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                server.close()
            }
        }
        launch {
            server.callers { plain ->
                // Who it is shows only when the owner has compared the digits.
                val socket = runCatching { channel.answer(plain) { true } }.getOrNull() ?: return@callers
                var taken = false
                try {
                    arrived.send(socket)
                    taken = true
                } finally {
                    // Somebody else was met first. Closing tells a phone that called us as we called it.
                    if (!taken) socket.close()
                }
            }
        }
        val announceFailed = Channel<Unit>(1)
        val announced = nearby.announce(
            Purpose.Pair,
            server.localPort,
            me().name,
            failed = { announceFailed.trySend(Unit) },
        )
        try {
            launch {
                nearby.find(Purpose.Pair, announced.name)
                    .collect { _state.value = PairState.Searching(it) }
            }
            var met: Pair<SSLSocket, Boolean>? = null
            while (met == null) {
                met = select {
                    announceFailed.onReceive { throw NearbyFailure("announce") }
                    arrived.onReceive { it to false }
                    actions.onReceive { action ->
                        (action as? Action.Pick)?.let {
                            named(it.found.name)
                            channel.connect(it.found.address) { true } to true
                        }
                    }
                }
            }
            met
        } finally {
            announced.close()
            coroutineContext.cancelChildren()
        }
    }

    private suspend fun meet(socket: SSLSocket, calling: Boolean, named: (String) -> Unit) {
        // Everyday sync gives up much sooner, so this is set only here.
        socket.soTimeout = PAIRING_TIMEOUT_MILLIS
        val input = socket.inputStream
        val output = socket.outputStream
        val self = me()
        val otherKey = socket.peerKey

        fun <T> turns(send: () -> Unit, receive: () -> T): T =
            if (calling) {
                send()
                receive()
            } else {
                receive().also { send() }
            }

        val meeting = if (calling) {
            Pairing.call(input, output, self.name, ownKey(), otherKey, self.guarded)
        } else {
            Pairing.answer(input, output, self.name, ownKey(), otherKey, self.guarded)
        }
        val name = meeting.name
        named(name)
        val comparing = PairState.Comparing(name, meeting.code, self.guarded && !meeting.guarded, matched = false)
        _state.value = comparing
        coroutineScope {
            val theirs = async { check(input.receive(GREETING).get("match") == true) }
            await<Action.Match>()
            _state.value = comparing.copy(matched = true)
            output.send(JSONObject().put("match", true))
            theirs.await()
        }

        val mine = store.standing(fresh)
        val theirs = turns({ output.send(mine.toJson()) }) { standing(input.receive(SHORT_MESSAGE)) }
        if (theirs.phone == mine.phone) {
            // One was filled from the other. Trying again works, now that this one goes by a new id.
            store.renew()
            error("A copy of this phone")
        }
        var role = role(mine, theirs, calling)
        val formed = forming(mine, theirs)
        if (role == Role.Choose) {
            _state.value = PairState.Choosing(name, mine, theirs)
            val kept = await<Action.Keep>().mine
            output.send(JSONObject().put("keep", if (kept) "caller" else "answerer"))
            role = if (kept) Role.Give else Role.Take
        } else if (role == Role.Wait) {
            val kept = input.receive(SHORT_MESSAGE).getString("keep")
            role = if (kept == "answerer") Role.Give else Role.Take
        }

        when (role) {
            Role.Give -> {
                _state.value = PairState.Waiting(name)
                check(input.receive(SHORT_MESSAGE).get("join") == true)
                _state.value = PairState.Copying(name)
                if (leftBehind(mine, theirs)) store.leave()
                val other = Member(theirs.phone, name, otherKey.encoded, meeting.guarded)
                try {
                    store.give(input, output, self, other, settings(), beforeLast = {
                        if (!commit(name)) throw CancellationException("Pairing cancelled")
                    })
                } catch (error: Throwable) {
                    uncommit(name)
                    throw error
                }
                finish(PairState.Done(name, formed, took = false))
            }

            Role.Take -> {
                if (!fresh) {
                    _state.value = PairState.Joining(name, theirs.members.map { it.name })
                    await<Action.Join>()
                }
                _state.value = PairState.Copying(name)
                output.send(JSONObject().put("join", true))
                var adopted = false
                try {
                    store.take(
                        input,
                        output,
                        theirs.phone,
                        beforeAdopt = {
                            if (!commit(name)) throw CancellationException("Pairing cancelled")
                        },
                        adopted = { adopted = true },
                    )
                } catch (error: Throwable) {
                    if (!adopted) {
                        uncommit(name)
                        throw error
                    }
                }
                finish(PairState.Done(name, formed, took = true))
            }

            Role.Together -> fail(name, PairProblem.Together)
            Role.Apart -> fail(name, PairProblem.Apart)
            Role.Empty -> fail(name, PairProblem.Empty)
            Role.Choose, Role.Wait -> error("Nobody chose")
        }
    }

    private suspend inline fun <reified T : Action> await(): T {
        while (true) {
            val action = actions.receive()
            if (action is T) return action
        }
    }
}
