package com.qashyapp.qashy.sync

import java.io.InputStream
import java.io.OutputStream
import org.json.JSONObject

private const val PROTOCOL = 1

/**
 * One exchange of changes with [peer], over a connection that has already proven who it is. Each
 * side sends what the other has not seen. The one that called speaks first at every step, so two
 * large sends never wait on each other.
 */
suspend fun SyncStore.exchange(input: InputStream, output: OutputStream, peer: String, calling: Boolean) {
    fun <T> turns(send: () -> Unit, receive: () -> T): T =
        if (calling) {
            send()
            receive()
        } else {
            receive().also { send() }
        }

    val mine = JSONObject().put("protocol", PROTOCOL).put("since", got(peer))
    val theirs = turns({ output.send(mine) }) { input.receive() }
    check(theirs.get("protocol") == PROTOCOL) { "A different version of Qashy" }
    // A phone of the group says this one has been taken out of it.
    if (theirs.optBoolean("removed")) return leave()
    // A peer cannot have seen more of this phone's changes than this phone has numbered.
    val since = (theirs.get("since") as Number).toLong().coerceIn(0, seq())
    confirm(peer, since)

    val batch = batch(since)
    val incoming = turns({ batch.frames().forEach(output::send) }) { readBatch(input::receive) }
    apply(incoming, peer)

    // Only now is it sure that the other side holds what was sent.
    turns({ output.send(JSONObject().put("done", true)) }) { check(input.receive().get("done") == true) }
    confirm(peer, batch.upto)
}

/** Tells a phone that has been taken out of the group, so that it stops showing it. */
fun dismiss(input: InputStream, output: OutputStream) {
    output.send(JSONObject().put("protocol", PROTOCOL).put("removed", true))
    input.receive()
}
