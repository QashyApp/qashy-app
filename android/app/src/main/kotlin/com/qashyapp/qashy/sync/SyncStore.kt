package com.qashyapp.qashy.sync

import androidx.room3.withWriteTransaction
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.SHARED_RESTORED
import com.qashyapp.qashy.db.BudgetCategory
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Change
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Member
import com.qashyapp.qashy.db.PENDING_PEER
import com.qashyapp.qashy.db.Peer
import com.qashyapp.qashy.db.QashyDatabase
import com.qashyapp.qashy.db.Shared
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.db.Tables
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.db.uncategorized
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom

/** The kinds that are the user's records, which a restore replaces. */
private val RECORDS = setOf("category", "expense", "budget", "subscription")

/**
 * The sync side of the database: what there is to send, taking in what arrives, and who is in the
 * group. [fallbackCategory] names a category made only if two phones delete all there were.
 */
class SyncStore(private val database: QashyDatabase, private val fallbackCategory: String) {
    private val dao = database.sync()

    /** This phone's id among the others. */
    suspend fun phone(): String = dao.state().phone

    suspend fun members(): List<Member> = dao.members()

    suspend fun peers(): List<Peer> = dao.peers().filterNot { it.id.startsWith(PENDING_PEER) }

    suspend fun shared(): Map<String, String> = dao.shared().associate { it.name to it.value }

    /** Records as they stand, to compare with another phone's before pairing. */
    suspend fun counts() = database.backup().counts()

    /** [phone] holds everything this one sent, and its own numbering stands at [got]. */
    suspend fun synced(phone: String, got: Long) = database.withWriteTransaction {
        dao.save(Peer(phone, got, System.currentTimeMillis()))
    }

    /** How far this phone's own numbering has come. */
    suspend fun seq(): Long = dao.state().seq

    suspend fun rename(phone: String, name: String) = database.withWriteTransaction {
        dao.members().firstOrNull { it.id == phone }?.let { dao.save(Member(it.id, name, it.key, it.guarded)) }
    }

    /** How far this phone has come with [phone]'s changes. */
    suspend fun got(phone: String): Long = dao.peers().firstOrNull { it.id == phone }?.got ?: 0

    /** Everything this phone came to know after [since]. */
    suspend fun batch(since: Long): Batch = database.withWriteTransaction {
        val images = LinkedHashMap<String, Image>()
        val entries = dao.changesSince(since).mapNotNull { change ->
            if (change.deleted) return@mapNotNull Entry(change, null)
            val record = read(change.kind, change.id) ?: return@mapNotNull null
            picture(record)?.let { id -> database.images().find(id)?.let { images[id] = it } }
            Entry(change, record)
        }
        Batch(entries, images.values.toList(), dao.state().seq)
    }

    /** [phone] has said it holds everything up to [since], so it has the deletions among that. */
    suspend fun confirm(phone: String, since: Long) = database.withWriteTransaction {
        confirmDeletions(phone, since)
        purge()
    }

    private suspend fun confirmDeletions(phone: String, since: Long) {
        dao.deletions()
            .filter { it.seq <= since && phone !in it.seenBy.split(' ') }
            .forEach { dao.save(it.copy(seenBy = union(it.seenBy, phone))) }
    }

    /**
     * Takes in what [from] sent: each record replaces the one here only if it is newer. A phone's
     * numbering only grows, so a batch that goes no further than the last one has nothing new. If it
     * was overtaken on the way, it could even bring back what has been deleted since.
     */
    suspend fun apply(batch: Batch, from: String) = database.withWriteTransaction {
        val got = got(from)
        if (batch.upto > got) merge(batch, from) else heard(from, got)
    }

    private suspend fun heard(from: String, got: Long) {
        if (dao.members().any { it.id == from }) dao.save(Peer(from, got, System.currentTimeMillis()))
    }

