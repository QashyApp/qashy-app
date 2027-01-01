package com.qashyapp.qashy.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val PROVIDER = "AndroidKeyStore"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val IV_BYTES = 12

/**
 * A small file kept outside the database, for what must be readable while a password keeps that
 * closed. It is encrypted with a key that stays in the phone's security hardware, so a copy of the
 * file is useless, and it is left out of backups. Every write makes a new key, which leaves nothing
 * that could read what an earlier copy held.
 */
class SealedFile(context: Context, name: String, private val alias: String) {
    private val file = AtomicFile(File(context.noBackupFilesDir, name))
    private val keys by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }
    private val lock = Any()

    fun write(plain: ByteArray) = synchronized(lock) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, newKey()) }
        val sealed = cipher.doFinal(plain)
        file.write {
            it.write(cipher.iv)
            it.write(sealed)
        }
    }

    /** Null when there is no copy, or none that can still be read. */
    fun read(): ByteArray? = synchronized(lock) {
        runCatching {
            val bytes = file.readFully()
            val key = keys.getKey(alias, null) as SecretKey
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, IV_BYTES))
            cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        }.getOrNull()
    }

    fun erase() = synchronized(lock) {
        runCatching { file.delete() }
        runCatching { keys.deleteEntry(alias) }
    }

    /** Usable while the phone is locked, as a reminder or a widget may need it then. */
    private fun newKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
