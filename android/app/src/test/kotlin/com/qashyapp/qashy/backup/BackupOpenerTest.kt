package com.qashyapp.qashy.backup

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.ThemeMode
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupOpenerTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    private fun backup(createdAt: Long) = Backup(
        createdAt = createdAt,
        settings = BackupSettings("ILS", ThemeMode.Light, Accent.Jade, BudgetLook.Days, null, preserveHistory = false),
        categories = emptyList(),
        expenses = emptyList(),
        budgets = emptyList(),
        subscriptions = emptyList(),
        images = emptyList(),
    )

    private fun makeOpener(
        isProtected: (ByteArray) -> Boolean = { false },
        open: suspend (ByteArray, CharSequence?) -> Backup? = { _, _ -> error("Not opened") },
        onOpened: (Backup) -> Unit,
    ) = BackupOpener(
        read = { error("Unused in a JVM test") },
        isProtected = isProtected,
        open = open,
        scope = scope,
        onOpened = onOpened,
    )

    /** Suspends where cancelling the job cannot resume it, as blocking work does. */
    private suspend fun waitFor(gate: CompletableDeferred<Unit>) {
        suspendCoroutine<Unit> { continuation ->
            gate.invokeOnCompletion { _ -> continuation.resume(Unit) }
        }
    }

    @Test
    fun `a new pick wins over one still being read`() {
        val first = backup(1)
        val second = backup(2)
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        var opened: Backup? = null
        val opener = makeOpener(open = { bytes, _ -> if (bytes.decodeToString() == "1") first else second }) { opened = it }

        opener.load {
            waitFor(firstGate)
            "1".encodeToByteArray()
        }
        assertTrue(opener.busy)

        opener.load {
            waitFor(secondGate)
            "2".encodeToByteArray()
        }
        assertTrue(opener.busy)

        firstGate.complete(Unit)
        assertNull(opened)
        assertTrue(opener.busy)

        secondGate.complete(Unit)
        assertSame(second, opened)
        assertFalse(opener.busy)
    }

    @Test
    fun `a superseded failure is dropped and its ending leaves busy alone`() {
        val second = backup(2)
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        var opened: Backup? = null
        val opener = makeOpener(open = { _, _ -> second }) { opened = it }

        opener.load {
            waitFor(firstGate)
            throw BadBackup()
        }
        opener.load {
            waitFor(secondGate)
            "2".encodeToByteArray()
        }
        assertTrue(opener.busy)

        firstGate.complete(Unit)
        assertNull(opener.problem)
        assertNull(opened)
        assertTrue(opener.busy)

        secondGate.complete(Unit)
        assertSame(second, opened)
        assertNull(opener.problem)
        assertFalse(opener.busy)
    }

    @Test
    fun `cancelling drops a decrypt still running and shows nothing of it`() {
        val hidden = backup(1)
        val gate = CompletableDeferred<Unit>()
        var opened: Backup? = null
        val opener = makeOpener(
            isProtected = { true },
            open = { _, _ ->
                waitFor(gate)
                hidden
            },
        ) { opened = it }

        opener.load { "protected".encodeToByteArray() }
        assertEquals("protected", opener.waiting?.decodeToString())
        opener.password.setTextAndPlaceCursorAtEnd("password")
        opener.unlock()
        assertTrue(opener.busy)

        opener.forget()
        assertFalse(opener.busy)
        assertNull(opener.waiting)
        assertEquals("", opener.password.text.toString())

        gate.complete(Unit)
        assertNull(opened)
        assertFalse(opener.wrong)
        assertNull(opener.problem)
        assertFalse(opener.busy)
    }

    @Test
    fun `a new pick clears the password of the file before it`() {
        var opened: Backup? = null
        val opener = makeOpener(isProtected = { true }, open = { _, _ -> error("Not unlocked") }) { opened = it }

        opener.load { "one".encodeToByteArray() }
        opener.password.setTextAndPlaceCursorAtEnd("secret")
        opener.load { "two".encodeToByteArray() }

        assertEquals("two", opener.waiting?.decodeToString())
        assertEquals("", opener.password.text.toString())
        assertNull(opened)
        assertFalse(opener.busy)
    }

    @Test
    fun `tapping unlock twice opens once`() {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        var opened = 0
        val opener = makeOpener(
            isProtected = { true },
            open = { _, _ ->
                calls++
                waitFor(gate)
                backup(1)
            },
        ) { opened++ }

        opener.load { "protected".encodeToByteArray() }
        opener.password.setTextAndPlaceCursorAtEnd("password")
        opener.unlock()
        opener.unlock()

        assertEquals(1, calls)
        assertTrue(opener.busy)
        gate.complete(Unit)
        assertEquals(1, opened)
        assertFalse(opener.busy)
    }

    @Test
    fun `a pick during a decrypt waits its turn before deriving again`() {
        val first = backup(1)
        val second = backup(2)
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        var active = 0
        var most = 0
        var opened: Backup? = null
        val opener = makeOpener(
            isProtected = { true },
            open = { _, password ->
                active++
                most = maxOf(most, active)
                waitFor(if (password == "one") firstGate else secondGate)
                active--
                if (password == "one") first else second
            },
        ) { opened = it }

        opener.load { "one".encodeToByteArray() }
        opener.password.setTextAndPlaceCursorAtEnd("one")
        opener.unlock()

        opener.load { "two".encodeToByteArray() }
        assertEquals("two", opener.waiting?.decodeToString())
        opener.password.setTextAndPlaceCursorAtEnd("two")
        opener.unlock()
        assertTrue(opener.busy)
        assertEquals(1, active)
        assertNull(opened)

        firstGate.complete(Unit)
        assertEquals(1, active)
        assertNull(opened)
        assertTrue(opener.busy)

        secondGate.complete(Unit)
        assertEquals(1, most)
        assertSame(second, opened)
        assertFalse(opener.busy)
    }
}
