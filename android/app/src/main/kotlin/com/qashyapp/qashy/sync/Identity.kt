package com.qashyapp.qashy.sync

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.KeyManager
import javax.security.auth.x500.X500Principal

private const val PROVIDER = "AndroidKeyStore"

/**
 * This phone's key for sync. It is made the first time it is needed and stays in the phone's
 * security hardware. Other phones know this one by the public half.
 */
class Identity(private val alias: String = "qashy-sync") {
    private val store by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }

    private companion object {
        val creating = Any()
    }

    /** Whether this phone has a key yet. Without one it was never in a group. */
    fun exists(): Boolean = store.containsAlias(alias)

    /** This phone's key, ready for a secure connection. It never leaves the hardware. */
    fun keyManager(): KeyManager = OwnKey(alias, keys().getKey(alias, null) as PrivateKey, certificate())

    fun publicKey(): PublicKey = certificate().publicKey

    private fun certificate() = keys().getCertificate(alias) as X509Certificate

    private fun keys(): KeyStore {
        synchronized(creating) {
            if (!exists()) make()
        }
        return store
    }

    /** After this, no phone that was paired recognises this one. */
    fun erase() = store.deleteEntry(alias)

    private fun make() {
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER).apply {
            initialize(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    // The secure connection hands over what it has hashed itself.
                    .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256)
                    .setCertificateSubject(X500Principal("CN=Qashy"))
                    .build(),
            )
        }.generateKeyPair()
    }
}
