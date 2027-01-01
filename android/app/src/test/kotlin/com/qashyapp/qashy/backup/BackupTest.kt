package com.qashyapp.qashy.backup

import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Ground
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BarStyle
import com.qashyapp.qashy.data.Bend
import com.qashyapp.qashy.data.Clarity
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Corners
import com.qashyapp.qashy.data.Edges
import com.qashyapp.qashy.data.Letters
import com.qashyapp.qashy.data.HomeBlock
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.PlusPlace
import com.qashyapp.qashy.data.SavedLook
import com.qashyapp.qashy.data.Spacing
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.Swipe
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.db.uncategorized
import com.qashyapp.qashy.lock.HashCost
import java.security.MessageDigest
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private val groceries = Category("c1", "Groceries", "icon:cart", 0, 10, 11)

private val coffee = Expense(
    id = "e1",
    categoryId = "c1",
    name = "Coffee, \"large\"",
    logo = "image:i1",
    amountMinor = 1250,
    currency = "USD",
    originalMinor = 340,
    rate = "3.6765",
    ratePending = false,
    day = 20_813,
    createdAt = 20,
    updatedAt = 21,
    subscriptionId = "s1",
)

private val plain = Expense("e2", "c1", "", null, 500, "ILS", 500, null, false, 20_812, 30, 30)

private val backup = Backup(
    createdAt = 1_798_000_000_000,
    settings = BackupSettings("ILS", ThemeMode.Light, Accent.Jade, BudgetLook.Days, "b1", preserveHistory = false),
    categories = listOf(groceries),
    expenses = listOf(plain, coffee),
    budgets = listOf(
        Plan(
            Budget("b1", 300_000, "custom", 1, 2, "Trip", 20_800, 20_820, repeats = true, carryFrom = 20_801),
            setOf("c1"),
            listOf(BudgetLimit("b1", 20_805, 250_000)),
        ),
        Plan(Budget("b2", 100, "month", 3, 4)),
    ),
    subscriptions = listOf(
        Subscription("s1", "c1", "Netflix", null, "ILS", 5000, "month", 12, 20_820, 2, true, 3, null, 5, 6),
    ),
    images = listOf(Image("i1", byteArrayOf(0, 1, -1, 127))),
)

/** Argon2 only runs on Android, so a fast stand-in takes its place here. */
private val files = BackupFile({ password, salt, cost ->
    MessageDigest.getInstance("SHA-256").run {
        update(salt)
        update(cost.memoryKib.toString().toByteArray())
        digest(password)
    }
})

/** Images hold bytes, which data classes compare by identity, so the text is compared instead. */
private fun assertSame(expected: Backup, actual: Backup) {
    assertEquals(expected.copy(images = emptyList()), actual.copy(images = emptyList()))
    assertEquals(expected.images.map { it.id }, actual.images.map { it.id })
    expected.images.zip(actual.images).forEach { (a, b) -> assertArrayEquals(a.bytes, b.bytes) }
}

private fun changed(change: JSONObject.() -> Unit) = JSONObject(backup.toJson()).apply(change).toString()

private fun JSONObject.first(key: String) = getJSONArray(key).getJSONObject(0)

class BackupTest {

    @Test
    fun `everything comes back as it was`() {
        assertSame(backup, backupFromJson(backup.toJson()))
    }

    @Test
    fun `the newer themes and accents come back`() {
        for (accent in listOf(Accent.Sand, Accent.Wallpaper)) {
            val chosen = backup.copy(settings = backup.settings.copy(theme = ThemeMode.System, accent = accent))
            assertSame(chosen, backupFromJson(chosen.toJson()))
        }
    }

    @Test
    fun `the chosen look comes back`() {
        val look = BackupLook(
            Corners.Sharp, Spacing.Compact, BarStyle.Pill, PlusPlace.Middle, false,
            Swipe.Duplicate, Swipe.Off, Swipe.Own, Swipe.Edit, Swipe.Delete, Swipe.Duplicate,
            listOf(
                HomeBlock.Categories, HomeBlock.Budget, HomeBlock.Expenses,
                HomeBlock.Due, HomeBlock.Budgets, HomeBlock.Upcoming,
            ),
            setOf(HomeBlock.Due),
            Style.Glass, Clarity.Tinted, Bend.High, Ground.Night, Letters.Follow, Edges.Faint,
        )
        val shaped = backup.copy(settings = backup.settings.copy(look = look))
        assertSame(shaped, backupFromJson(shaped.toJson()))
        val restoring = Restoring(shaped.settings)
        assertEquals(restoring, restoringFromJson(restoring.toJson()))
    }

