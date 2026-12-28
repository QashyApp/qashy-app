package com.qashyapp.qashy.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.Sandbox
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SHARED_RESTORED
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetCategory
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Change
import com.qashyapp.qashy.db.Counts
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Member
import com.qashyapp.qashy.db.PendingRestore
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A backup made from the real database, with the real password hash, put back into it. */
@RunWith(AndroidJUnit4::class)
class RestoreTest {

    private val context = Sandbox(InstrumentationRegistry.getInstrumentation().targetContext)
    private val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()))
    private val settings = SettingsStore(context)
    private val backups = Backups(locker, Ledger(locker), settings, BackupFile(Argon2Hasher()))

    @After
    fun cleanUp() {
        runBlocking {
            locker.erase()
            settings.clear()
            settings.forgetSetUp()
        }
        context.root.deleteRecursively()
    }

    @Test
    fun aProtectedBackupReplacesWhatIsThere() = runBlocking {
        // Under a password lock, the way a restore has the most to get right.
        locker.setPassword("correct horse")
        val database = locker.database()
        database.categories().insert(listOf(Category("c1", "Food", "image:i1", 0, 1, 1)))
        database.images().insert(Image("i1", byteArrayOf(1, 2, 3)))
        database.expenses().save(Expense("e1", "c1", "Kept", null, 100, "ILS", 100, null, false, 20_000, 1, 1))
        database.budgets().save(Budget("b1", 5000, "month", 1, 1))
        database.budgets().insertCategories(listOf(BudgetCategory("b1", "c1")))
        settings.setHomeBudget("b1")

        val file = backups.export("maple river 42")

        database.expenses().delete("e1")
        database.expenses().save(Expense("e2", "c1", "Added since", null, 7, "ILS", 7, null, false, 20_001, 2, 2))
        database.budgets().delete("b1")
        settings.setHomeBudget(null)

        assertNull(backups.read(file, "wrong password"))
        backups.restore(checkNotNull(backups.read(file, "maple river 42")))

        assertEquals(Counts(1, 1, 0, 1), backups.onPhone())
        assertEquals("Kept", database.expenses().find("e1")?.name)
        assertNull(database.expenses().find("e2"))
        assertArrayEquals(byteArrayOf(1, 2, 3), database.images().find("i1")?.bytes)
        assertEquals(listOf(BudgetCategory("b1", "c1")), database.budgets().categoriesOf("b1"))
        assertEquals("b1", settings.settings.first().homeBudget)

        // Still under the same lock afterwards.
        locker.lock()
        assertEquals(true, locker.unlock("correct horse"))
        assertEquals(Counts(1, 1, 0, 1), backups.onPhone())
    }

    private fun expense(id: String) = Expense(id, "c1", id, null, 100, "ILS", 100, null, false, 20_000, 1, 1)

    private val carried = BackupSettings("JPY", ThemeMode.Light, Accent.Jade, BudgetLook.Days, null, preserveHistory = false)

    private val backup =
        Backup(1, carried, listOf(Category("c1", "Food", "icon:a", 0, 1, 1)), listOf(expense("theirs")), emptyList(), emptyList(), emptyList())

    @Test
    fun anExpenseLeftInACategoryThatIsGoneDoesNotStopABackup() = runBlocking {
        val database = locker.database()
        database.categories().insert(listOf(Category("c2", "Home", "icon:a", 0, 1, 1)))
        // As Undo could leave it.
        database.expenses().save(expense("undone"))

        val file = backups.export(null)

        assertEquals("c2", backups.read(file, null)?.expenses?.single()?.categoryId)
    }

    @Test
    fun aRestoreThatFailsChangesNothing() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        val database = locker.database()
        database.categories().insert(listOf(Category("c1", "Food", "icon:a", 0, 1, 1)))
        database.expenses().save(expense("mine"))

        // The same expense twice can't go in, halfway through replacing everything.
        val broken = backup.copy(expenses = listOf(expense("twice"), expense("twice")))
        assertTrue(runCatching { backups.restore(broken) }.isFailure)

        assertEquals(listOf("mine"), database.backup().expenses().map { it.id })
        assertNull(database.backup().pending())
        assertEquals("ILS", settings.settings.first().currency)
    }

    @Test
    fun aRestoreCutOffBeforeItsSettingsFinishesAtTheNextOpening() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        // How Qashy leaves things when it dies between the records going in and the settings.
        locker.database().backup().keep(PendingRestore(0, Restoring(carried).toJson()))
        locker.lock()

        val next = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()), opening = { finishRestore(it, settings) })
        val database = next.database()

        assertEquals("JPY", settings.settings.first().currency)
        assertEquals(false, settings.settings.first().preserveHistory)
        assertNull(database.backup().pending())
        next.lock()
    }

    @Test
    fun aRestoreInAGroupMarksWhereItWasMade() = runBlocking {
        val database = locker.database()
        database.sync().save(Member("me", "Mine", byteArrayOf(1), false))
        database.categories().insert(listOf(Category("c1", "Food", "icon:a", 0, 1, 1)))
        database.expenses().save(expense("mine"))

        backups.restore(backup)

        val restored = database.sync().shared().first { it.name == SHARED_RESTORED }.value.toLong()
        // What came from the backup counts as made after it, so nothing of it is taken for old.
        assertEquals(emptyList<Change>(), database.sync().madeBefore(restored))
        assertEquals(listOf("theirs"), database.backup().expenses().map { it.id })
    }
}
