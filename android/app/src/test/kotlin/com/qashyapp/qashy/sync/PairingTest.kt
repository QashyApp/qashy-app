package com.qashyapp.qashy.sync

import java.io.IOException
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.util.concurrent.CompletableFuture
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PairingTest {
    private fun key(bytes: ByteArray) = object : PublicKey {
        override fun getAlgorithm() = "EC"
        override fun getFormat() = "X.509"
        override fun getEncoded() = bytes
    }

    private fun realKey() = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair().public

    private class Pipe {
        val output = PipedOutputStream()
        val input = PipedInputStream(output, 4096)
    }

    private val caller = key(ByteArray(10) { it.toByte() })
    private val answerer = key(ByteArray(10) { (100 + it).toByte() })
    private val one = ByteArray(32) { 1 }
    private val two = ByteArray(32) { 2 }

    // Worked out apart from the app, from the same recipe.
    @Test
    fun theDigitsFollowTheRecipe() {
        assertEquals("804499", Pairing.code(caller, answerer, one, two))
        assertEquals("243615", Pairing.code(answerer, caller, one, two))
        assertEquals(
            "b6b4b6f1dd4be7467f0ffbba41cb48dd51ff2d4ec16504c90f173e3437f0f9e0",
            Pairing.commit(one).joinToString("") { "%02x".format(it) },
        )
    }

    private fun meet(callerKey: PublicKey, seenByAnswerer: PublicKey, answererKey: PublicKey, seenByCaller: PublicKey): Pair<Meeting, Meeting> {
        val there = Pipe()
        val back = Pipe()
        val answer = CompletableFuture.supplyAsync {
            Pairing.answer(there.input, back.output, "Tablet", answererKey, seenByAnswerer)
        }
        val call = Pairing.call(back.input, there.output, "Phone", callerKey, seenByCaller)
        return call to answer.get()
    }

    @Test
    fun bothPhonesShowTheSameDigitsAndTheOthersName() {
        val a = realKey()
        val b = realKey()
        val (call, answer) = meet(a, a, b, b)
        assertEquals(call.code, answer.code)
        assertEquals("Tablet", call.name)
        assertEquals("Phone", answer.name)
    }

    @Test
    fun someoneInTheMiddleMakesTheDigitsDiffer() {
        val a = realKey()
        val b = realKey()
        val middle = realKey()
        // Each phone sees the key of whoever stands between them.
        var same = 0
        repeat(3) {
            val (call, answer) = meet(a, middle, b, middle)
            if (call.code == answer.code) same++
        }
        assertNotEquals(3, same)
    }

    @Test
    fun aCallerWhoChangesItsNumberIsRefused() {
        val there = Pipe()
        val back = Pipe()
        there.output.send(JSONObject().put("name", "x").put("commit", base64(Pairing.commit(one))))
        there.output.send(JSONObject().put("nonce", base64(two)))
        assertThrows(IOException::class.java) { Pairing.answer(there.input, back.output, "y", answerer, caller) }
    }

    @Test
    fun aNameCantBreakTheScreen() {
        val there = Pipe()
        val back = Pipe()
        there.output.send(JSONObject().put("name", "a\n\tb" + "c".repeat(100)).put("commit", base64(Pairing.commit(one))))
        there.output.send(JSONObject().put("nonce", base64(one)))
        val meeting = Pairing.answer(there.input, back.output, "y", answerer, caller)
        assertEquals("ab" + "c".repeat(38), meeting.name)
    }

    private fun base64(bytes: ByteArray) = java.util.Base64.getEncoder().encodeToString(bytes)
}