    @Test
    fun `saved looks come back, as does having none of them`() {
        val saved = listOf(
            SavedLook("1", "Evening", ThemeMode.Light, Accent.Rose, BudgetLook.Tank, Look(Corners.Sharp, style = Style.Glass, letters = Letters.Follow, edges = Edges.Bright)),
            SavedLook("2", "Work, \"calm\"", ThemeMode.System, Accent.Wallpaper, BudgetLook.Days, Look(names = false)),
        )
        for (looks in listOf(saved, emptyList())) {
            val carried = backup.copy(settings = backup.settings.copy(savedLooks = looks))
            assertSame(carried, backupFromJson(carried.toJson()))
            val restoring = Restoring(carried.settings)
            assertEquals(restoring, restoringFromJson(restoring.toJson()))
        }
    }

    @Test
    fun `a backup from before there were saved looks leaves the phone's own`() {
        assertFalse(JSONObject(backup.toJson()).getJSONObject("settings").has("savedLooks"))
        assertNull(backupFromJson(backup.toJson()).settings.savedLooks)
        assertNull(backupFromJson(changed { getJSONObject("settings").put("savedLooks", "Evening") }).settings.savedLooks)
    }

    @Test
    fun `a saved look it can't name is passed over, and an unknown choice is the plain one`() {
        val looks = JSONArray()
            .put(JSONObject().put("id", "1").put("name", "Evening").put("accent", "Neon").put("corners", "Sharp"))
            .put(JSONObject().put("id", "2"))
            .put(JSONObject().put("name", "No id"))
            .put("not a look")
            .put(JSONObject().put("id", "1").put("name", "The same one again"))
            .put(JSONObject().put("id", "3").put("name", "  A name far longer than the field takes  "))
        val read = backupFromJson(changed { getJSONObject("settings").put("savedLooks", looks) }).settings.savedLooks!!
        assertEquals(SavedLook("1", "Evening", ThemeMode.Dark, Accent.Blue, BudgetLook.Ring, Look(Corners.Sharp)), read[0])
        assertEquals(listOf("1", "3"), read.map { it.id })
        assertEquals("A name far longer than t", read[1].name)
    }

    @Test
    fun `colors picked by hand come back, and anything else is no color`() {
        val own = SavedLook(
            "1", "Mine", ThemeMode.Dark, Accent.Blue, BudgetLook.Ring,
            Look(style = Style.Glass, ground = Ground.Night),
            customAccent = 0x00A1B2, customBackground = 0x702A7E,
        )
        val carried = backup.copy(
            settings = backup.settings.copy(customAccent = 0x0F0F0F, customBackground = 0, savedLooks = listOf(own)),
        )
        assertSame(carried, backupFromJson(carried.toJson()))
        val restoring = Restoring(carried.settings)
        assertEquals(restoring, restoringFromJson(restoring.toJson()))
        for (wrong in listOf("teal", "#12345", "#1234567", "#-12345", "#+12345", 5)) {
            val read = backupFromJson(changed { getJSONObject("settings").put("customAccent", wrong) }).settings
            assertNull("$wrong", read.customAccent)
        }
    }

    @Test
    fun `a backup from before there were looks says nothing of them`() {
        assertFalse(JSONObject(backup.toJson()).getJSONObject("settings").has("look"))
        assertEquals(BackupLook(), backupFromJson(backup.toJson()).settings.look)
    }

    @Test
    fun `a choice that is missing or unknown leaves the phone's own`() {
        fun read(look: JSONObject) = backupFromJson(changed { getJSONObject("settings").put("look", look) }).settings.look
        val newer = read(JSONObject().put("corners", "Squircle").put("spacing", "Compact").put("names", "no").put("home", "Calendar"))
        assertEquals(BackupLook(spacing = Spacing.Compact), newer)
        assertEquals(BackupLook(), read(JSONObject()))
        assertEquals(Look(Corners.Soft, Spacing.Compact), newer.over(Look(Corners.Soft, Spacing.Roomy)))
    }

