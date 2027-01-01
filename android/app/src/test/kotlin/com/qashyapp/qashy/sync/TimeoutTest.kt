package com.qashyapp.qashy.sync

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test

/** A blocked connection is woken by cancelling it. */
class TimeoutTest {
    private val loopback: InetAddress = InetAddress.getLoopbackAddress()

    @Test
    fun cancellingAClosingClosesTheSocketUnderABlockedRead() = runBlocking {
        ServerSocket(0, 1, loopback).use { server ->
            val accepted = CompletableDeferred<Socket>()
            val accepting = launch(Dispatchers.IO) { accepted.complete(server.accept()) }
            val client = Socket(loopback, server.localPort)
            val peer = accepted.await()
            val reading = launch(Dispatchers.IO) {
                runCatching {
                    closing(client) { client.getInputStream().read() }
                }
            }
            delay(100)
            withTimeout(2_000) { reading.cancelAndJoin() }
            assertTrue(reading.isCancelled)
            assertTrue(client.isClosed)
            peer.close()
            accepting.cancelAndJoin()
        }
    }
}
