package com.qashyapp.qashy.backup

import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.HomeBlock
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.data.hexColor
import com.qashyapp.qashy.data.readColor
import com.qashyapp.qashy.data.readSavedLooks
import com.qashyapp.qashy.data.toJsonArray
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.money.MOST_MINOR
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Base64
import java.util.Currency
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/*
 * The backup as JSON, the same for any platform. spec/backup-format.md describes it, and a change
 * here is a change there. Sync sends single records in the same shapes.
 */

private const val FORMAT = "qashy-backup"
private const val VERSION = 1

// The most a value may be. Far past any real use, and small enough that the sums and dates worked
// out from them neither overflow nor run for ever.
private const val MOST_EVERY = 1200
private const val MOST_SETTLED = 100_000
private const val MOST_REMIND_DAYS = 365
internal const val MOST_PERIOD_DAYS = 36_600
// The deepest a real file reaches is five: an array, a record, an array of past amounts, an object.
private const val MOST_DEPTH = 32
private const val MOST_IMAGE_BYTES = 2 * 1024 * 1024
private val DAYS = LocalDate.of(1900, 1, 1).toEpochDay()..LocalDate.of(2200, 12, 31).toEpochDay()

fun Backup.toJson(): String = ByteArrayOutputStream().also { writeJson(it) }.toString("UTF-8")

/** The same as [toJson], straight into [out] in UTF-8, one record at a time. */
fun Backup.writeJson(out: OutputStream) {
    val writer = out.writer()
    fun <T> array(name: String, list: List<T>, one: (T) -> JSONObject) {
        writer.write(",\"$name\":[")
        list.forEachIndexed { index, item ->
            if (index > 0) writer.write(",")
            writer.write(one(item).toString())
        }
        writer.write("]")
    }
    val head = JSONObject().put("format", FORMAT).put("version", VERSION).put("createdAt", createdAt)
        .put("settings", settings.toJson()).toString()
    // The head without its closing brace, for the arrays to go in.
    writer.write(head.dropLast(1))
    array("categories", categories) { it.toJson() }
    array("expenses", expenses) { it.toJson() }
    array("budgets", budgets) { it.toJson() }
    array("subscriptions", subscriptions) { it.toJson() }
    array("images", images) { JSONObject().put("id", it.id).put("data", Base64.getEncoder().encodeToString(it.bytes)) }
    writer.write("}")
    writer.flush()
}

private fun <T> List<T>.toJson(one: (T) -> Any) = JSONArray().also { array -> forEach { array.put(one(it)) } }

private fun date(day: Long) = LocalDate.ofEpochDay(day).toString()

private fun BackupSettings.toJson() = JSONObject()
    .put("currency", currency)
    .put("theme", theme.name)
    .put("accent", accent.name)
    .putOpt("customAccent", customAccent?.let(::hexColor))
    .putOpt("customBackground", customBackground?.let(::hexColor))
    .put("budgetLook", budgetLook.name)
    .putOpt("homeBudget", homeBudget)
    .put("preserveHistory", preserveHistory)
    .putOpt("look", look.takeIf { it != BackupLook() }?.toJson())
    .putOpt("savedLooks", savedLooks?.toJsonArray())
    .putOpt("startTab", startTab?.name)

internal fun Category.toJson() = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("logo", logo)
    .put("position", position)
    .put("createdAt", createdAt)
    .put("updatedAt", updatedAt)

internal fun Expense.toJson() = JSONObject()
    .put("id", id)
    .put("categoryId", categoryId)
    .put("name", name)
    .putOpt("logo", logo)
    .put("amountMinor", amountMinor)
    .put("currency", currency)
    .put("originalMinor", originalMinor)
    .putOpt("rate", rate)
    .put("ratePending", ratePending)
    .put("day", date(day))
    .put("createdAt", createdAt)
    .put("updatedAt", updatedAt)
    .putOpt("subscriptionId", subscriptionId)

internal fun Plan.toJson() = JSONObject()
    .put("id", budget.id)
    .put("name", budget.name)
    .put("amountMinor", budget.amountMinor)
    .put("period", budget.period)
    .putOpt("firstDay", budget.firstDay?.let(::date))
    .putOpt("lastDay", budget.lastDay?.let(::date))
    .put("repeats", budget.repeats)
    .putOpt("carryFrom", budget.carryFrom?.let(::date))
    .put("createdAt", budget.createdAt)
    .put("updatedAt", budget.updatedAt)
    .put("categories", categories.sorted().toJson { it })
    .put("pastAmounts", limits.toJson { JSONObject().put("until", date(it.until)).put("amountMinor", it.amountMinor) })