    /**
     * Replaces everything here with [from]'s records, on joining its group. This phone keeps only its
     * own id. Returns its numbering once the group's records are in.
     */
    suspend fun adopt(batch: Batch, from: String): Long = database.withWriteTransaction {
        applying(true)
        database.backup().replace(Tables())
        dao.forgetChanges()
        dao.deleteMembers()
        dao.deletePeers()
        dao.deleteAllShared()
        merge(batch, from)
        dao.state().seq
    }

    /**
     * Brings [other] into the group. With no group yet, starts one of [me] and [other], holding the
     * [settings] they are to share. A new member gets a local-only marker, cleared when the handover
     * finishes, so an interrupted pair can be cleaned up on the next opening. Returns the marker's
     * token, or null when [other] was already a successfully paired member.
     */
    suspend fun admit(me: Member, other: Member, settings: Map<String, String>): Long? =
        database.withWriteTransaction {
            if (dao.members().isEmpty()) {
                dao.save(me)
                settings.forEach { (name, value) -> dao.save(Shared(name, value)) }
            }
            val marker = dao.peers().firstOrNull { it.id == pendingId(other.id) }
            val exists = dao.members().any { it.id == other.id }
            val token = if (!exists || marker != null) {
                ThreadLocalRandom.current().nextLong().also { token ->
                    dao.save(Peer(pendingId(other.id), token, 0))
                }
            } else {
                // A phone already paired stays a member even if a later pairing is cut off.
                null
            }
            dao.save(other)
            token
        }

    /** Marks a handover as complete and clears [other]'s pending marker in the same transaction. */
    suspend fun finishHandover(other: String, since: Long, got: Long) = database.withWriteTransaction {
        dao.deletePeer(pendingId(other))
        confirmDeletions(other, since)
        dao.save(Peer(other, got, System.currentTimeMillis()))
        purge()
    }

    /** Takes back a pending admission if this attempt is still the one that is pending. */
    suspend fun unadmit(phone: String, token: Long) = database.withWriteTransaction {
        val marker = dao.peers().firstOrNull { it.id == pendingId(phone) } ?: return@withWriteTransaction
        if (marker.got != token) return@withWriteTransaction
        dao.deletePeer(marker.id)
        dao.deleteMember(phone)
        dao.deletePeer(phone)
        settle(dao.state().phone)
    }

    /** Keeps the group told whether this phone's records are behind a password. */
    suspend fun guard(on: Boolean) = database.withWriteTransaction {
        val self = dao.state().phone
        val me = dao.members().firstOrNull { it.id == self }
        if (me != null && me.guarded != on) dao.save(Member(me.id, me.name, me.key, on))
    }

    /**
     * Marks a restore, inside its transaction and before the records go in: what was made before this
     * moment is over on every phone of the group, whether or not this one has ever seen it. [settings]
     * are the shared ones the restore brings. Without a group there is nothing to mark.
     */
    suspend fun restoring(settings: Map<String, String>) = database.withWriteTransaction {
        if (dao.members().isEmpty()) return@withWriteTransaction
        val state = dao.state()
        val number = nextNumber(System.currentTimeMillis(), state.seen)
        dao.save(state.copy(seen = number))
        dao.save(Shared(SHARED_RESTORED, number.toString()))
        settings.forEach { (name, value) -> dao.save(Shared(name, value)) }
    }

    /** Takes [phone] out of the group. The others learn of it as they sync. */
    suspend fun remove(phone: String) = database.withWriteTransaction {
        dao.deleteMember(phone)
        dao.deletePeer(phone)
        dao.deletePeer(pendingId(phone))
        settle(dao.state().phone)
    }

    /**
     * Forgets a group this phone can't prove itself to any more: its records came over in a backup of
     * the whole phone, and [key] is not the one they list. It takes a new id, so as not to pose as
     * the old phone. True if it did.
     */
    suspend fun forgetUnlessMine(key: ByteArray): Boolean = database.withWriteTransaction {
        val self = dao.state().phone
        val me = dao.members().firstOrNull { it.id == self }
        if (me == null || me.key.contentEquals(key)) return@withWriteTransaction false
        forgetGroup()
        dao.save(dao.state().copy(phone = newId()))
        true
    }