    @Test
    fun `Home's blocks come back, with any a backup says nothing of in their usual places`() {
        fun read(look: JSONObject) = backupFromJson(changed { getJSONObject("settings").put("look", look) }).settings.look
        val said = read(
            JSONObject()
                .put("homeOrder", JSONArray(listOf("Expenses", "Calendar", "Budget", "Budget")))
                .put("homeHidden", JSONArray()),
        )
        // The one it has twice counts once, the unknown one not at all, and the rest take their places.
        assertEquals(
            listOf(
                HomeBlock.Expenses, HomeBlock.Due, HomeBlock.Upcoming,
                HomeBlock.Categories, HomeBlock.Budgets, HomeBlock.Budget,
            ),
            said.over(Look()).home.order,
        )
        // What it has nothing on stays as it was: up stays up, and put away stays away.
        assertEquals(setOf(HomeBlock.Upcoming, HomeBlock.Categories, HomeBlock.Budgets), said.over(Look()).home.hidden)
        // What is no list says nothing.
        assertEquals(BackupLook(), read(JSONObject().put("homeOrder", "Budget").put("homeHidden", 3)))
    }

    @Test
    fun `only the swipes a backup says change, and an expense takes none it can't do`() {
        val mine = Look(budgets = Swipes(Swipe.Off, Swipe.Edit), subs = Swipes(Swipe.Duplicate, Swipe.Off))
        val said = BackupLook(expenseLeft = Swipe.Own, expenseRight = Swipe.Duplicate, subRight = Swipe.Own)
        assertEquals(
            mine.copy(
                expenses = Swipes(Swipe.Delete, Swipe.Duplicate),
                subs = Swipes(Swipe.Duplicate, Swipe.Own),
            ),
            said.over(mine),
        )
    }

    @Test
    fun `an unprotected file is the JSON itself`() {
        val file = files.write(backup, null)
        assertFalse(files.isProtected(file))
        assertEquals("qashy-backup", JSONObject(file.decodeToString()).getString("format"))
        assertSame(backup, files.read(file, null)!!)
    }

    @Test
    fun `a protected file opens with its password and shows nothing without`() {
        val file = files.write(backup, "maple river 42")
        assertTrue(files.isProtected(file))
        assertFalse(file.decodeToString().contains("Netflix"))
        assertNull(files.read(file, null))
        assertNull(files.read(file, "maple river 43"))
        assertSame(backup, files.read(file, "maple river 42")!!)
    }

    @Test
    fun `the same letters typed another way still open it`() {
        val file = files.write(backup, "caf\u00e9 river 42")
        assertSame(backup, files.read(file, "cafe\u0301 river 42")!!)
    }

    @Test
    fun `a changed byte anywhere keeps it shut`() {
        val file = files.write(backup, "maple river 42")
        // The salt, the nonce and the data.
        for (at in listOf(22, 40, file.size - 1)) {
            val damaged = file.copyOf().also { it[at] = (it[at] + 1).toByte() }
            assertNull(files.read(damaged, "maple river 42"))
        }
    }

    @Test
    fun `a file asking for too much memory is refused`() {
        val file = files.write(backup, "maple river 42", HashCost(memoryKib = 512 * 1024))
        assertThrows(BadBackup::class.java) { files.read(file, "maple river 42") }
    }

    @Test
    fun `a protected file cut off before its tag is damaged, not a wrong password`() {
        val file = files.write(backup, "maple river 42")
        for (size in 49..63) {
            assertThrows("size $size", BadBackup::class.java) {
                files.read(file.copyOf(size), "maple river 42")
            }
        }
    }

    @Test
    fun `other files and cut off ones are refused`() {
        for (file in listOf("", "Date,Name", "{}", "{\"format\":\"other\"}", "QASHYBK1")) {
            val bytes = file.toByteArray()
            if (files.isProtected(bytes)) {
                assertThrows(BadBackup::class.java) { files.read(bytes, "maple river 42") }
            } else {
                assertThrows(BadBackup::class.java) { files.read(bytes, null) }
            }
        }
        val whole = backup.toJson()
        assertThrows(BadBackup::class.java) { backupFromJson(whole.dropLast(20)) }
    }

