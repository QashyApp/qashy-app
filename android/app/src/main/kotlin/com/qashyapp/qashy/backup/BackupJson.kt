package com.qashyapp.qashy.backup

import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetLimit
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Subscription
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Base64
import java.util.Currency
import org.json.JSONArray
import org.json.JSONObject

/*
 * The backup as JSON, the same for any platform. spec/backup-format.md describes it, and a change
 * here is a change there. Sync sends single records in the same shapes.
 */

private const val FORMAT = "qashy-backup"
private const val VERSION = 1

fun Backup.toJson(): String = JSONObject()
    .put("format", FORMAT)
    .put("version", VERSION)
    .put("createdAt", createdAt)
    .put("settings", settings.toJson())
    .put("categories", categories.toJson { it.toJson() })
    .put("expenses", expenses.toJson { it.toJson() })
    .put("budgets", budgets.toJson { it.toJson() })
    .put("subscriptions", subscriptions.toJson { it.toJson() })
    .put("images", images.toJson { JSONObject().put("id", it.id).put("data", Base64.getEncoder().encodeToString(it.bytes)) })
    .toString()

private fun <T> List<T>.toJson(one: (T) -> Any) = JSONArray().also { array -> forEach { array.put(one(it)) } }

private fun date(day: Long) = LocalDate.ofEpochDay(day).toString()

private fun BackupSettings.toJson() = JSONObject()
    .put("currency", currency)
    .put("theme", theme.name)
    .put("accent", accent.name)
    .put("budgetLook", budgetLook.name)
    .putOpt("homeBudget", homeBudget)
    .put("preserveHistory", preserveHistory)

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
    val root = JSONObject(text)
    check(root.text("format") == FORMAT)
    val version = root.int("version")
    if (version > VERSION) throw NewerBackup()
    check(version == VERSION)

    val categories = root.list("categories") { category(it) }.unique { it.id }
    val known = categories.mapTo(HashSet()) { it.id }
    Backup(
        createdAt = root.long("createdAt"),
        settings = settings(root.getJSONObject("settings")),
        categories = categories,
        expenses = root.list("expenses") { expense(it) }.unique { it.id }.onEach { check(it.categoryId in known) },
        budgets = root.list("budgets") { plan(it) }.unique { it.budget.id },
        subscriptions = root.list("subscriptions") { subscription(it) }.unique { it.id }.onEach { check(it.categoryId in known) },
        images = root.list("images") { Image(it.text("id"), Base64.getDecoder().decode(it.text("data"))) }.unique { it.id },
    )
} catch (newer: NewerBackup) {
    throw newer
} catch (error: Exception) {
    throw BadBackup(error)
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
private fun JSONObject.amount(key: String): Long = long(key).also { check(it >= 0) }

private fun JSONObject.day(key: String): Long = LocalDate.parse(text(key)).toEpochDay()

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
)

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
    rate = json.maybe("rate") { key -> text(key).also { BigDecimal(it) } },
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
    if (budget.period == "custom") check(budget.firstDay!! <= budget.lastDay!!)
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
    every = json.int("every").also { check(it >= 1) },
    anchorDay = json.day("anchorDay"),
    settled = json.int("settled").also { check(it >= 0) },
    paused = json.flag("paused"),
    remindDays = json.maybe("remindDays") { key -> int(key).also { check(it >= 0) } },
    repeatDays = json.maybe("repeatDays") { key -> int(key).also { check(it >= 1) } },
    createdAt = json.long("createdAt"),
    updatedAt = json.long("updatedAt"),
)
