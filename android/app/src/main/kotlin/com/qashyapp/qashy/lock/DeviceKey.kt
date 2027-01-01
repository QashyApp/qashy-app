package com.qashyapp.qashy.lock

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * A key held by the phone's security hardware that works only right after a fingerprint or face
 * check. Adding a new fingerprint destroys it, so a new finger can't open old data.
 *
 * The ciphers returned here are handed to the phone's biometric prompt, which unlocks them.
 */
class DeviceKey(private val alias: String = "qashy-biometric") {

    private val store by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }

    /** Makes a new key, ready to lock something with. */
    fun encryptCipher(): Cipher {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                .setInvalidatedByBiometricEnrollment(true)
                .setUnlockedDeviceRequired(true)
                .build(),
        )
        return Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, generator.generateKey()) }
    }

    /** Null when there is no usable key any more, for example after a new fingerprint was added. */
    fun decryptCipher(iv: ByteArray): Cipher? {
        return try {
            val key = store.getKey(alias, null) as? SecretKey ?: return null
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        } catch (_: KeyPermanentlyInvalidatedException) {
            delete()
            null
        } catch (_: Exception) {
            null
        }
    }

    fun delete() {
        runCatching { store.deleteEntry(alias) }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