    /**
     * Takes a new id, unless in a group: a phone filled from another has that one's, and two with the
     * same id can't pair.
     */
    suspend fun renew() = database.withWriteTransaction {
        if (dao.members().isEmpty()) dao.save(dao.state().copy(phone = newId()))
    }

    private fun newId() = UUID.randomUUID().toString().replace("-", "")

    private fun pendingId(phone: String) = PENDING_PEER + phone

    /** Forgets the group and keeps the records. */
    suspend fun leave() = database.withWriteTransaction { forgetGroup() }

    private suspend fun forgetGroup() {
        val before = dao.state().applying
        applying(true)
        dao.deleteMembers()
        dao.deletePeers()
        dao.deleteAllShared()
        applying(before)
        dao.changesSince(0).filter { it.kind == "member" || it.kind == "shared" }
            .forEach { dao.forget(it.kind, it.id) }
        purge()
    }

    private suspend fun applying(on: Boolean) = dao.save(dao.state().copy(applying = on))

    private suspend fun merge(batch: Batch, from: String) {
        applying(true)
        val state = dao.state()
        var seq = state.seq
        var seen = state.seen
        // Pictures that arrive or lose their record here: any that nothing ends up showing go at once.
        val pictures = batch.images.mapTo(HashSet()) { it.id }
        batch.images.forEach { database.images().insert(it) }
        // What a restore replaced neither stays here nor comes back in, whichever phone made it.
        val restored = restoredAt(batch)
        if (restored > 0) {
            dao.madeBefore(restored).forEach { old ->
                picture(read(old.kind, old.id))?.let(pictures::add)
                erase(old.kind, old.id)
                dao.forget(old.kind, old.id)
            }
        }
        for ((change, record) in batch.entries) {
            seen = maxOf(seen, change.number, change.born)
            if (change.born < restored && change.kind in RECORDS) continue
            val here = dao.change(change.kind, change.id)
            // Who is known to have deleted it, this phone and the sender among them. Those who deleted
            // it before it was brought back may not know that it is gone again.
            val same = here?.takeIf { it.deleted && it.born == change.born }
            val knows = if (!change.deleted) {
                ""
            } else {
                union(same?.seenBy.orEmpty(), change.seenBy, state.phone, from)
            }
            if (change.version().beats(here?.version())) {
                picture(read(change.kind, change.id))?.let(pictures::add)
                if (change.deleted) erase(change.kind, change.id) else write(record!!)
                dao.save(change.copy(seq = ++seq, seenBy = knows))
            } else if (change.deleted && same != null) {
                dao.save(same.copy(seenBy = knows))
            }
        }
        // The counters go in first: the repair may note a change of this phone's own.
        dao.save(state.copy(seen = seen, seq = seq))
        repair()
        pictures.chunked(500).forEach { database.images().deleteUnused(it) }
        applying(false)
        heard(from, batch.upto)
        settle(state.phone)
    }

    /** The number of the last restore this phone or the sender knows of, or zero. */
    private suspend fun restoredAt(batch: Batch): Long {
        val here = dao.shared().firstOrNull { it.name == SHARED_RESTORED }?.value
        val there = batch.entries.firstNotNullOfOrNull { entry ->
            (entry.record as? Shared)?.takeIf { it.name == SHARED_RESTORED }?.value
        }
        return maxOf(here?.toLongOrNull() ?: 0, there?.toLongOrNull() ?: 0)
    }

    /** A group this phone was taken out of, or is now alone in, is over. */
    private suspend fun settle(self: String) {
        val members = dao.members()
        val over = members.isNotEmpty() && (members.size == 1 || members.none { it.id == self })
        if (over) forgetGroup() else purge()
    }

    /** A deletion every phone in the group has is of no more use, and goes too. */
    private suspend fun purge() {
        val members = dao.members().map { it.id }
        dao.deletions()
            .filter { change -> change.seenBy.split(' ').let { knows -> members.all { it in knows } } }
            .forEach { dao.forget(it.kind, it.id) }
    }

