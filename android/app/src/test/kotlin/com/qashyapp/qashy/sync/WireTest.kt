package com.qashyapp.qashy.sync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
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
    fun aCutOffMessageFails() {
        val sent = ByteArrayOutputStream()
        sent.send(JSONObject().put("n", 1))
        val cut = sent.toByteArray().copyOf(sent.size() - 2)
        assertThrows(EOFException::class.java) { ByteArrayInputStream(cut).receive() }
    }
}
