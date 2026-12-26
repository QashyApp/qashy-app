package com.qashyapp.qashy.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import androidx.annotation.RequiresApi
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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

/** This phone's announcement: [name] is what it goes by until this is closed. */
class Announced(val name: String, private val withdraw: () -> Unit) : AutoCloseable {
    override fun close() = withdraw()
}

/** Finding phones on the same Wi-Fi, and being found. Nothing goes beyond it. */
@RequiresApi(SYNC_ANDROID)
class Nearby(context: Context) {
    // Android can still report to a search that was stopped, so this must be one that never shuts.
    private val executor = context.mainExecutor
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    // An announcement to add a device can linger after it is withdrawn, and is no other phone.
    private val pairingNames = CopyOnWriteArrayList<String>()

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
        if (purpose == Purpose.Pair) {
            pairingNames += own
            if (pairingNames.size > KEPT_NAMES) pairingNames.removeAt(0)
        }
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        // Android has already forgotten one it could not announce, and objects to being told.
        return Announced(own) { runCatching { nsd.unregisterService(listener) } }
    }

    /** The other phones announcing [purpose], as they come and go. [own] is this one's name. */
    fun find(purpose: Purpose, own: String): Flow<List<Found>> = callbackFlow {
        // Both are touched only on the executor, one callback at a time.
        val found = LinkedHashMap<String, Found>()
        val watches = HashMap<String, NsdManager.ServiceInfoCallback>()
        var closed = false

        fun unwatch(watch: NsdManager.ServiceInfoCallback) {
            runCatching { nsd.unregisterServiceInfoCallback(watch) }
        }

        fun publish() {
            trySend(found.values.toList())
        }

        fun watch(service: NsdServiceInfo): NsdManager.ServiceInfoCallback {
            val id = service.serviceName
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(error: Int) = fail("resolve", error)

                override fun onServiceUpdated(info: NsdServiceInfo) {
                    val addresses = info.hostAddresses
                    val address = addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull() ?: return
                    val name = info.attributes[NAME]?.decodeToString().orEmpty()
                    found[id] = Found(id, InetSocketAddress(address, info.port), name)
                    publish()
                }

                override fun onServiceLost() {
                    found.remove(id)
                    publish()
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            nsd.registerServiceInfoCallback(service, executor, callback)
            return callback
        }

        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                val id = service.serviceName
                if (!closed && id != own && id !in pairingNames && id !in watches) watches[id] = watch(service)
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                watches.remove(service.serviceName)?.let(::unwatch)
                if (found.remove(service.serviceName) != null) publish()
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
                watches.values.forEach(::unwatch)
                watches.clear()
            }
        }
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
