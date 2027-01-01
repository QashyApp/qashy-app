package com.qashyapp.qashy.sync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WireTest {
    @Test
    fun messagesArriveWholeAndInOrder() {
        val sent = ByteArrayOutputStream()
        sent.send(JSONObject().put("n", 1))
        sent.send(JSONObject().put("name", "קשי"))
        val input = ByteArrayInputStream(sent.toByteArray())
        assertEquals(1, input.receive().getInt("n"))
        assertEquals("קשי", input.receive().getString("name"))
        assertThrows(EOFException::class.java) { input.receive() }
    }

    @Test
    fun anImpossibleLengthIsRefusedBeforeAnythingIsRead() {
        for (length in listOf(byteArrayOf(127, -1, -1, -1), byteArrayOf(-1, -1, -1, -1), byteArrayOf(0, 0, 0, 0))) {
            assertThrows(IOException::class.java) { ByteArrayInputStream(length).receive() }
        }
    }

    @Test
    fun aDeeplyNestedMessageIsRefused() {
        assertFalse(tooDeep("""{"a":1}"""))
        assertFalse(tooDeep("{\"s\":\"{{{{\"}"))
        val deep = "{".repeat(40) + "}".repeat(40)
        assertTrue(tooDeep(deep))
        val sent = ByteArrayOutputStream()
        java.io.DataOutputStream(sent).apply {
            val bytes = deep.toByteArray()
            writeInt(bytes.size)
            write(bytes)
        }
        assertThrows(IOException::class.java) { ByteArrayInputStream(sent.toByteArray()).receive() }
    }

    @Test
    fun aCutOffMessageFails() {
        val sent = ByteArrayOutputStream()
        sent.send(JSONObject().put("n", 1))
        val cut = sent.toByteArray().copyOf(sent.size() - 2)
        assertThrows(EOFException::class.java) { ByteArrayInputStream(cut).receive() }
    }

    @Test
    fun aWriteThatMakesNoProgressIsClosed() {
        val output = BlockedOutput()
        var failed = false
        val writer = Thread {
            try {
                output.sendWithin(JSONObject().put("n", 1), stallMillis = 100)
            } catch (_: IOException) {
                failed = true
            }
        }
        writer.start()
        assertTrue(output.started.await(2, TimeUnit.SECONDS))
        assertTrue(output.closed.await(2, TimeUnit.SECONDS))
        writer.join(2_000)
        assertFalse(writer.isAlive)
        assertTrue(failed)
    }

    @Test
    fun aSlowWriteThatKeepsMakingProgressIsNotClosed() {
        val output = SlowOutput(delayMillis = 80)
        val message = JSONObject().put("n", 1).put("text", "a".repeat(70 * 1024))
        output.sendWithin(message, stallMillis = 250)
        assertFalse(output.closed)
        val received = ByteArrayInputStream(output.bytes()).receive()
        assertEquals(1, received.getInt("n"))
        assertEquals("a".repeat(70 * 1024), received.getString("text"))
    }

    private class BlockedOutput : OutputStream() {
        val started = CountDownLatch(1)
        val closed = CountDownLatch(1)

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            started.countDown()
            closed.await()
            throw IOException("closed")
        }

        override fun close() {
            closed.countDown()
        }
    }

    private class SlowOutput(private val delayMillis: Long) : OutputStream() {
        private val sent = ByteArrayOutputStream()
        @Volatile var closed = false

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            Thread.sleep(delayMillis)
            synchronized(sent) { sent.write(b, off, len) }
        }

        override fun close() {
            closed = true
        }

        fun bytes(): ByteArray = synchronized(sent) { sent.toByteArray() }
    }
}