internal fun Subscription.toJson() = JSONObject()
    .put("id", id)
    .put("categoryId", categoryId)
    .put("name", name)
    .putOpt("logo", logo)
    .put("currency", currency)
    .put("priceMinor", priceMinor)
    .put("unit", unit)
    .put("every", every)
    .put("anchorDay", date(anchorDay))
    .put("settled", settled)
    .put("paused", paused)
    .putOpt("remindDays", remindDays)
    .putOpt("repeatDays", repeatDays)
    .put("createdAt", createdAt)
    .put("updatedAt", updatedAt)

/** Reads a whole backup or none of it: anything missing or out of place is [BadBackup]. */
fun backupFromJson(text: String): Backup = try {
    val readCategories = mutableListOf<Category>()
    val readExpenses = mutableListOf<Expense>()
    val readBudgets = mutableListOf<Plan>()
    val readSubscriptions = mutableListOf<Subscription>()
    val readImages = mutableListOf<Image>()
    val root = walk(
        text,
        mapOf(
            "categories" to { it -> readCategories += category(it) },
            "expenses" to { it -> readExpenses += expense(it) },
            "budgets" to { it -> readBudgets += plan(it) },
            "subscriptions" to { it -> readSubscriptions += subscription(it) },
            "images" to { it -> readImages += image(it) },
        ),
    )
    check(root.text("format") == FORMAT)
    check(root.int("version") == VERSION)

    val categories = readCategories.unique { it.id }
    val known = categories.mapTo(HashSet()) { it.id }
    val subscriptions = readSubscriptions.unique { it.id }.onEach { check(it.categoryId in known) }
    val paying = subscriptions.mapTo(HashSet()) { it.id }
    Backup(
        createdAt = root.long("createdAt"),
        settings = settings(root.getJSONObject("settings")),
        categories = categories,
        expenses = readExpenses.unique { it.id }.onEach { check(it.categoryId in known) }
            // A link to a subscription that isn't there is one to a deleted one.
            .map { if (it.subscriptionId.isNullOrEmpty() || it.subscriptionId in paying) it else it.copy(subscriptionId = "") },
        // A budget stops counting a category that is gone, as when one is deleted.
        budgets = readBudgets.unique { it.budget.id }
            .map { it.copy(categories = it.categories.filterTo(HashSet()) { id -> id in known }) },
        subscriptions = subscriptions,
        images = readImages.unique { it.id },
    )
} catch (newer: NewerBackup) {
    throw newer
} catch (error: Exception) {
    throw BadBackup(error)
}

/**
 * The file's top object, with the entries of each array in [arrays] handed over one at a time and
 * let go, so that a large file is never held as one tree. Those arrays must all be there.
 */
private fun walk(text: String, arrays: Map<String, (JSONObject) -> Unit>): JSONObject {
    val tokens = JSONTokener(text)
    val root = JSONObject()
    val seen = mutableSetOf<String>()

    check(tokens.nextClean() == '{')
    if (tokens.begins('}')) {
        do {
            val key = tokens.readKey()
            check(tokens.nextClean() == ':' && seen.add(key))
            val each = arrays[key]
            if (each == null) {
                root.put(key, tokens.value(2))
                // Said at once: a newer file's records need not read at all.
                if (key == "version" && root.int(key) > VERSION) throw NewerBackup()
            } else {
                check(tokens.nextClean() == '[')
                if (tokens.begins(']')) {
                    do each(tokens.value(3) as JSONObject) while (tokens.more(']'))
                }
            }
        } while (tokens.more('}'))
    }
    check(seen.containsAll(arrays.keys))
    check(tokens.nextClean() == '\u0000')
    return root
}

private fun JSONTokener.more(end: Char): Boolean = nextClean().let { mark ->
    check(mark == ',' || mark == end)
    mark == ','
}

/** False for a list with nothing in it. */
private fun JSONTokener.begins(end: Char): Boolean {
    val mark = nextClean()
    if (mark == '\u0000') return true
    return (mark != end).also { if (it) back() }
}

/** A key must be a quoted string before it is read, so it can never recurse into a value. */
private fun JSONTokener.readKey(): String {
    val quote = nextClean()
    check(quote == '"' || quote == '\'')
    return nextString(quote)
}

/**
 * Reads one value, checking depth and duplicate keys itself rather than leaving nested objects to
 * the platform's JSON library, which differs by Android version.
 */
private fun JSONTokener.value(depth: Int): Any? {
    val mark = nextClean()
    return when (mark) {
        '{' -> {
            check(depth <= MOST_DEPTH)
            val keys = mutableSetOf<String>()
            val result = JSONObject()
            if (begins('}')) {
                do {
                    val key = readKey()
                    check(nextClean() == ':' && keys.add(key))
                    result.put(key, value(depth + 1))
                } while (more('}'))
            }
            result
        }
        '[' -> {
            check(depth <= MOST_DEPTH)
            val result = JSONArray()
            if (begins(']')) {
                do {
                    result.put(value(depth + 1))
                } while (more(']'))
            }
            result
        }
        '"', '\'' -> nextString(mark)
        else -> {
            check(mark != '\u0000' && mark != '}' && mark != ']' && mark != ',' && mark != ':')
            back()
            nextValue()
        }
    }
}

