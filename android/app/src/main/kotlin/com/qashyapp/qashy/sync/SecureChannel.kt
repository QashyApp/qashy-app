package com.qashyapp.qashy.sync

import android.annotation.SuppressLint
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.PublicKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CoroutineStart
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext

private const val TIMEOUT_MILLIS = 20_000
private const val CALLERS = 4

/** How long one phone waits for the other while pairing: for its owner to act, or its copy to finish. */
internal const val PAIRING_TIMEOUT_MILLIS = 5 * 60_000

/**
 * The plain socket under each SSLSocket, so that it can be closed from another thread: closing the
 * SSLSocket itself can wait for a blocked write to let go of its lock.
 */
private val rawSockets = Collections.synchronizedMap(WeakHashMap<SSLSocket, Socket>())
private val rawStreams = Collections.synchronizedMap(WeakHashMap<OutputStream, Socket>())

/** Less than for the rest: a phone that has just left the Wi-Fi must not hold up the others. */
private const val CONNECT_MILLIS = 5_000

private val deadlines = Executors.newSingleThreadScheduledExecutor { Thread(it).apply { isDaemon = true } }

/**
 * Hands each caller to [answer], a few at a time and turning the rest away: a stranger on the Wi-Fi
 * must not be able to tie the app up. Runs until the socket is closed, on a thread it may block.
 */
suspend fun ServerSocket.callers(answer: suspend (Socket) -> Unit): Unit = coroutineScope {
    val room = Semaphore(CALLERS)
    var failures = 0
    while (!isClosed) {
        val caller = runCatching { accept() }.getOrNull()
        if (caller == null) {
            if (isClosed) break
            delay(retryMillis((++failures).coerceAtMost(6)))
            continue
        }
        failures = 0
        if (!room.tryAcquire()) {
            runCatching { caller.close() }
            continue
        }
        launch {
            try {
                answer(caller)
            } finally {
                room.release()
            }
        }
    }
}

/**
 * An encrypted connection between two of the owner's phones: TLS 1.3, where each side proves it
 * holds its own key. No certificate authority is involved. [trusted] alone decides which public
 * key is let in, and [encryption] says how the two may agree on it.
 */
class SecureChannel(private val own: KeyManager, private val encryption: Encryption) {
    /** Calls a phone that is listening. */
    fun connect(address: InetSocketAddress, trusted: (PublicKey) -> Boolean): SSLSocket {
        val plain = Socket()
        return closingOnFailure(plain) {
            plain.connect(address, CONNECT_MILLIS)
            secure(plain, calling = true, trusted)
        }
    }

    /** Like [connect], but a cancelled caller closes the socket under the blocking connect. */
    suspend fun connectCancellable(address: InetSocketAddress, trusted: (PublicKey) -> Boolean): SSLSocket {
        val plain = Socket()
        return withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { plain.close() } }
            try {
                val socket = closingOnFailure(plain) {
                    plain.connect(address, CONNECT_MILLIS)
                    secure(plain, calling = true, trusted)
                }
                cont.resume(socket) { socket.closeNow() }
            } catch (error: Throwable) {
                cont.resumeWithException(error)
            }
        }
        }
    }

    /** Answers a call that arrived on [plain]. */
    fun answer(plain: Socket, trusted: (PublicKey) -> Boolean): SSLSocket =
        closingOnFailure(plain) { secure(plain, calling = false, trusted) }

    private fun secure(plain: Socket, calling: Boolean, trusted: (PublicKey) -> Boolean): SSLSocket {
        // The limit on each read is not enough: a stranger could drag the handshake out byte by byte.
        val deadline = deadlines.schedule({ plain.close() }, TIMEOUT_MILLIS.toLong(), TimeUnit.MILLISECONDS)
        try {
            return handshake(plain, calling, trusted)
        } finally {
            deadline.cancel(false)
        }
    }

    private fun handshake(plain: Socket, calling: Boolean, trusted: (PublicKey) -> Boolean): SSLSocket {
        plain.soTimeout = TIMEOUT_MILLIS
        val context = encryption.context()
        context.init(arrayOf(own), arrayOf(Pinned(trusted)), null)
        val host = plain.inetAddress?.hostAddress ?: throw java.io.IOException("No address")
        val socket = context.socketFactory
            .createSocket(plain, host, plain.port, true) as SSLSocket
        socket.useClientMode = calling
        socket.sslParameters = socket.sslParameters.apply {
            protocols = arrayOf("TLSv1.3")
            if (!calling) needClientAuth = true
        }
        encryption.limit(socket)
        socket.startHandshake()
        rawSockets[socket] = plain
        rawStreams[socket.outputStream] = plain
        return socket
    }

    private inline fun <T> closingOnFailure(socket: Socket, block: () -> T): T =
        try {
            block()
        } catch (error: Throwable) {
            socket.close()
            throw error
        }

    /** The handshake has already proven the other side holds the key in the certificate. */
    @SuppressLint("CustomX509TrustManager")
    private class Pinned(private val trusted: (PublicKey) -> Boolean) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) = check(chain)

        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) = check(chain)

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

        private fun check(chain: Array<out X509Certificate>) {
            if (chain.isEmpty() || !trusted(chain[0].publicKey)) throw CertificateException("Not a paired phone")
        }
    }
}

/** Offers the one key this phone has, whatever is asked for. */
class OwnKey(private val alias: String, private val key: PrivateKey, private val certificate: X509Certificate) :
    X509KeyManager {
    override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(alias)

    override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = alias

    override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(alias)

    override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?) = alias

    override fun getCertificateChain(alias: String?) = arrayOf(certificate)

    override fun getPrivateKey(alias: String?) = key
}

/** Stops a write that has made no progress, waking whatever is blocked in it. */
internal fun abortWrite(stream: OutputStream) {
    val raw = rawStreams.remove(stream)
    if (raw != null) {
        runCatching { raw.close() }
    } else {
        runCatching { stream.close() }
    }
}

/** Wakes a socket blocked in a read or write without waiting for the TLS socket's own lock. */
internal fun Socket.abort() {
    if (this is SSLSocket) {
        val raw = rawSockets.remove(this)
        if (raw != null) {
            runCatching { raw.close() }
            return
        }
    }
    runCatching { close() }
}

/** Closes the socket and the plain socket under it, so that a blocked read or write lets go. */
internal fun Socket.closeNow() {
    abort()
    runCatching { close() }
}

/** Runs [block] on [socket], closing it as soon as the coroutine is cancelled or [block] ends. */
internal suspend fun <T> closing(socket: Socket, block: suspend () -> T): T = coroutineScope {
    val closer = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            socket.closeNow()
        }
    }
    try {
        block()
    } finally {
        closer.cancel()
        socket.closeNow()
    }
}

/** The public key the other side proved it holds. */
val SSLSocket.peerKey: PublicKey
    get() = session.peerCertificates[0].publicKey
