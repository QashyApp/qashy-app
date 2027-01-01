package com.qashyapp.qashy.sync

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.json.JSONObject

/** More than any real message, and little enough to hold in memory. */
private const val MAX_BYTES = 32 * 1024 * 1024

/** How much of a message goes to the socket at a time, so progress can be seen. */
private const val CHUNK_BYTES = 16 * 1024

/** How long a write may make no progress before the connection is closed. */
internal const val WRITE_STALL_MILLIS = 5 * 60_000L

private val stalls = Executors.newSingleThreadScheduledExecutor { Thread(it).apply { isDaemon = true } }

/** One message is its length and then that many bytes of JSON. */
fun OutputStream.send(message: JSONObject) = sendWithin(message, WRITE_STALL_MILLIS)

/** [send], with the limit on how long a write may make no progress, for tests. */
internal fun OutputStream.sendWithin(message: JSONObject, stallMillis: Long) {
    val bytes = message.toString().toByteArray()
    if (bytes.size > MAX_BYTES) throw IOException("Message too long")
    val stall = Stall(this, stallMillis).also { it.start() }
    try {
        val data = DataOutputStream(this)
        data.writeInt(bytes.size)
        stall.progress()
        var offset = 0
        while (offset < bytes.size) {
            val size = minOf(CHUNK_BYTES, bytes.size - offset)
            write(bytes, offset, size)
            offset += size
            stall.progress()
        }
        flush()
        stall.progress()
    } finally {
        stall.stop()
    }
}

/** Closes [stream] if no bytes have gone out for [limitMillis]. */
private class Stall(private val stream: OutputStream, private val limitMillis: Long) {
    @Volatile private var last = System.nanoTime()
    private var done = false
    private var next: ScheduledFuture<*>? = null

    fun start() = schedule(limitMillis)

    fun progress() {
        last = System.nanoTime()
    }

    @Synchronized
    fun stop() {
        done = true
        next?.cancel(false)
    }

    @Synchronized
    private fun schedule(delayMillis: Long) {
        if (done) return
        next = stalls.schedule({ check() }, delayMillis, TimeUnit.MILLISECONDS)
    }

    private fun check() {
        var abort = false
        synchronized(this) {
            if (done) return
            val waited = (System.nanoTime() - last) / 1_000_000
            val left = limitMillis - waited
            if (left <= 0) {
                done = true
                abort = true
            } else {
                schedule(left)
            }
        }
        if (abort) abortWrite(stream)
    }
}

/** A message that claims to be longer than [limit] is refused before any of it is read. */
fun InputStream.receive(limit: Int = MAX_BYTES): JSONObject {
    val data = DataInputStream(this)
    val size = data.readInt()
    if (size !in 1..limit) throw IOException("Message of $size bytes refused")
    val text = String(ByteArray(size).also(data::readFully))
    if (tooDeep(text)) throw IOException("Message nested too deeply")
    return JSONObject(text)
}

/** A deep object can overflow the parser. Real messages stay shallow. */
internal fun tooDeep(text: String, most: Int = 32): Boolean {
    var depth = 0
    var quoted = false
    var escape = false
    for (c in text) {
        when {
            quoted && escape -> escape = false
            quoted && c == '\\' -> escape = true
            c == '"' -> quoted = !quoted
            quoted -> Unit
            c == '{' || c == '[' -> if (++depth > most) return true
            c == '}' || c == ']' -> if (depth > 0) depth--
        }
    }
    return false
}