    /**
     * The same repair for what this phone did, as when Undo brings back an expense whose category has
     * gone since. [moved] says where deleted categories' records went, which only a group notes.
     */
    suspend fun mend(moved: Map<String, String>) = database.withWriteTransaction {
        if (database.categories().count() > 0) repair(moved)
    }

    /** Nothing is left pointing at what another phone deleted. Every phone settles it the same way. */
    private suspend fun repair(moved: Map<String, String> = emptyMap()) {
        dao.missingCategories().forEach { missing ->
            val to = destination(missing, moved)
            // The built-in one has just been made: what points at it stays as it is.
            if (to == missing) return@forEach
            dao.recategorizeExpenses(missing, to)
            dao.recategorizeSubscriptions(missing, to)
        }
        dao.dropMissingFromBudgets()
        dao.forgetMissingSubscriptions()
    }

    /** Where a deleted category's records were sent, following the trail; failing that, the first. */
    private suspend fun destination(id: String, moved: Map<String, String>): String {
        suspend fun after(gone: String) = dao.change("category", gone)?.movedTo ?: moved[gone]
        val tried = mutableSetOf(id)
        var next = after(id)
        while (next != null && tried.add(next)) {
            if (database.categories().find(next) != null) return next
            next = after(next)
        }
        // The built-in one is made where it is named and not there yet. Made here even in the middle of
        // a sync, it is noted as this phone's doing, so that it goes to the others too.
        if (id == UNCATEGORIZED) {
            val during = dao.state().applying
            applying(false)
            database.categories().insertIfMissing(uncategorized)
            applying(during)
            return id
        }
        database.categories().all().firstOrNull()?.let { return it.id }
        val other = Category("other", fallbackCategory, "icon:more_horiz", 0, 0, 0)
        database.categories().save(other)
        return other.id
    }

    private suspend fun read(kind: String, id: String): Any? = when (kind) {
        "category" -> database.categories().find(id)
        "expense" -> database.expenses().find(id)
        "budget" -> database.budgets().let { budgets ->
            budgets.find(id)?.let { budget ->
                Plan(budget, budgets.categoriesOf(id).map { it.categoryId }.toSet(), budgets.limitsOf(id))
            }
        }
        "subscription" -> database.subscriptions().find(id)
        "member" -> dao.members().firstOrNull { it.id == id }
        "shared" -> dao.shared().firstOrNull { it.name == id }
        else -> null
    }

    private suspend fun write(record: Any) {
        when (record) {
            is Category -> database.categories().save(record)
            is Expense -> database.expenses().save(record)
            is Plan -> database.budgets().put(
                record.budget,
                record.categories.map { BudgetCategory(record.budget.id, it) },
                record.limits,
            )
            is Subscription -> database.subscriptions().save(record)
            is Member -> dao.save(record)
            is Shared -> dao.save(record)
        }
    }

    private suspend fun erase(kind: String, id: String) {
        when (kind) {
            "category" -> database.categories().delete(id)
            "expense" -> database.expenses().delete(id)
            "budget" -> database.budgets().delete(id)
            "subscription" -> database.subscriptions().deleteRow(id)
            "member" -> {
                dao.deleteMember(id)
                dao.deletePeer(id)
            }
            "shared" -> dao.deleteShared(id)
        }
    }

    /** The id of the picture of the user's own that [record] shows, if it shows one. */
    private fun picture(record: Any?): String? = when (record) {
        is Category -> record.logo
        is Expense -> record.logo
        is Subscription -> record.logo
        else -> null
    }?.takeIf { it.startsWith("image:") }?.substringAfter(':')

    private fun Change.version() = Version(number, phone, deleted, born)

    private fun union(vararg lists: String): String =
        lists.flatMap { it.split(' ') }.filter { it.isNotEmpty() }.toSortedSet().joinToString(" ")
}