private fun <T> JSONObject.list(key: String, one: (JSONObject) -> T): List<T> =
    getJSONArray(key).let { array -> List(array.length()) { one(array.getJSONObject(it)) } }

private fun <T> List<T>.unique(id: (T) -> String): List<T> =
    onEach { check(id(it).isNotBlank()) }.also { check(it.distinctBy(id).size == it.size) }

// Values are checked by type: the JSON library would otherwise turn one kind into another.
private fun JSONObject.text(key: String): String = get(key) as String

private fun JSONObject.flag(key: String): Boolean = get(key) as Boolean

private fun JSONObject.long(key: String): Long = when (val value = get(key)) {
    is Int -> value.toLong()
    is Long -> value
    else -> error("Not a whole number")
}

private fun JSONObject.int(key: String): Int = Math.toIntExact(long(key))

/** An amount of money, which is never below zero. */
private fun JSONObject.amount(key: String): Long = long(key).also { check(it in 0..MOST_MINOR) }

private fun JSONObject.day(key: String): Long = LocalDate.parse(text(key)).toEpochDay().also { check(it in DAYS) }

private fun JSONObject.count(key: String, range: IntRange): Int = int(key).also { check(it in range) }

private fun JSONObject.rate(key: String): String = text(key).also {
    val rate = BigDecimal(it)
    // A number with a huge exponent would take all the memory there is to write out.
    check(rate.signum() > 0 && rate.precision() <= 40 && rate.scale() in -20..40)
}

private fun <T> JSONObject.maybe(key: String, read: JSONObject.(String) -> T): T? = if (isNull(key)) null else read(key)

private fun JSONObject.currency(key: String): String = text(key).also { Currency.getInstance(it) }

private fun JSONObject.logo(key: String): String =
    text(key).also { check(it.startsWith("icon:") || it.startsWith("logo:") || it.startsWith("image:")) }

private fun settings(json: JSONObject) = BackupSettings(
    currency = json.currency("currency"),
    theme = enumValueOf<ThemeMode>(json.text("theme")),
    accent = enumValueOf<Accent>(json.text("accent")),
    budgetLook = enumValueOf<BudgetLook>(json.text("budgetLook")),
    homeBudget = json.maybe("homeBudget") { text(it) },
    preserveHistory = json.flag("preserveHistory"),
    look = json.maybe("look") { readBackupLook(getJSONObject(it)) } ?: BackupLook(),
    savedLooks = json.optJSONArray("savedLooks")?.let(::readSavedLooks),
    customAccent = readColor(json.opt("customAccent")),
    customBackground = readColor(json.opt("customBackground")),
    startTab = json.choice("startTab"),
)

/**
 * A choice that is missing, or that only a newer Qashy knows, is left unsaid: a look is never worth
 * refusing a backup over.
 */
internal fun readBackupLook(json: JSONObject) = BackupLook(
    corners = json.choice("corners"),
    spacing = json.choice("spacing"),
    bar = json.choice("bar"),
    plus = json.choice("plus"),
    names = json.opt("names") as? Boolean,
    expenseLeft = json.choice("expenseLeft"),
    expenseRight = json.choice("expenseRight"),
    budgetLeft = json.choice("budgetLeft"),
    budgetRight = json.choice("budgetRight"),
    subLeft = json.choice("subLeft"),
    subRight = json.choice("subRight"),
    homeOrder = json.choices("homeOrder"),
    homeHidden = json.choices<HomeBlock>("homeHidden")?.toSet(),
    style = json.choice("style"),
    clarity = json.choice("clarity"),
    bend = json.choice("bend"),
    ground = json.choice("ground"),
    letters = json.choice("letters"),
    edges = json.choice("edges"),
)

private inline fun <reified T : Enum<T>> JSONObject.choice(key: String): T? = enumValues<T>().firstOrNull { it.name == opt(key) }

/** The names in the list at [key] that this Qashy knows. Null when there is no list there. */
private inline fun <reified T : Enum<T>> JSONObject.choices(key: String): List<T>? = optJSONArray(key)?.let { names ->
    (0 until names.length()).mapNotNull { index -> enumValues<T>().firstOrNull { it.name == names.opt(index) } }
}

