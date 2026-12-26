package com.qashyapp.qashy.sync

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.util.Base64
import org.json.JSONObject

private const val NONCE_BYTES = 32
private const val NAME_LENGTH = 40

/**
 * The most a phone nobody has vouched for may send, before the digits match. Short enough that no
 * trick of nesting in it can trouble the parser.
 */
const val GREETING = 1024

/** The most a message of pairing may be once they have matched. */
const val SHORT_MESSAGE = 16 * 1024

/**
 * What a phone shows its owner: the number to compare, what the other phone calls itself, and
 * whether it keeps its records under a password.
 */
data class Meeting(val code: String, val name: String, val guarded: Boolean = false)

/**
 * The two phones work out six digits from both their keys and a random number from each. Someone in
 * the middle would have to hand each phone a key of their own, so the two would show different
 * digits.
 *
 * The caller commits to its random number before it sees the other one, so neither side can try
 * numbers until the digits come out the same.
 */
object Pairing {
    /** The side that called. */
    fun call(
        input: InputStream,
        output: OutputStream,
        name: String,
        own: PublicKey,
        other: PublicKey,
        guarded: Boolean = false,
    ): Meeting {
        val nonce = nonce()
        output.send(JSONObject().put("name", name).put("guarded", guarded).put("commit", encode(commit(nonce))))
        val reply = input.receive(GREETING)
        val theirs = decode(reply.getString("nonce"))
        output.send(JSONObject().put("nonce", encode(nonce)))
        return Meeting(code(own, other, nonce, theirs), clean(reply.getString("name")), reply.optBoolean("guarded"))
    }

    /** The side that answered. */
    fun answer(
        input: InputStream,
        output: OutputStream,
        name: String,
        own: PublicKey,
        other: PublicKey,
        guarded: Boolean = false,
    ): Meeting {
        val hello = input.receive(GREETING)
        val promised = decode(hello.getString("commit"))
        val nonce = nonce()
        output.send(JSONObject().put("name", name).put("guarded", guarded).put("nonce", encode(nonce)))
        val theirs = decode(input.receive(GREETING).getString("nonce"))
        if (!MessageDigest.isEqual(commit(theirs), promised)) throw IOException("The other phone changed its number")
        return Meeting(code(other, own, theirs, nonce), clean(hello.getString("name")), hello.optBoolean("guarded"))
    }

    fun commit(nonce: ByteArray): ByteArray = hash("qashy pair commit", nonce)

    fun code(caller: PublicKey, answerer: PublicKey, callerNonce: ByteArray, answererNonce: ByteArray): String {
        val digest = hash("qashy pair code", caller.encoded, answerer.encoded, callerNonce, answererNonce)
        val number = java.lang.Long.remainderUnsigned(ByteBuffer.wrap(digest).long, 1_000_000)
        return number.toString().padStart(6, '0')
    }

    /** Each part is hashed with its length, so no two different sets of parts read the same. */
    private fun hash(purpose: String, vararg parts: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in listOf(purpose.toByteArray()) + parts) {
            digest.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(part.size).array())
            digest.update(part)
        }
        return digest.digest()
    }

    private fun nonce() = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    private fun decode(text: String): ByteArray =
        Base64.getDecoder().decode(text).also { if (it.size != NONCE_BYTES) throw IOException("Wrong length") }

    /** The name comes from a phone nobody has vouched for yet. */
    fun clean(name: String) = name.filterNot { it.isISOControl() }.trim().take(NAME_LENGTH)
}
