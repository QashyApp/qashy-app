package com.qashyapp.qashy.sync

import com.qashyapp.qashy.db.Member
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/*
 * The end of pairing, once both phones' owners have said the digits match: each tells the other how
 * it stands, that decides whose records the two carry on with, and one gives them to the other.
 */

/** A phone of a group, as another is told of it. */
data class Named(val id: String, val name: String)

/** How a phone stands: its group, if any, and what it holds. */
data class Standing(
    val phone: String,
    val members: List<Named>,
    val expenses: Int,
    val budgets: Int,
    val subscriptions: Int,
    /** It is in first setup, so it has nothing of its own to lose. */
    val fresh: Boolean,
)

/** What this phone does next. */
enum class Role {
    /** Neither is in a group, and this one picks whose records start it. */
    Choose,

    /** The other one is picking. */
    Wait,

    /** Its records are the ones kept: it brings the other in. */
    Give,

    /** It takes the other's records. */
    Take,

    /** The two are in one group already. */
    Together,

    /** Each is in a group of its own. */
    Apart,

    /** Both are in first setup: there is nothing to copy. */
    Empty,
}

/**
 * Who does what. Both phones work it out from the same two standings, so they agree. A group that
 * already exists is always the one carried on with; a choice is only ever offered while one is
 * being made.
 */
fun role(mine: Standing, theirs: Standing, calling: Boolean): Role {
    val here = group(mine, theirs)
    val there = group(theirs, mine)
    return when {
        here.isNotEmpty() && there.isNotEmpty() -> if (here.any { it in there }) Role.Together else Role.Apart
        here.isNotEmpty() -> Role.Give
        there.isNotEmpty() -> Role.Take
        mine.fresh && theirs.fresh -> Role.Empty
        mine.fresh -> Role.Take
        theirs.fresh -> Role.Give
        calling -> Role.Choose
        else -> Role.Wait
    }
}

/** Whether the two are making a group, neither being in one. */
fun forming(mine: Standing, theirs: Standing): Boolean = group(mine, theirs).isEmpty() && group(theirs, mine).isEmpty()

/** Whether [mine] still lists a group it is no longer in, which has to go before it can start another. */
fun leftBehind(mine: Standing, theirs: Standing): Boolean = mine.members.isNotEmpty() && group(mine, theirs).isEmpty()

/**
 * The group [self] is really in. A phone that was taken out while out of reach still lists the
 * others, though [other], which it lists, no longer lists it.
 */
private fun group(self: Standing, other: Standing): Set<String> {
    val listed = self.members.mapTo(HashSet()) { it.id }
    val theirs = other.members.mapTo(HashSet()) { it.id }
    if (other.phone !in listed || self.phone in theirs) return listed
    val rest = listed - self.phone - other.phone
    // Either the two were the whole group, or the others carry on without it.
    return if (rest.isEmpty() || rest.any { it in theirs }) emptySet() else listed
}

fun Standing.toJson(): JSONObject = JSONObject()
    .put("phone", phone)
    .put("members", JSONArray(members.map { JSONObject().put("id", it.id).put("name", it.name) }))
    .put("expenses", expenses)
    .put("budgets", budgets)
    .put("subscriptions", subscriptions)
    .put("fresh", fresh)

fun standing(json: JSONObject): Standing {
    val members = json.getJSONArray("members")
    return Standing(
        phone = json.get("phone") as String,
        members = (0 until members.length()).map {
            val member = members.getJSONObject(it)
            Named(member.get("id") as String, Pairing.clean(member.get("name") as String))
        },
        expenses = json.get("expenses") as Int,
        budgets = json.get("budgets") as Int,
        subscriptions = json.get("subscriptions") as Int,
        fresh = json.get("fresh") as Boolean,
    )
}

suspend fun SyncStore.standing(fresh: Boolean): Standing {
    val counts = counts()
    return Standing(
        phone(),
        members().map { Named(it.id, it.name) },
        counts.expenses,
        counts.budgets,
        counts.subscriptions,
        fresh,
    )
}

/**
 * Brings [other] into the group, starting one of [me] and [other] if there is none, and sends it
 * everything. [beforeLast] runs just before the last frame goes out: it lets the send finish, or
 * throws to stop before the joiner can see the whole batch.
 *
 * The joiner can't use a batch without its last frame, so [other] is saved for good just before
 * that one. Until then a failure takes it out again, unless it was already a paired member. From
 * then on it stays: it may well have the records, even if its reply is lost or this phone locks
 * while waiting. A missing reply is thrown as [Unconfirmed].
 */
suspend fun SyncStore.give(
    input: InputStream,
    output: OutputStream,
    me: Member,
    other: Member,
    settings: Map<String, String>,
    beforeLast: () -> Unit = {},
) {
    val new = admit(me, other, settings)
    val batch: Batch
    var kept = false
    try {
        batch = batch(0)
        sendFrames(
            batch.frames(),
            beforeLast = {
                beforeLast()
                if (new) withContext(NonCancellable) {
                    keep(other.id)
                    kept = true
                }
            },
            output::send,
        )
    } catch (error: Throwable) {
        // Until keep(), the joiner cannot use the batch. After it, the last frame may already be there.
        if (new && !kept) withContext(NonCancellable) { remove(other.id) }
        throw error
    }
    withContext(NonCancellable) {
        try {
            val reply = input.receive(SHORT_MESSAGE)
            check(reply.get("done") == true)
            finishHandover(other.id, batch.upto, (reply.get("seq") as Number).toLong())
        } catch (error: Exception) {
            throw Unconfirmed(error)
        }
    }
}

/** Everything was sent, but the joiner was not heard to have taken it. */
class Unconfirmed(cause: Throwable) : Exception("The other phone did not confirm", cause)

/** Sends every frame, calling [beforeLast] just before the one that carries `last`. */
internal suspend fun sendFrames(
    frames: List<JSONObject>,
    beforeLast: suspend () -> Unit,
    send: (JSONObject) -> Unit,
) {
    frames.forEachIndexed { index, frame ->
        if (index == frames.lastIndex) beforeLast()
        send(frame)
    }
}

/**
 * Takes the records [from] sends in place of everything here, and joins its group. [beforeAdopt]
 * can throw to stop before anything changes; once it returns, the pairing is past cancellation:
 * replacing everything, [adopted] and the reply are done to the end.
 */
suspend fun SyncStore.take(
    input: InputStream,
    output: OutputStream,
    from: String,
    beforeAdopt: () -> Unit = {},
    adopted: () -> Unit = {},
) {
    val batch = readBatch(input::receive)
    val me = phone()
    check(batch.entries.any { it.change.kind == "member" && it.change.id == me && !it.change.deleted }) {
        "Sent without being added to the group"
    }
    beforeAdopt()
    withContext(NonCancellable) {
        val seq = adopt(batch, from)
        adopted()
        output.send(JSONObject().put("done", true).put("seq", seq))
    }
}
