package com.qashyapp.qashy.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.Sandbox
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetCategory
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Counts
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** A backup made from the real database, with the real password hash, put back into it. */
@RunWith(AndroidJUnit4::class)
class RestoreTest {

    private val context = Sandbox(InstrumentationRegistry.getInstrumentation().targetContext)
    private val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()))
    private val settings = SettingsStore(InstrumentationRegistry.getInstrumentation().targetContext)
    private val backups = Backups(locker, Ledger(locker), settings, BackupFile(Argon2Hasher()))

    @After
    fun cleanUp() {
        runBlocking {
            locker.erase()
            settings.clear()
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
}
