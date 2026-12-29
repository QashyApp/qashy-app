package com.qashyapp.qashy.sync

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The giver locks in the handover just before the joiner can see the last frame. */
class HandoverFrameTest {
    @Test
    fun theLastFrameIsSentOnlyAfterTheCallback() {
        val events = mutableListOf<String>()
        val frames = listOf(JSONObject().put("n", 0), JSONObject().put("n", 1), JSONObject().put("n", 2))
        sendFrames(frames, beforeLast = { events += "commit" }) { events += "send:${it.getInt("n")}" }
        assertEquals(listOf("send:0", "send:1", "commit", "send:2"), events)
    }

    @Test
    fun aRefusedCallbackDoesNotSendTheLastFrame() {
        val events = mutableListOf<String>()
        val frames = listOf(JSONObject().put("n", 0), JSONObject().put("n", 1))
        assertThrows(IllegalStateException::class.java) {
            sendFrames(frames, beforeLast = { throw IllegalStateException("cancelled") }) {
                events += "send:${it.getInt("n")}"
            }
        }
        assertEquals(listOf("send:0"), events)
    }

    @Test
    fun aSingleFrameStillWaitsForTheCallback() {
        val events = mutableListOf<String>()
        sendFrames(listOf(JSONObject().put("n", 0)), beforeLast = { events += "commit" }) {
            events += "send:${it.getInt("n")}"
        }
        assertEquals(listOf("commit", "send:0"), events)
    }
}
