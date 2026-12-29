package com.qashyapp.qashy.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** What a phone on the Wi-Fi says it is there for. */
enum class Purpose(val type: String) {
    /** Waiting for a phone of its group. */
    Sync("_qashy-sync._tcp"),

    /** On the screen for adding a device. */
    Pair("_qashy-pair._tcp"),
}

/** A phone found on the Wi-Fi. It only gives a [name] while pairing. */
data class Found(val id: String, val address: InetSocketAddress, val name: String)

private const val NAME = "name"
private const val KEPT_NAMES = 10
private const val TRIES = 3
private const val ANSWER_MILLIS = 5_000L
private const val AGAIN_MILLIS = 500L

/** Shared by every search: the limit on questions is the app's. */
private val resolving = Mutex()

/** This phone's announcement: [name] is what it goes by until this is closed. */
class Announced(val name: String, private val withdraw: () -> Unit) : AutoCloseable {
    override fun close() = withdraw()
}

/** Finding phones on the same Wi-Fi, and being found. Nothing goes beyond it. */
class Nearby(context: Context) {
    // Android can still report to a search that was stopped, so this must be one that never shuts.
    private val executor = context.mainExecutor
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    // An announcement can linger after it is withdrawn, and is no other phone.
    private val ownNames = CopyOnWriteArrayList<String>()

    /**
     * Says that this phone answers on [port], until closed. The name it goes by is made up for this
     * once, so that nothing on the network can follow it.
     */
    fun announce(purpose: Purpose, port: Int, name: String = ""): Announced {
        val own = "qashy-" + UUID.randomUUID().toString().take(8)
        val info = NsdServiceInfo().apply {
            serviceName = own
            serviceType = purpose.type
            this.port = port
            if (name.isNotEmpty()) setAttribute(NAME, name)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit

            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) = fail("announce", error)

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = fail("withdraw", error)
        }
        ownNames += own
        if (ownNames.size > KEPT_NAMES) ownNames.removeAt(0)
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        // Android has already forgotten one it could not announce, and objects to being told.
        return Announced(own) { runCatching { nsd.unregisterService(listener) } }
    }

    /** The other phones announcing [purpose], as they come and go. [own] is this one's name. */
    fun find(purpose: Purpose, own: String): Flow<List<Found>> = callbackFlow {
        // Both are touched only on the main thread, one callback at a time.
        val found = LinkedHashMap<String, Found>()
        val watches = HashMap<String, AutoCloseable>()
        var closed = false

        fun publish() {
            trySend(found.values.toList())
        }

        fun seen(info: NsdServiceInfo, id: String, addresses: List<InetAddress>) {
            val address = addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull() ?: return
            val name = Pairing.clean(info.attributes[NAME]?.decodeToString().orEmpty())
            found[id] = Found(id, InetSocketAddress(address, info.port), name)
            publish()
        }

        fun lost(id: String) {
            if (found.remove(id) != null) publish()
        }

        fun watch(service: NsdServiceInfo): AutoCloseable {
            val id = service.serviceName
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                follow(service, { seen(it, id, it.hostAddresses) }, { lost(id) })
            } else {
                lookUp(service) { seen(it, id, listOfNotNull(it.host)) }
            }
        }

        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                val id = service.serviceName
                if (!closed && id != own && id !in ownNames && id !in watches) watches[id] = watch(service)
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                watches.remove(service.serviceName)?.close()
                lost(service.serviceName)
            }

            override fun onDiscoveryStopped(type: String) = Unit

            override fun onStartDiscoveryFailed(type: String, error: Int) {
                close(IllegalStateException("Could not search: $error"))
            }

            override fun onStopDiscoveryFailed(type: String, error: Int) = fail("stop searching", error)
        }
        publish()
        nsd.discoverServices(purpose.type, NsdManager.PROTOCOL_DNS_SD, null as Network?, executor, discovery)
        awaitClose {
            runCatching { nsd.stopServiceDiscovery(discovery) }
            executor.execute {
                closed = true
                watches.values.forEach { it.close() }
                watches.clear()
            }
        }
    }

    /** Keeps saying where [service] is, until closed. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun follow(service: NsdServiceInfo, seen: (NsdServiceInfo) -> Unit, lost: () -> Unit): AutoCloseable {
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(error: Int) = fail("resolve", error)

            override fun onServiceUpdated(info: NsdServiceInfo) = seen(info)

            override fun onServiceLost() = lost()

            override fun onServiceInfoCallbackUnregistered() = Unit
        }
        nsd.registerServiceInfoCallback(service, executor, callback)
        return AutoCloseable { runCatching { nsd.unregisterServiceInfoCallback(callback) } }
    }

    /**
     * Android 13 can only be asked once where [service] is, and refuses a second question while
     * one is open. So they take turns, and one that gets no answer is asked again.
     */
    private fun CoroutineScope.lookUp(service: NsdServiceInfo, seen: (NsdServiceInfo) -> Unit): AutoCloseable {
        val asking = launch(Dispatchers.Main) {
            repeat(TRIES) {
                val info = resolving.withLock { withTimeoutOrNull(ANSWER_MILLIS) { resolve(service) } }
                if (info != null) {
                    seen(info)
                    return@launch
                }
                delay(AGAIN_MILLIS)
            }
        }
        return AutoCloseable { asking.cancel() }
    }

    private suspend fun resolve(service: NsdServiceInfo): NsdServiceInfo? = suspendCancellableCoroutine { answer ->
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) = answer.resume(null)

            override fun onServiceResolved(info: NsdServiceInfo) = answer.resume(info)
        }
        @Suppress("DEPRECATION")
        nsd.resolveService(service, executor, listener)
    }

    /** A signal each time the phone moves from one Wi-Fi to another. */
    fun moves(): Flow<Unit> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var last: Network? = null

            override fun onAvailable(network: Network) {
                if (last != null && last != network) trySend(Unit)
                last = network
            }
        }
        val wifi = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        connectivity.registerNetworkCallback(wifi, callback)
        awaitClose { connectivity.unregisterNetworkCallback(callback) }
    }

    private fun fail(what: String, error: Int) {
        Log.w("Qashy", "Could not $what on the network: $error")
    }
}
