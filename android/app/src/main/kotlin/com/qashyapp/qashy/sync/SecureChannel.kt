package com.qashyapp.qashy.sync

import android.annotation.SuppressLint
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.PublicKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore

private const val TIMEOUT_MILLIS = 20_000
private const val CALLERS = 4

/** Less than for the rest: a phone that has just left the Wi-Fi must not hold up the others. */
private const val CONNECT_MILLIS = 5_000

private val deadlines = Executors.newSingleThreadScheduledExecutor { Thread(it).apply { isDaemon = true } }

/**
 * Hands each caller to [answer], a few at a time and turning the rest away: a stranger on the Wi-Fi
 * must not be able to tie the app up. Runs until the socket is closed, on a thread it may block.
 */
suspend fun ServerSocket.callers(answer: suspend (Socket) -> Unit): Unit = coroutineScope {
    val room = Semaphore(CALLERS)
    while (!isClosed) {
        val caller = runCatching { accept() }.getOrNull() ?: continue
        if (!room.tryAcquire()) {
            caller.close()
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
 * key is let in, and [exchange] limits how the two agree on the encryption.
 */
class SecureChannel(private val own: KeyManager, private val exchange: SSLParameters.() -> Unit) {
    /** Calls a phone that is listening. */
    fun connect(address: InetSocketAddress, trusted: (PublicKey) -> Boolean): SSLSocket {
        val plain = Socket()
        return closingOnFailure(plain) {
            plain.connect(address, CONNECT_MILLIS)
            secure(plain, calling = true, trusted)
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
        val context = SSLContext.getInstance("TLSv1.3")
        context.init(arrayOf(own), arrayOf(Pinned(trusted)), null)
        val socket = context.socketFactory
            .createSocket(plain, plain.inetAddress.hostAddress, plain.port, true) as SSLSocket
        socket.useClientMode = calling
        socket.sslParameters = socket.sslParameters.apply {
            protocols = arrayOf("TLSv1.3")
            if (!calling) needClientAuth = true
            exchange()
        }
        socket.startHandshake()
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

/** The public key the other side proved it holds. */
val SSLSocket.peerKey: PublicKey
    get() = session.peerCertificates[0].publicKey
