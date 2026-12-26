package com.qashyapp.qashy.setup

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.Sandbox
import com.qashyapp.qashy.backup.BackupFile
import com.qashyapp.qashy.backup.Backups
import com.qashyapp.qashy.backup.Documents
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.DeviceKey
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** First setup, cut off and done again. */
@RunWith(AndroidJUnit4::class)
class SetupTest {
    private val context = Sandbox(InstrumentationRegistry.getInstrumentation().targetContext)
    private val settings = SettingsStore(context)
    private val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()), DeviceKey("test"))
    private val ledger = Ledger(locker)

    private fun setup() = SetupViewModel(
        settings,
        locker,
        Backups(locker, ledger, settings, BackupFile(Argon2Hasher())),
        Documents(context.contentResolver),
    ).apply { hasBudget = true }

    @After
    fun cleanUp() {
        runBlocking { locker.erase() }
        context.root.deleteRecursively()
    }

    @Test
    fun doingSetupAgainLeavesOneBudget() = runBlocking {
        setup().firstBudget()
        // A second go, with another amount this time.
        setup().apply { amount = 5_000 }.firstBudget()

        val budgets = locker.database().budgets().all()
        assertEquals(listOf(500_000L), budgets.map { it.amountMinor })

        // Records from elsewhere keep the budgets they came with.
        locker.database().expenses().save(Expense("e", "c", "", null, 1, "ILS", 1, null, false, 20_000, 1, 1))
        setup().firstBudget()
        assertEquals(budgets, locker.database().budgets().all())
    }
}
