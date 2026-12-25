package com.qashyapp.qashy.lock

import android.content.Context
import android.content.ContextWrapper
import androidx.room3.useWriterConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.DatabaseFile
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The parts that only run on Android: SQLCipher, the real password hash and the files on disk. */
@RunWith(AndroidJUnit4::class)
class EncryptionTest {

    private val context = Sandbox(InstrumentationRegistry.getInstrumentation().targetContext)
    private val locker = newLocker()
    private val budget = Budget(MARKER, amountMinor = 350_000, period = "Month", createdAt = 1, updatedAt = 1)

    @After
    fun cleanUp() {
        runBlocking { locker.erase() }
        context.root.deleteRecursively()
    }

    @Test
    fun passwordHashMatchesTheReferenceImplementation() {
        val hash = Argon2Hasher().hash("correct horse".toByteArray(), "0123456789abcdef".toByteArray(), HashCost())

        // From the argon2-cffi library: Argon2id, 64 MiB, 3 passes, 4 lanes.
        assertEquals("2f56f5363a695288ff28810e46ad69a1fe3068bc6494cd26a8a673b7d9c2b0a2", hash.toHex())
    }

    @Test
    fun aPasswordChosenBeforeThereIsAnyDataLocksFromTheStart() = runBlocking {
        locker.setPassword("correct horse")
        assertTrue(locker.passwordOn.value)
        locker.database().budgets().insert(budget)
        locker.lock()
        assertNoFileContains(MARKER)

        val restarted = newLocker()
        assertTrue(restarted.passwordOn.value)
        assertTrue(restarted.unlock("correct horse"))
        assertEquals(listOf(budget), restarted.database().budgets().all())
        restarted.lock()
    }

    @Test
    fun turningThePasswordOnAndOffKeepsTheData() = runBlocking {
        locker.database().budgets().insert(budget)

        locker.setPassword("correct horse")
        assertTrue(locker.passwordOn.value)
        assertEquals(listOf(budget), locker.database().budgets().all())
        locker.lock()
        assertNoFileContains(MARKER)

        assertTrue(locker.unlock("correct horse"))
        assertTrue(locker.changePassword("correct horse", "battery staple"))
        locker.lock()
        assertFalse(locker.unlock("correct horse"))
        assertTrue(locker.unlock("battery staple"))

        assertFalse(locker.removePassword("correct horse"))
        assertTrue(locker.removePassword("battery staple"))
        assertFalse(locker.passwordOn.value)
        assertFalse(File(context.filesDir, "vault").exists())
        assertEquals(listOf(budget), locker.database().budgets().all())
    }

    @Test
    fun aWrongPasswordOrKeyOpensNothingAndDestroysNothing() = runBlocking {
        locker.database().budgets().insert(budget)
        locker.setPassword("correct horse")
        locker.lock()
        val file = context.getDatabasePath("qashy.db")
        val before = file.readBytes()

        val restarted = newLocker()
        assertTrue(restarted.passwordOn.value)
        assertTrue(runCatching { restarted.database() }.isFailure)
        assertFalse(restarted.unlock("wrong horse"))

        val wrongKey = DatabaseFile(context).open(ByteArray(32) { 1 })
        assertTrue(runCatching { wrongKey.budgets().all() }.isFailure)
        wrongKey.close()

        assertArrayEquals(before, file.readBytes())
        assertTrue(locker.unlock("correct horse"))
        assertEquals(listOf(budget), locker.database().budgets().all())
    }

    @Test
    fun deletedDataIsOverwrittenInTheFile() = runBlocking {
        val database = locker.database()
        database.budgets().insert(budget)
        suspend fun run(sql: String) = database.useWriterConnection { connection -> connection.usePrepared(sql) { it.step() } }
        run("PRAGMA wal_checkpoint(TRUNCATE)")
        // Without this, a search that can't find anything would pass the test.
        assertTrue(databaseFiles().any { it.contains(MARKER) })

        run("DELETE FROM budget WHERE id = '$MARKER'")
        run("PRAGMA wal_checkpoint(TRUNCATE)")

        assertNoFileContains(MARKER)
    }

    private fun newLocker() = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()), DeviceKey("test"))

    private fun databaseFiles() = context.getDatabasePath("qashy.db").parentFile?.listFiles().orEmpty().filter { it.isFile }

    private fun File.contains(text: String) = text in readBytes().toString(Charsets.ISO_8859_1)

    private fun assertNoFileContains(text: String) {
        databaseFiles().forEach { assertFalse("${it.name} still holds the data", it.contains(text)) }
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    /** Keeps the tests in their own folder, away from the app's real files. */
    private class Sandbox(base: Context) : ContextWrapper(base) {
        val root = File(base.cacheDir, "test-${UUID.randomUUID()}")
        override fun getFilesDir() = File(root, "files").apply { mkdirs() }
        override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }
        // Android hands back a full path as it is, and Room asks for the file that way.
        override fun getDatabasePath(name: String) = if (name.startsWith("/")) File(name) else File(root, "databases/$name")
    }

    private companion object {
        const val MARKER = "marker-7f3a9c1e-budget"
    }
}
