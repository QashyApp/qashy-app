package com.qashyapp.qashy.sync

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.PublicKey
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

/** The secure connection as a phone runs it: keys in its hardware and the post-quantum exchange. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = SYNC_ANDROID)
class SecureChannelTest {
    private val phone = Identity("test-phone")
    private val tablet = Identity("test-tablet")
    private val stranger = Identity("test-stranger")

    @After
    fun forget() {
        phone.erase()
        tablet.erase()
        stranger.erase()
    }

    private fun channel(of: Identity, encryption: Encryption = postQuantum) = SecureChannel(of.keyManager(), encryption)

    private val loopback: InetAddress = InetAddress.getLoopbackAddress()

    private fun <T> answering(
        channel: SecureChannel,
        trusted: (PublicKey) -> Boolean,
        then: (SSLSocket) -> T,
    ): Pair<InetSocketAddress, CompletableFuture<T>> {
        val server = ServerSocket(0, 1, loopback)
        val result = CompletableFuture<T>()
        thread {
            runCatching { server.use { channel.answer(it.accept(), trusted).use(then) } }
                .onSuccess(result::complete)
                .onFailure(result::completeExceptionally)
        }
        return InetSocketAddress(loopback, server.localPort) to result
    }

    @Test
    fun twoPairedPhonesTalkOverThePostQuantumExchange() {
        val phoneKey = phone.publicKey()
        val tabletKey = tablet.publicKey()
        val (address, heard) = answering(channel(tablet), { it == phoneKey }) { socket ->
            val message = socket.inputStream.receive()
            socket.outputStream.send(JSONObject().put("to", message.getString("from")))
            socket.peerKey
        }
        val wire = Listener(address)

        channel(phone).connect(wire.address) { it == tabletKey }.use { socket ->
            socket.outputStream.send(JSONObject().put("from", "phone"))
            assertEquals("phone", socket.inputStream.receive().getString("to"))
            assertEquals("TLSv1.3", socket.session.protocol)
        }

        assertEquals(phoneKey, heard.get(10, TimeUnit.SECONDS))
        // X25519MLKEM768, as the answering phone states in the open.
        assertEquals(0x11ec, wire.groupChosen())
    }

    /** Erasing deletes the key. Each connection asks for it anew, so none holds on to the old one. */
    @Test
    fun anErasedKeyIsReplacedForTheNextConnection() {
        val old = phone.publicKey()
        phone.erase()
        val new = phone.publicKey()
        assertNotEquals(old, new)

        val tabletKey = tablet.publicKey()
        val (address, heard) = answering(channel(tablet), { it == new }) { it.peerKey }
        channel(phone).connect(address) { it == tabletKey }.close()

        assertEquals(new, heard.get(10, TimeUnit.SECONDS))
    }

    @Test
    fun aPhoneThatIsNotPairedIsTurnedAway() {
        val phoneKey = phone.publicKey()
        val tabletKey = tablet.publicKey()
        val (address, heard) = answering(channel(tablet), { it == phoneKey }) { it.inputStream.receive() }

        assertThrows(IOException::class.java) {
            channel(stranger).connect(address) { it == tabletKey }.use {
                it.outputStream.send(JSONObject().put("from", "stranger"))
                it.inputStream.receive()
            }
        }
        assertThrows(ExecutionException::class.java) { heard.get(10, TimeUnit.SECONDS) }
    }

    @Test
    fun aPhoneRefusesToCallAnUnknownOne() {
        val tabletKey = tablet.publicKey()
        val (address, _) = answering(channel(stranger), { true }) { it.inputStream.receive() }

        assertThrows(IOException::class.java) { channel(phone).connect(address) { it == tabletKey } }
    }

    @Test
    fun aCallWithoutThePostQuantumExchangeFails() {
        val (address, heard) = answering(channel(tablet), { true }) { it.inputStream.receive() }
        val ordinary = SecureChannel(phone.keyManager(), object : Encryption {})

        assertThrows(IOException::class.java) { ordinary.connect(address) { true } }
        assertThrows(ExecutionException::class.java) { heard.get(10, TimeUnit.SECONDS) }
    }

    /** A phone on Android 13 to 16 talking to one on 17, whichever of them calls. */
    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.CINNAMON_BUN)
    fun theCarriedLibraryAndAndroidsOwnUnderstandEachOther() {
        val phoneKey = phone.publicKey()
        val tabletKey = tablet.publicKey()
        listOf(CarriedEncryption to OwnEncryption, OwnEncryption to CarriedEncryption).forEach { (calling, answering) ->
            val (address, heard) = answering(channel(tablet, answering), { it == phoneKey }) { socket ->
                socket.outputStream.send(socket.inputStream.receive())
                socket.peerKey
            }
            val wire = Listener(address)

            channel(phone, calling).connect(wire.address) { it == tabletKey }.use { socket ->
                socket.outputStream.send(JSONObject().put("from", "phone"))
                assertEquals("phone", socket.inputStream.receive().getString("from"))
            }

            assertEquals(phoneKey, heard.get(10, TimeUnit.SECONDS))
            assertEquals(0x11ec, wire.groupChosen())
        }
    }

    @Test
    fun pairingOverTheConnectionShowsTheSameDigits() {
        val (address, answered) = answering(channel(tablet), { true }) { socket ->
            Pairing.answer(socket.inputStream, socket.outputStream, "Tablet", tablet.publicKey(), socket.peerKey)
        }

        val called = channel(phone).connect(address) { true }.use { socket ->
            Pairing.call(socket.inputStream, socket.outputStream, "Phone", phone.publicKey(), socket.peerKey)
        }

        val other = answered.get(10, TimeUnit.SECONDS)
        assertEquals(other.code, called.code)
        assertEquals("Tablet", called.name)
        assertEquals("Phone", other.name)
    }

    /** Stands between the two and keeps what the answering side sends, like anyone on the network. */
    private class Listener(target: InetSocketAddress) {
        private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        private val seen = ByteArrayOutputStream()
        val address = InetSocketAddress(InetAddress.getLoopbackAddress(), server.localPort)

        init {
            thread {
                server.use {
                    val near = it.accept()
                    val far = Socket(target.address, target.port)
                    thread { pump(near, far, null) }
                    pump(far, near, seen)
                }
            }
        }

        private fun pump(from: Socket, to: Socket, keep: ByteArrayOutputStream?) {
            runCatching {
                val block = ByteArray(16_384)
                while (true) {
                    val count = from.inputStream.read(block)
                    if (count < 0) break
                    keep?.let { synchronized(it) { it.write(block, 0, count) } }
                    to.outputStream.write(block, 0, count)
                }
            }
        }

        /** The key exchange named in the answer to the first message. */
        fun groupChosen(): Int {
            val bytes = synchronized(seen) { seen.toByteArray() }
            fun byte(at: Int) = bytes[at].toInt() and 0xff
            fun short(at: Int) = (byte(at) shl 8) or byte(at + 1)
            var at = 5 + 4 + 2 + 32
            at += 1 + byte(at) + 3
            val end = at + 2 + short(at)
            at += 2
            while (at + 4 <= end) {
                if (short(at) == 51) return short(at + 4)
                at += 4 + short(at + 2)
            }
            error("No key exchange in the answer")
        }
    }
}
