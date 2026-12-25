package com.qashyapp.qashy.lock

import android.content.Context
import android.content.ContextWrapper
import androidx.room3.useWriterConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Rate
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.subs.ReminderCopy
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun expensesAndPicturesSurviveTurningThePasswordOnAndOff() = runBlocking {
        val ledger = newLedger()
        ledger.addImage(PICTURE_ID, picture)
        val expense = expense(ledger)
        ledger.save(expense)

        locker.setPassword("correct horse")
        locker.lock()
        assertNoFileContains(NAME_MARKER)
        assertNoFileContains(PICTURE_MARKER)

        assertTrue(locker.unlock("correct horse"))
        assertEquals(expense, ledger.expense(expense.id))
        assertTrue(locker.removePassword("correct horse"))
        assertEquals(expense, ledger.expense(expense.id))
        assertArrayEquals(picture, ledger.image(PICTURE_ID))
    }

    @Test
    fun dataFromTheFirstVersionOfTheDatabaseIsKept() = runBlocking {
        val file = context.getDatabasePath("qashy.db")
        for (key in listOf(null, ByteArray(32) { 7 })) {
            writeVersionOne(key)

            val database = DatabaseFile(context).open(key)
            assertEquals(listOf(budget), database.budgets().all())
            // The tables added since are there to use.
            assertEquals(0, database.categories().count())
            assertTrue(database.expenses().pending().isEmpty())
            database.close()
            assertTrue(file.delete())
        }
    }

    @Test
    fun dataFromTheSecondVersionKeepsItsExpensesAndGainsTheBudgetFields() = runBlocking {
        val key = ByteArray(32) { 7 }
        writeVersionTwo(key)

        val database = DatabaseFile(context).open(key)
        // Every new field takes the value that means nothing was chosen.
        assertEquals(listOf(budget), database.budgets().all())
        assertEquals("Coffee", database.expenses().find("e")?.name)
        assertTrue(database.budgets().watchCategories().first().isEmpty())
        assertTrue(database.budgets().watchLimits().first().isEmpty())
        database.close()
    }

    @Test
    fun dataFromTheThirdVersionKeepsItsExpensesAndGainsSubscriptions() = runBlocking {
        val key = ByteArray(32) { 7 }
        writeVersionThree(key)

        val database = DatabaseFile(context).open(key)
        assertEquals(listOf(budget), database.budgets().all())
        val expense = database.expenses().find("e")
        assertEquals("Coffee", expense?.name)
        assertNull(expense?.subscriptionId)
        assertTrue(database.subscriptions().all().isEmpty())
        database.close()
    }

    @Test
    fun aDeletedSubscriptionLeavesTheFileAndItsExpensesStay() = runBlocking {
        val ledger = newLedger()
        val food = ledger.categories.first().single().id
        val sub = Subscription("s", food, NAME_MARKER, null, "ILS", 5_000, "month", 1, 20_000, 0, false, 3, null, 1, 1)
        ledger.saveSubscription(sub)
        val paid = expense(ledger).copy(name = "Coffee", logo = null, subscriptionId = sub.id)
        ledger.pay(paid, sub.copy(settled = 1))
        ledger.clean()

        assertEquals(listOf(paid.id), ledger.deleteSubscription(sub.id))
        ledger.clean()

        assertTrue(ledger.allSubscriptions().isEmpty())
        assertNull(ledger.expense(paid.id)?.subscriptionId)
        assertNoFileContains(NAME_MARKER)
    }

    @Test
    fun theReminderCopyIsUnreadableOnDiskAndErasedForGood() {
        val copy = ReminderCopy(context, "test-reminders")
        val sub = Subscription("s", "", NAME_MARKER, null, "ILS", 5_000, "month", 1, 20_000, 2, false, 3, 1, 0, 0)
        // Every look at reminders without a password erases, whether or not there is anything.
        copy.erase()

        copy.write(listOf(sub))
        val file = File(context.noBackupFilesDir, "reminders")
        assertFalse(file.contains(NAME_MARKER))
        assertEquals(listOf(sub), ReminderCopy(context, "test-reminders").read())

        // A new key each time: what was copied before can't be read with this one.
        val old = file.readBytes()
        copy.write(listOf(sub))
        file.writeBytes(old)
        assertTrue(copy.read().isEmpty())

        copy.write(listOf(sub))
        copy.erase()
        assertFalse(file.exists())
        assertTrue(copy.read().isEmpty())
    }

    @Test
    fun deletedBudgetsAndAmountsLeaveTheFile() = runBlocking {
        val ledger = newLedger()
        val food = ledger.categories.first().single().id
        val trip = Budget("b", 5_000, "month", 1, 1, name = NAME_MARKER)
        ledger.saveBudget(Plan(trip, setOf(food, "other"), listOf(BudgetLimit("b", 20_000, 4_000))))
        assertEquals(Plan(trip, setOf(food, "other"), listOf(BudgetLimit("b", 20_000, 4_000))), ledger.budgets.first().single())

        ledger.forgetLimits()
        assertTrue(ledger.budgets.first().single().limits.isEmpty())

        // A deleted category drops out of what a budget counts.
        ledger.deleteCategory("other", moveTo = food)
        assertEquals(setOf(food), ledger.budgets.first().single().categories)

        ledger.deleteBudget("b")
        ledger.clean()
        assertTrue(ledger.budgets.first().isEmpty())
        assertNoFileContains(NAME_MARKER)
    }

    @Test
    fun whatIsDeletedOrReplacedInTheAppLeavesTheFile() = runBlocking {
        val ledger = newLedger()
        ledger.addImage(PICTURE_ID, picture)
        val expense = expense(ledger)
        ledger.save(expense)
        val rates = locker.database().rates()
        rates.save(Rate("USD", "ILS", expense.day, "3.7", settled = true))
        rates.save(Rate("USD", "ILS", expense.day + 1, "3.8", settled = true))
        ledger.clean()
        assertTrue(databaseFiles().any { it.contains(NAME_MARKER) })
        assertTrue(databaseFiles().any { it.contains(PICTURE_MARKER) })

        ledger.save(expense.copy(name = "Lunch"))
        ledger.clean()
        assertNoFileContains(NAME_MARKER)

        ledger.delete(expense.id)
        ledger.clean()
        assertNoFileContains(PICTURE_MARKER)
        assertNull(rates.find("USD", "ILS", expense.day))
        assertNotNull(rates.find("USD", "ILS", expense.day + 1))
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

    private val picture = PICTURE_MARKER.repeat(1_000).toByteArray()

    private suspend fun newLedger() = Ledger(locker).apply { open(listOf("Food" to "icon:restaurant")) }

    private suspend fun expense(ledger: Ledger) = Expense(
        id = Ledger.newId(),
        categoryId = ledger.categories.first().single().id,
        name = NAME_MARKER,
        logo = "image:$PICTURE_ID",
        amountMinor = 3_700,
        currency = "USD",
        originalMinor = 1_000,
        rate = "3.7",
        ratePending = false,
        day = 20_000,
        createdAt = 1,
        updatedAt = 1,
    )

    /** The database as the third version wrote it: see schemas/…/3.json. */
    private fun writeVersionThree(key: ByteArray?) = write(key, version = 3, identity = "c8a982f3f869503b2265e3a8d230cc97", row = {
        execSQL("INSERT INTO budget (id, amountMinor, period, createdAt, updatedAt) VALUES('${budget.id}', ${budget.amountMinor}, '${budget.period}', 1, 1)")
    }) {
        execSQL(
            "CREATE TABLE budget (id TEXT NOT NULL, amountMinor INTEGER NOT NULL, period TEXT NOT NULL, createdAt INTEGER NOT NULL, " +
                "updatedAt INTEGER NOT NULL, name TEXT NOT NULL DEFAULT '', firstDay INTEGER, lastDay INTEGER, " +
                "repeats INTEGER NOT NULL DEFAULT 0, carryFrom INTEGER, PRIMARY KEY(id))",
        )
        execSQL("CREATE TABLE budget_category (budgetId TEXT NOT NULL, categoryId TEXT NOT NULL, PRIMARY KEY(budgetId, categoryId))")
        execSQL("CREATE TABLE budget_limit (budgetId TEXT NOT NULL, until INTEGER NOT NULL, amountMinor INTEGER NOT NULL, PRIMARY KEY(budgetId, until))")
        execSQL(CATEGORY_TABLE)
        execSQL(EXPENSE_TABLE)
        execSQL("CREATE INDEX index_expense_day ON expense (day)")
        execSQL(IMAGE_TABLE)
        execSQL(RATE_TABLE)
        execSQL(COFFEE)
    }

    /** The database as the second version wrote it: see schemas/…/2.json. */
    private fun writeVersionTwo(key: ByteArray?) = write(key, version = 2, identity = "a6639976baa067d606d92775e8a0a016") {
        execSQL(BUDGET_TABLE)
        execSQL(CATEGORY_TABLE)
        execSQL(EXPENSE_TABLE)
        execSQL("CREATE INDEX index_expense_day ON expense (day)")
        execSQL(IMAGE_TABLE)
        execSQL(RATE_TABLE)
        execSQL(COFFEE)
    }

    /** The database as the first version of the app wrote it: see schemas/…/1.json. */
    private fun writeVersionOne(key: ByteArray?) =
        write(key, version = 1, identity = "afb7e4dca7162e02e01008ccd95d4670") { execSQL(BUDGET_TABLE) }

    /** An older database with [budget] in it, and whatever [tables] adds. */
    private fun write(
        key: ByteArray?,
        version: Int,
        identity: String,
        row: SQLiteDatabase.() -> Unit = {
            execSQL("INSERT INTO budget VALUES('${budget.id}', ${budget.amountMinor}, '${budget.period}', 1, 1)")
        },
        tables: SQLiteDatabase.() -> Unit,
    ) {
        val file = context.getDatabasePath("qashy.db").apply { parentFile?.mkdirs() }
        val passphrase = if (key == null) ByteArray(0) else "x'${key.toHex()}'".toByteArray()
        val flags = SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY
        SQLiteDatabase.openDatabase(file.path, passphrase, null, flags, null, null).use { database ->
            database.tables()
            database.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            database.execSQL("INSERT INTO room_master_table VALUES(42, '$identity')")
            database.row()
            database.version = version
        }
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
        const val BUDGET_TABLE =
            "CREATE TABLE budget (id TEXT NOT NULL, amountMinor INTEGER NOT NULL, period TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))"
        const val CATEGORY_TABLE =
            "CREATE TABLE category (id TEXT NOT NULL, name TEXT NOT NULL, logo TEXT NOT NULL, position INTEGER NOT NULL, " +
                "createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))"
        const val EXPENSE_TABLE =
            "CREATE TABLE expense (id TEXT NOT NULL, categoryId TEXT NOT NULL, name TEXT NOT NULL, logo TEXT, " +
                "amountMinor INTEGER NOT NULL, currency TEXT NOT NULL, originalMinor INTEGER NOT NULL, rate TEXT, " +
                "ratePending INTEGER NOT NULL, day INTEGER NOT NULL, createdAt INTEGER NOT NULL, " +
                "updatedAt INTEGER NOT NULL, PRIMARY KEY(id))"
        const val IMAGE_TABLE = "CREATE TABLE image (id TEXT NOT NULL, bytes BLOB NOT NULL, PRIMARY KEY(id))"
        const val RATE_TABLE =
            "CREATE TABLE rate (currency TEXT NOT NULL, home TEXT NOT NULL, day INTEGER NOT NULL, rate TEXT NOT NULL, " +
                "settled INTEGER NOT NULL, PRIMARY KEY(currency, home, day))"
        const val COFFEE = "INSERT INTO expense VALUES('e', 'c', 'Coffee', NULL, 1200, 'ILS', 1200, NULL, 0, 20000, 1, 1)"
        const val MARKER = "marker-7f3a9c1e-budget"
        const val NAME_MARKER = "marker-2b8d41f0-name"
        const val PICTURE_MARKER = "marker-c90e6a57-picture"
        const val PICTURE_ID = "picture"
    }
}
