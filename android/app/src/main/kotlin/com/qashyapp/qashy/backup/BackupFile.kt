package com.qashyapp.qashy.backup

import com.qashyapp.qashy.lock.HashCost
import com.qashyapp.qashy.lock.PasswordHasher
import com.qashyapp.qashy.lock.withBytes
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The file a backup is saved as: the JSON as it is, or with a password the same JSON encrypted with
 * AES-256 under an Argon2id key. spec/backup-format.md describes both.
 */
class BackupFile(private val hasher: PasswordHasher, private val random: SecureRandom = SecureRandom()) {

    fun write(backup: Backup, password: CharSequence?, cost: HashCost = HashCost()): ByteArray {
        val plain = Plain().also { backup.writeJson(it) }
        if (password == null) return plain.toByteArray().also { plain.wipe() }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).apply {
                write(MAGIC)
                writeInt(cost.memoryKib)
                writeInt(cost.passes)
                writeInt(cost.lanes)
                write(salt)
                write(iv)
            }
        }.toByteArray()
        return try {
            // Encrypted straight into the file's own bytes, so there is never a second copy of them.
            header.copyOf(header.size + plain.size() + TAG_BITS / 8).also { file ->
                withKey(password, salt, cost) {
                    cipher(Cipher.ENCRYPT_MODE, it, iv, header).doFinal(plain.bytes, 0, plain.size(), file, header.size)
                }
            }
        } finally {
            plain.wipe()
        }
    }

    /**
     * Gives at the bytes written so far without copying them, and can blank them. It stops at what
     * a backup may be, rather than grow for one that could never be read back.
     */
    private class Plain : ByteArrayOutputStream() {
        val bytes: ByteArray get() = buf

        override fun write(more: ByteArray, from: Int, length: Int) {
            if (count + length > MOST_BACKUP_BYTES) throw BackupTooLarge()
            super.write(more, from, length)
        }

        fun wipe() = buf.fill(0)
    }

    fun isProtected(file: ByteArray): Boolean = file.size >= MAGIC.size && MAGIC.indices.all { file[it] == MAGIC[it] }

    /** Null when the password is wrong or missing. Throws [BadBackup] or [NewerBackup] otherwise. */
    fun read(file: ByteArray, password: CharSequence?): Backup? {
        if (!isProtected(file)) return backupFromJson(file.decodeToString())
        if (password == null) return null
        // Anything shorter than the header and a whole tag cannot be a file under any password.
        if (file.size < HEADER_BYTES + TAG_BITS / 8) throw BadBackup()
        val data = DataInputStream(ByteArrayInputStream(file, MAGIC.size, HEADER_BYTES - MAGIC.size))
        val cost = HashCost(data.readInt(), data.readInt(), data.readInt())
        // A made-up file must not ask for more memory than a phone has.
        if (cost.memoryKib !in 8 * 1024..MAX_MEMORY_KIB || cost.passes !in 1..16 || cost.lanes !in 1..16) throw BadBackup()
        val salt = ByteArray(SALT_BYTES).also(data::readFully)
        val iv = ByteArray(IV_BYTES).also(data::readFully)
        val plain = withKey(password, salt, cost) { key ->
            try {
                cipher(Cipher.DECRYPT_MODE, key, iv, file.copyOf(HEADER_BYTES))
                    .doFinal(file, HEADER_BYTES, file.size - HEADER_BYTES)
            } catch (_: AEADBadTagException) {
                null
            }
        } ?: return null
        return try {
            backupFromJson(plain.decodeToString())
        } finally {
            plain.fill(0)
        }
    }

    private fun <T> withKey(password: CharSequence, salt: ByteArray, cost: HashCost, use: (ByteArray) -> T): T {
        // The same letters typed on another kind of device must give the same key.
        val key = withBytes(Normalizer.normalize(password, Normalizer.Form.NFC)) { hasher.hash(it, salt, cost) }
        return try {
            use(key)
        } finally {
            key.fill(0)
        }
    }

    /** The header goes in unencrypted, but the file won't open if a byte of it has changed. */
    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, header: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(header)
        }

    private companion object {
        val MAGIC = "QASHYBK1".toByteArray()
        const val SALT_BYTES = 16
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val HEADER_BYTES = 8 + 3 * 4 + SALT_BYTES + IV_BYTES
        const val MAX_MEMORY_KIB = 256 * 1024
    }
}
