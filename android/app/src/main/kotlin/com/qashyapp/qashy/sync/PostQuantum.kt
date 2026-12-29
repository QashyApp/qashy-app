package com.qashyapp.qashy.sync

import android.os.Build
import androidx.annotation.RequiresApi
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import org.conscrypt.Conscrypt

/** Syncing needs this version of Android. */
const val SYNC_ANDROID = Build.VERSION_CODES.TIRAMISU

/** Which code runs a secure connection, and what it is limited to. As it stands: the phone's own. */
interface Encryption {
    fun context(): SSLContext = SSLContext.getInstance("TLSv1.3")

    /** Called once [socket] is otherwise set up, before the two sides say anything. */
    fun limit(socket: SSLSocket) {}
}

/**
 * The only way two phones may agree on their encryption: X25519 together with ML-KEM, so traffic
 * recorded today stays closed even to a future quantum computer. With nothing else offered, a
 * connection that can't do it fails instead of falling back.
 */
private val GROUPS = arrayOf("X25519MLKEM768")

/** Android's own encryption, which has had that exchange since Android 17. */
@RequiresApi(Build.VERSION_CODES.CINNAMON_BUN)
object OwnEncryption : Encryption {
    override fun limit(socket: SSLSocket) {
        socket.sslParameters = socket.sslParameters.apply { namedGroups = GROUPS }
    }
}

/** Conscrypt, the engine Android's own is built on, carried for the phones whose copy is older. */
object CarriedEncryption : Encryption {
    private val provider by lazy { Conscrypt.newProvider() }

    override fun context(): SSLContext = SSLContext.getInstance("TLSv1.3", provider)

    override fun limit(socket: SSLSocket) = Conscrypt.setNamedGroups(socket, GROUPS)
}

/** The post-quantum exchange, from the phone itself where it can. */
val postQuantum: Encryption
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) OwnEncryption else CarriedEncryption
