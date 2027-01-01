package com.qashyapp.qashy.sync

import com.qashyapp.qashy.backup.category
import com.qashyapp.qashy.backup.expense
import com.qashyapp.qashy.backup.image
import com.qashyapp.qashy.backup.plan
import com.qashyapp.qashy.backup.subscription
import com.qashyapp.qashy.backup.toJson
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Change
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Member
import com.qashyapp.qashy.db.Shared
import com.qashyapp.qashy.db.Subscription
import java.util.Base64
import java.util.Currency
import org.json.JSONArray
import org.json.JSONObject

/** A record as it travels: how it stands and, unless it was deleted, what is in it. */
data class Entry(val change: Change, val record: Any?)

/** What one phone sends another: everything it came to know after some point, up to [upto]. */
data class Batch(val entries: List<Entry>, val images: List<Image>, val upto: Long)

private const val FRAME_LENGTH = 4 * 1024 * 1024

/** The batch as messages small enough to send, the last one saying so. */
fun Batch.frames(): List<JSONObject> {
    val frames = mutableListOf<JSONObject>()
    var entryList = JSONArray()
    var imageList = JSONArray()
    var length = 0
    fun close(last: Boolean) {
        frames += JSONObject().put("entries", entryList).put("images", imageList).put("upto", upto).put("last", last)
        entryList = JSONArray()
        imageList = JSONArray()
        length = 0
    }
    fun add(to: () -> JSONArray, item: JSONObject) {
        val size = item.toString().toByteArray().size
        if (length + size > FRAME_LENGTH && length > 0) close(last = false)
        to().put(item)
        length += size
    }
    images.forEach { add({ imageList }, JSONObject().put("id", it.id).put("data", base64(it.bytes))) }
    entries.forEach { add({ entryList }, it.toJson()) }
    close(last = true)
    return frames
}

/**
 * Reads messages until the last one. Anything out of place throws, before a single record has been
 * touched: a batch is taken whole or not at all.
 */
fun readBatch(next: () -> JSONObject): Batch {
    val entries = mutableListOf<Entry>()
    val images = mutableListOf<Image>()
    var total = 0L
    var frames = 0
    while (true) {
        check(++frames <= MOST_FRAMES) { "More than a phone would hold" }
        val frame = next()
        frame.getJSONArray("entries").forEachObject { entries += entry(it) }
        frame.getJSONArray("images").forEachObject {
            images += image(it)
            total += images.last().bytes.size
        }
        check(entries.size <= MOST_ENTRIES && total <= MOST_IMAGE_BYTES) { "More than a phone would hold" }
        if (frame.get("last") as Boolean) return Batch(entries, images, frame.number("upto"))
    }
}

private const val MOST_ENTRIES = 500_000
private const val MOST_IMAGE_BYTES = 256L * 1024 * 1024
private const val MOST_FRAMES = 10_000

private fun base64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

private inline fun JSONArray.forEachObject(action: (JSONObject) -> Unit) {
    for (index in 0 until length()) action(getJSONObject(index))
}

private fun JSONObject.number(key: String): Long = when (val value = get(key)) {
    is Int -> value.toLong()
    is Long -> value
    else -> error("Not a whole number")
}

private fun Entry.toJson(): JSONObject = JSONObject()
    .put("kind", change.kind)
    .put("id", change.id)
    .put("born", change.born)
    .put("number", change.number)
    .put("phone", change.phone)
    .put("deleted", change.deleted)
    .putOpt("movedTo", change.movedTo)
    .putOpt("seenBy", change.seenBy.ifEmpty { null })
    .putOpt("record", record?.let(::record))

private fun record(record: Any): JSONObject = when (record) {
    is Category -> record.toJson()
    is Expense -> record.toJson()
    is Plan -> record.toJson()
    is Subscription -> record.toJson()
    is Member -> JSONObject().put("id", record.id).put("name", record.name).put("key", base64(record.key))
        .put("guarded", record.guarded)
    is Shared -> JSONObject().put("name", record.name).put("value", record.value)
    else -> error("Not a record that is synced")
}

private fun entry(json: JSONObject): Entry {
    val kind = json.get("kind") as String
    val id = json.get("id") as String
    val deleted = json.get("deleted") as Boolean
    val change = Change(
        kind = kind,
        id = id,
        born = json.number("born"),
        number = json.number("number"),
        phone = json.get("phone") as String,
        deleted = deleted,
        // Each phone numbers what it takes in for itself.
        seq = 0,
        movedTo = if (json.isNull("movedTo")) null else json.get("movedTo") as String,
        seenBy = if (json.isNull("seenBy")) "" else json.get("seenBy") as String,
    )
    check(kind in KINDS && id.isNotEmpty()) { "Unknown record" }
    if (deleted) return Entry(change, null)
    val body = json.getJSONObject("record")
    val (record, named) = when (kind) {
        "category" -> category(body).let { it to it.id }
        "expense" -> expense(body).let { it to it.id }
        "budget" -> plan(body).let { it to it.budget.id }
        "subscription" -> subscription(body).let { it to it.id }
        "member" -> Member(
            body.get("id") as String,
            body.get("name") as String,
            Base64.getDecoder().decode(body.get("key") as String),
            body.get("guarded") as Boolean,
        ).let { it to it.id }
        else -> Shared(body.get("name") as String, body.get("value") as String).let { it to it.name }
    }
    check(named == id) { "The record is not the one named" }
    // Throws on one that doesn't exist.
    if (record is Shared && id == SHARED_CURRENCY) Currency.getInstance(record.value)
    return Entry(change, record)
}

private val KINDS = setOf("category", "expense", "budget", "subscription", "member", "shared")