internal fun BackupLook.toJson() = JSONObject()
    .putOpt("corners", corners?.name)
    .putOpt("spacing", spacing?.name)
    .putOpt("bar", bar?.name)
    .putOpt("plus", plus?.name)
    .putOpt("names", names)
    .putOpt("expenseLeft", expenseLeft?.name)
    .putOpt("expenseRight", expenseRight?.name)
    .putOpt("budgetLeft", budgetLeft?.name)
    .putOpt("budgetRight", budgetRight?.name)
    .putOpt("subLeft", subLeft?.name)
    .putOpt("subRight", subRight?.name)
    .putOpt("homeOrder", homeOrder?.let { list -> JSONArray(list.map { it.name }) })
    .putOpt("homeHidden", homeHidden?.let { set -> JSONArray(set.map { it.name }) })
    .putOpt("style", style?.name)
    .putOpt("clarity", clarity?.name)
    .putOpt("bend", bend?.name)
    .putOpt("ground", ground?.name)
    .putOpt("letters", letters?.name)
    .putOpt("edges", edges?.name)

internal fun category(json: JSONObject) = Category(
    id = json.text("id"),
    name = json.text("name"),
    logo = json.logo("logo"),
    position = json.int("position"),
    createdAt = json.long("createdAt"),
    updatedAt = json.long("updatedAt"),
)

internal fun expense(json: JSONObject) = Expense(
    id = json.text("id"),
    categoryId = json.text("categoryId"),
    name = json.text("name"),
    logo = json.maybe("logo") { logo(it) },
    amountMinor = json.amount("amountMinor"),
    currency = json.currency("currency"),
    originalMinor = json.amount("originalMinor"),
    rate = json.maybe("rate") { rate(it) },
    ratePending = json.flag("ratePending"),
    day = json.day("day"),
    createdAt = json.long("createdAt"),
    updatedAt = json.long("updatedAt"),
    subscriptionId = json.maybe("subscriptionId") { text(it) },
)

internal fun plan(json: JSONObject): Plan {
    val id = json.text("id")
    val budget = Budget(
        id = id,
        name = json.text("name"),
        amountMinor = json.amount("amountMinor"),
        period = json.text("period").also { check(it == "week" || it == "month" || it == "custom") },
        firstDay = json.maybe("firstDay") { day(it) },
        lastDay = json.maybe("lastDay") { day(it) },
        repeats = json.flag("repeats"),
        carryFrom = json.maybe("carryFrom") { day(it) },
        createdAt = json.long("createdAt"),
        updatedAt = json.long("updatedAt"),
    )
    if (budget.period == "custom") check(budget.lastDay!! - budget.firstDay!! in 0..<MOST_PERIOD_DAYS)
    val categories = json.getJSONArray("categories").let { array -> List(array.length()) { array.get(it) as String } }
    val limits = json.list("pastAmounts") { BudgetLimit(id, it.day("until"), it.amount("amountMinor")) }
    check(limits.distinctBy { it.until }.size == limits.size)
    return Plan(budget, categories.toSet(), limits)
}

internal fun subscription(json: JSONObject) = Subscription(
    id = json.text("id"),
    categoryId = json.text("categoryId"),
    name = json.text("name"),
    logo = json.maybe("logo") { logo(it) },
    currency = json.currency("currency"),
    priceMinor = json.amount("priceMinor"),
    unit = json.text("unit").also { check(it == "week" || it == "month") },
    every = json.count("every", 1..MOST_EVERY),
    anchorDay = json.day("anchorDay"),
    settled = json.count("settled", 0..MOST_SETTLED),
    paused = json.flag("paused"),
    remindDays = json.maybe("remindDays") { count(it, 0..MOST_REMIND_DAYS) },
    repeatDays = json.maybe("repeatDays") { count(it, 1..MOST_REMIND_DAYS) },
    createdAt = json.long("createdAt"),
    updatedAt = json.long("updatedAt"),
)

internal fun image(json: JSONObject): Image {
    val bytes = Base64.getDecoder().decode(json.text("data"))
    check(bytes.size <= MOST_IMAGE_BYTES)
    return Image(json.text("id"), bytes)
}

/** A restore's settings as the database keeps them until they are written. */
internal fun Restoring.toJson(): String = JSONObject()
    .put("settings", settings.toJson())
    .putOpt(
        "lock",
        lock?.let {
            JSONObject().put("biometric", it.biometricLock).put("reminders", it.lockedReminders).put("widgets", it.lockedWidgets)
        },
    )
    .toString()

internal fun restoringFromJson(text: String): Restoring {
    val root = JSONObject(text)
    val lock = root.optJSONObject("lock")
    return Restoring(
        settings(root.getJSONObject("settings")),
        lock?.let { LockChoices(it.flag("biometric"), it.flag("reminders"), it.flag("widgets")) },
    )
}