    @Test
    fun `a newer backup says so`() {
        assertThrows(NewerBackup::class.java) { backupFromJson(changed { put("version", 2) }) }
    }

    @Test
    fun `nested deeper than any real file is refused`() {
        val deep = "[".repeat(100) + "null" + "]".repeat(100)
        val text = backup.toJson().replaceFirst("{", "{\"extra\":$deep,")
        assertThrows(BadBackup::class.java) { backupFromJson(text) }
    }

    @Test
    fun `a key must start with a quote`() {
        val text = backup.toJson()
        assertThrows(BadBackup::class.java) {
            backupFromJson(text.replaceFirst("\"format\":", "format:"))
        }
        assertThrows(BadBackup::class.java) {
            backupFromJson(text.replaceFirst("\"theme\":\"Light\"", "theme:\"Light\""))
        }
        val nestedKey = "[".repeat(100_000) + "]".repeat(100_000)
        assertThrows(BadBackup::class.java) { backupFromJson("{\"settings\":{$nestedKey}}") }
    }

    @Test
    fun `a repeated key in a nested object and anything after the file are refused`() {
        val text = backup.toJson()
        assertThrows(BadBackup::class.java) {
            backupFromJson(text.replaceFirst("\"theme\":\"Light\"", "\"theme\":\"Dark\",\"theme\":\"Light\""))
        }
        assertThrows(BadBackup::class.java) {
            backupFromJson(text.replaceFirst("\"amountMinor\":500", "\"amountMinor\":500,\"amountMinor\":501"))
        }
        assertThrows(BadBackup::class.java) { backupFromJson("$text {}") }
        assertThrows(BadBackup::class.java) { backupFromJson("${text}trailing") }
    }

    @Test
    fun `one bad value refuses the whole backup`() {
        val bad = listOf(
            changed { first("expenses").put("amountMinor", "1250") },
            changed { first("expenses").put("amountMinor", 12.5) },
            changed { first("expenses").put("amountMinor", -1) },
            changed { first("expenses").put("day", "26/12/2026") },
            changed { first("expenses").put("currency", "shekels") },
            changed { first("expenses").put("categoryId", "gone") },
            changed { first("expenses").remove("ratePending") },
            changed { first("expenses").put("id", "e1"); getJSONArray("expenses").getJSONObject(1).put("id", "e1") },
            changed { first("budgets").put("period", "year") },
            changed { first("budgets").remove("firstDay") },
            changed { first("subscriptions").put("every", 0) },
            changed { getJSONObject("settings").put("theme", "Sepia") },
            changed { getJSONObject("settings").put("look", "Sharp") },
            changed { remove("images") },
            changed { first("expenses").put("amountMinor", Long.MAX_VALUE) },
            changed { first("expenses").put("day", "1899-12-31") },
            changed { first("expenses").put("day", "+999999999-12-31") },
            changed { getJSONArray("expenses").getJSONObject(1).put("rate", "1e999999999") },
            changed { getJSONArray("expenses").getJSONObject(1).put("rate", "-3") },
            changed { first("expenses").put("currency", "XYZ") },
            changed { first("subscriptions").put("every", 2_000_000_000) },
            changed { first("subscriptions").put("settled", 100_001) },
            changed { first("subscriptions").put("remindDays", 2_000_000) },
            changed { first("subscriptions").put("repeatDays", 0) },
            changed { first("budgets").put("firstDay", "1900-01-01").put("lastDay", "2200-12-31") },
            changed { first("budgets").put("lastDay", "2000-01-01") },
            changed { first("images").put("data", Base64.getEncoder().encodeToString(ByteArray(2 * 1024 * 1024 + 1))) },
            backup.toJson().replaceFirst("\"version\":1", "\"version\":1,\"version\":1"),
            backup.toJson().replace("\"images\":[", "\"images\":[,"),
        )
        bad.forEachIndexed { index, text ->
            assertThrows("case $index", BadBackup::class.java) { backupFromJson(text) }
        }
    }

