package com.qashyapp.qashy.subs

import android.content.Context
import com.qashyapp.qashy.data.SealedFile
import com.qashyapp.qashy.db.Subscription
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * What reminders need while a password keeps the database closed: the name, price and dates of each
 * subscription that has one, and nothing else.
 */
class ReminderCopy(context: Context, alias: String = "qashy-reminders") {
    private val file = SealedFile(context, "reminders", alias)

    fun write(subscriptions: List<Subscription>) =
        if (subscriptions.isEmpty()) file.erase() else file.write(encode(subscriptions))

    /** Empty when there is no copy, or none that can still be read. */
    fun read(): List<Subscription> = file.read()?.let { runCatching { decode(it) }.getOrNull() }.orEmpty()

    fun erase() = file.erase()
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
