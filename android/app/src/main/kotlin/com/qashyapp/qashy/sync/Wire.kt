package com.qashyapp.qashy.sync

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import org.json.JSONObject

/** More than any real message, and little enough to hold in memory. */
private const val MAX_BYTES = 32 * 1024 * 1024

/** One message is its length and then that many bytes of JSON. */
fun OutputStream.send(message: JSONObject) {
    val bytes = message.toString().toByteArray()
    if (bytes.size > MAX_BYTES) throw IOException("Message too long")
    DataOutputStream(this).apply {
        writeInt(bytes.size)
        write(bytes)
        flush()
    }
}

/** A message that claims to be longer than [limit] is refused before any of it is read. */
fun InputStream.receive(limit: Int = MAX_BYTES): JSONObject {
    val data = DataInputStream(this)
    val size = data.readInt()
    if (size !in 1..limit) throw IOException("Message of $size bytes refused")
    return JSONObject(String(ByteArray(size).also(data::readFully)))
}