    @Test
    fun `the spreadsheet lists expenses oldest first`() {
        val text = spreadsheet(backup.expenses.reversed(), backup.categories, "ILS").decodeToString()
        assertEquals(
            "\uFEFFDate,Name,Category,Amount,Currency,Original amount,Original currency,Rate\r\n" +
                "2026-12-25,,Groceries,5.00,ILS,5.00,ILS,\r\n" +
                "2026-12-26,\"Coffee, \"\"large\"\"\",Groceries,12.50,ILS,3.40,USD,3.6765\r\n",
            text,
        )
    }

    @Test
    fun `the spreadsheet leaves an amount empty until there is a rate`() {
        val waiting = plain.copy(amountMinor = 0, currency = "USD", originalMinor = 340, ratePending = true)
        val row = spreadsheet(listOf(waiting), backup.categories, "ILS").decodeToString().trim().lines()[1]
        assertEquals("2026-12-25,,Groceries,,ILS,3.40,USD,", row)
    }

    @Test
    fun `a name can't become a spreadsheet formula`() {
        val named = listOf("=1+1", "+972", "-5", "@all").mapIndexed { at, name -> plain.copy(id = "$at", name = name) }
        val names = spreadsheet(named, backup.categories, "ILS").decodeToString()
            .trim().lines().drop(1).map { it.split(",")[1] }
        assertEquals(listOf("'=1+1", "'+972", "'-5", "'@all"), names)
    }

    @Test
    fun `a link to something gone is let go of rather than refused`() {
        val read = backupFromJson(
            changed {
                getJSONArray("expenses").getJSONObject(1).put("subscriptionId", "gone")
                first("budgets").put("categories", JSONArray().put("c1").put("gone"))
            },
        )
        assertEquals("", read.expenses.first { it.id == "e1" }.subscriptionId)
        assertEquals(setOf("c1"), read.budgets.first { it.budget.id == "b1" }.categories)
    }

    @Test
    fun `a subscription may have no name logo or category`() {
        val unnamed = Subscription(
            "s2", UNCATEGORIZED, "", null, "ILS", 500, "month", 1, 20_820, 0, false, 3, null, 5, 6,
        )
        val carried = backup.copy(categories = backup.categories + uncategorized, subscriptions = listOf(unnamed) + backup.subscriptions)
        val entry = JSONObject(carried.toJson()).first("subscriptions")
        assertEquals("", entry.getString("name"))
        assertFalse(entry.has("logo"))
        assertEquals(UNCATEGORIZED, entry.getString("categoryId"))
        assertSame(carried, backupFromJson(carried.toJson()))
    }

    @Test
    fun `a file written by hand reads the same however it is laid out`() {
        assertSame(backup, backupFromJson(JSONObject(backup.toJson()).toString(2)))
        val empty = backup.copy(expenses = emptyList(), budgets = emptyList(), subscriptions = emptyList(), images = emptyList())
        assertSame(empty, backupFromJson(empty.toJson()))
    }

    @Test
    fun `a long history goes through whole`() {
        val many = backup.copy(expenses = List(36_500) { plain.copy(id = "e$it", name = "Expense \"$it\", [and] {more}") })
        assertSame(many, files.read(files.write(many, "maple river 42"), "maple river 42")!!)
    }

    @Test
    fun `nothing larger than can be read back is written`() {
        // The same picture over and over, so that the test itself needs little memory.
        val picture = ByteArray(2 * 1024 * 1024)
        fun holding(pictures: Int) = backup.copy(images = List(pictures) { Image("i$it", picture) })

        assertTrue(files.write(holding(23), null).size <= MOST_BACKUP_BYTES)
        for (password in listOf(null, "maple river 42")) {
            assertThrows(BackupTooLarge::class.java) { files.write(holding(25), password) }
        }
    }

    @Test
    fun `what a cut off restore still has to write reads back`() {
        for (lock in listOf(null, LockChoices(biometricLock = true, lockedReminders = false, lockedWidgets = true))) {
            val restoring = Restoring(backup.settings, lock)
            assertEquals(restoring, restoringFromJson(restoring.toJson()))
        }
    }
}
