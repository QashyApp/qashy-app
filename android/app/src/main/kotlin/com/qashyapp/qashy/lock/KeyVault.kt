package com.qashyapp.qashy.lock

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** How hard each guess at a password is made. Saved with the vault, so it can be raised later. */
data class HashCost(val memoryKib: Int = 64 * 1024, val passes: Int = 3, val lanes: Int = 4)

/** Turns a password into a 32-byte key, slowly on purpose. */
fun interface PasswordHasher {
    fun hash(password: ByteArray, salt: ByteArray, cost: HashCost): ByteArray
}

/** The database key, locked by a password. Safe to keep on disk and to back up. */
class Vault(val cost: HashCost, val salt: ByteArray, val iv: ByteArray, val wrappedKey: ByteArray) {

    fun toBytes(): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).apply {
            writeByte(VERSION)
            writeInt(cost.memoryKib)
            writeInt(cost.passes)
            writeInt(cost.lanes)
            listOf(salt, iv, wrappedKey).forEach {
                writeByte(it.size)
                write(it)
            }
        }
    }.toByteArray()

    companion object {
        private const val VERSION = 1

        /** Null if the bytes are not a vault this version can read. */
        fun fromBytes(bytes: ByteArray): Vault? = runCatching {
            DataInputStream(ByteArrayInputStream(bytes)).run {
                require(readByte().toInt() == VERSION)
                val cost = HashCost(readInt(), readInt(), readInt())
                // A damaged file must not ask for gigabytes of memory.
                require(cost.memoryKib in 8 * 1024..1024 * 1024 && cost.passes in 1..16 && cost.lanes in 1..16)
                fun field() = ByteArray(readUnsignedByte()).also { readFully(it) }
                Vault(cost, field(), field(), field()).also { require(read() == -1) }
            }
        }.getOrNull()
    }
}

/**
 * A random database key is made once. The password only unlocks that key, so changing the password
 * rewrites a few dozen bytes and never the data.
 */
class KeyVault(private val hasher: PasswordHasher, private val random: SecureRandom = SecureRandom()) {

    fun newDatabaseKey(): ByteArray = randomBytes(KEY_BYTES)

    fun lock(databaseKey: ByteArray, password: ByteArray, cost: HashCost = HashCost()): Vault {
        val salt = randomBytes(SALT_BYTES)
        val iv = randomBytes(IV_BYTES)
        return withPasswordKey(password, salt, cost) { key ->
            Vault(cost, salt, iv, cipher(Cipher.ENCRYPT_MODE, key, iv).doFinal(databaseKey))
        }
    }

    /** The database key, or null when the password is wrong. */
    fun unlock(vault: Vault, password: ByteArray): ByteArray? = withPasswordKey(password, vault.salt, vault.cost) { key ->
        try {
            cipher(Cipher.DECRYPT_MODE, key, vault.iv).doFinal(vault.wrappedKey)
        } catch (_: AEADBadTagException) {
            null
        }
    }

    private fun <T> withPasswordKey(password: ByteArray, salt: ByteArray, cost: HashCost, use: (ByteArray) -> T): T {
        val key = hasher.hash(password, salt, cost)
        return try {
            use(key)
        } finally {
            key.fill(0)
        }
    }

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        }

    private fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)

    private companion object {
        const val KEY_BYTES = 32
        const val SALT_BYTES = 16
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
