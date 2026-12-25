package com.qashyapp.qashy.subs

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.qashyapp.qashy.data.write
import com.qashyapp.qashy.db.Subscription
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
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
 * What reminders need while a password keeps the database closed: the name, price and dates of each
 * subscription that has one, and nothing else. It is encrypted with a key that stays in the phone's
 * security hardware, so a copy of the file is useless, and it is left out of backups. Every write
 * makes a new key, which leaves nothing that could read what an earlier copy held.
 */
class ReminderCopy(context: Context, private val alias: String = "qashy-reminders") {
    private val file = AtomicFile(File(context.noBackupFilesDir, "reminders"))
    private val keys by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }

    fun write(subscriptions: List<Subscription>) {
        if (subscriptions.isEmpty()) return erase()
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, newKey()) }
        val sealed = cipher.doFinal(encode(subscriptions))
        file.write {
            it.write(cipher.iv)
            it.write(sealed)
        }
    }

    /** Empty when there is no copy, or none that can still be read. */
    fun read(): List<Subscription> = runCatching {
        val bytes = file.readFully()
        val key = keys.getKey(alias, null) as SecretKey
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, IV_BYTES))
        decode(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }.getOrDefault(emptyList())

    fun erase() {
        file.delete()
        keys.deleteEntry(alias)
    }

    /** Usable while the phone is locked, as a reminder may come due then. */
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

/** What of a subscription a reminder is made from, under the [title] it is shown by. */
fun Subscription.forReminding(title: String): Subscription =
    copy(categoryId = "", name = title, logo = null, createdAt = 0, updatedAt = 0)

internal fun encode(subscriptions: List<Subscription>): ByteArray = ByteArrayOutputStream().also { bytes ->
    DataOutputStream(bytes).apply {
        writeInt(subscriptions.size)
        subscriptions.forEach {
            writeUTF(it.id)
            writeUTF(it.name)
            writeUTF(it.currency)
            writeLong(it.priceMinor)
            writeUTF(it.unit)
            writeInt(it.every)
            writeLong(it.anchorDay)
            writeInt(it.settled)
            // Zero stands for none: neither is ever zero when set.
            writeInt(it.remindDays ?: 0)
            writeInt(it.repeatDays ?: 0)
        }
    }
}.toByteArray()

internal fun decode(bytes: ByteArray): List<Subscription> {
    val input = DataInputStream(ByteArrayInputStream(bytes))
    return List(input.readInt()) {
        Subscription(
            id = input.readUTF(),
            categoryId = "",
            name = input.readUTF(),
            logo = null,
            currency = input.readUTF(),
            priceMinor = input.readLong(),
            unit = input.readUTF(),
            every = input.readInt(),
            anchorDay = input.readLong(),
            settled = input.readInt(),
            paused = false,
            remindDays = input.readInt().takeIf { it > 0 },
            repeatDays = input.readInt().takeIf { it > 0 },
            createdAt = 0,
            updatedAt = 0,
        )
    }
}
