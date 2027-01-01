package com.qashyapp.qashy.db

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Upsert
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow

/*
 * What sync keeps, inside the database so that it is encrypted and erased with it. Triggers note
 * every change the app makes, so no write can be left out.
 */

/** How one record stood after its latest change. A deleted one leaves only this. */
@Entity(tableName = "change", primaryKeys = ["kind", "id"], indices = [Index("seq"), Index("deleted")])
data class Change(
    /** Its table. A budget stands for its categories and past amounts too. */
    val kind: String,
    val id: String,
    /** The number it was given when it was created, or brought back. */
    val born: Long,
    /** The number of its latest change. */
    val number: Long,
    /** The phone that made it. */
    val phone: String,
    val deleted: Boolean,
    /** The order in which this phone came to know things, so that it sends each only once. */
    val seq: Long,
    /** For a deleted category: where its expenses went. */
    val movedTo: String? = null,
    /** For a deleted record: the phones known to have deleted it, spaces between. */
    @ColumnInfo(defaultValue = "") val seenBy: String = "",
)

/** The one row about this phone. */
@Entity(tableName = "sync_state")
data class SyncState(
    @PrimaryKey val one: Int,
    /** This phone's id among the others. */
    val phone: String,
    /** The highest number seen. */
    val seen: Long,
    val seq: Long,
    /** True only inside the transaction that brings in another phone's changes. */
    val applying: Boolean,
)

/** A phone in the sync group, this one too. Without any, there is no group. */
@Entity(tableName = "member")
data class Member(
    @PrimaryKey val id: String,
    val name: String,
    /** The public key it proves itself with. */
    val key: ByteArray,
    /** Whether it keeps its records under a password. */
    val guarded: Boolean,
)

/** Marks a phone admitted for pairing whose handover has not finished. Local only. */
const val PENDING_PEER = "pending:"

/** How far this phone has come with another one. Not shared. */
@Entity(tableName = "peer")
data class Peer(
    @PrimaryKey val id: String,
    /** The last of its changes taken in. */
    val got: Long,
    val syncedAt: Long,
)

/** A setting that changes what the numbers mean, and so is the same on every phone. */
@Entity(tableName = "shared")
data class Shared(@PrimaryKey val name: String, val value: String)

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_state")
    suspend fun state(): SyncState

    /** Moves on with every change there is to send. */
    @Query("SELECT seq FROM sync_state")
    fun watchSeq(): Flow<Long>

    @Query("SELECT COUNT(*) FROM member")
    fun watchMemberCount(): Flow<Int>

    @Upsert
    suspend fun save(state: SyncState)

    @Query("SELECT * FROM change WHERE seq > :since ORDER BY seq")
    suspend fun changesSince(since: Long): List<Change>

    @Query("SELECT * FROM change WHERE kind = :kind AND id = :id")
    suspend fun change(kind: String, id: String): Change?

    @Query("SELECT * FROM change WHERE deleted")
    suspend fun deletions(): List<Change>

    /** The records made before [number] that are still here. */
    @Query(
        "SELECT * FROM change WHERE NOT deleted AND born < :number " +
            "AND kind IN ('category', 'expense', 'budget', 'subscription')",
    )
    suspend fun madeBefore(number: Long): List<Change>

    @Upsert
    suspend fun save(change: Change)

    @Query("DELETE FROM change WHERE kind = :kind AND id = :id")
    suspend fun forget(kind: String, id: String)

    @Query("DELETE FROM change")
    suspend fun forgetChanges()

    @Query("SELECT * FROM member ORDER BY name")
    suspend fun members(): List<Member>

    @Query("SELECT * FROM member ORDER BY name")
    fun watchMembers(): Flow<List<Member>>

    @Query("SELECT * FROM peer")
    fun watchPeers(): Flow<List<Peer>>

    @Upsert
    suspend fun save(member: Member)

    @Query("DELETE FROM member WHERE id = :id")
    suspend fun deleteMember(id: String)

    @Query("DELETE FROM member")
    suspend fun deleteMembers()

    @Query("SELECT * FROM peer")
    suspend fun peers(): List<Peer>

    @Upsert
    suspend fun save(peer: Peer)

    @Query("DELETE FROM peer WHERE id = :id")
    suspend fun deletePeer(id: String)

    @Query("DELETE FROM peer")
    suspend fun deletePeers()

    @Query("SELECT * FROM shared")
    suspend fun shared(): List<Shared>

    @Query("SELECT * FROM shared")
    fun watchShared(): Flow<List<Shared>>

    @Upsert
    suspend fun save(shared: Shared)

    @Query("DELETE FROM shared WHERE name = :name")
    suspend fun deleteShared(name: String)

    @Query("DELETE FROM shared")
    suspend fun deleteAllShared()

    /** Expenses and subscriptions whose category is gone, to be given another. */
    @Query("SELECT DISTINCT categoryId FROM expense WHERE categoryId NOT IN (SELECT id FROM category) " +
        "UNION SELECT categoryId FROM subscription WHERE categoryId NOT IN (SELECT id FROM category)")
    suspend fun missingCategories(): List<String>

    // Not a change of anyone's doing, so the time of the record's last change stays.
    @Query("UPDATE expense SET categoryId = :to WHERE categoryId = :from")
    suspend fun recategorizeExpenses(from: String, to: String)

    @Query("UPDATE subscription SET categoryId = :to WHERE categoryId = :from")
    suspend fun recategorizeSubscriptions(from: String, to: String)

    @Query("DELETE FROM budget_category WHERE categoryId NOT IN (SELECT id FROM category)")
    suspend fun dropMissingFromBudgets()

    @Query("UPDATE expense SET subscriptionId = '' WHERE subscriptionId != '' " +
        "AND subscriptionId NOT IN (SELECT id FROM subscription)")
    suspend fun forgetMissingSubscriptions()
}

private const val NOW = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"

/** A deletion is only worth keeping while there is another phone to tell of it. */
private const val GROUPED = "EXISTS (SELECT 1 FROM member)"
private const val LOCAL = "(SELECT applying FROM sync_state) = 0"

/** The next number: the clock, or one past the highest seen if the clock is behind it. */
private const val TICK = "UPDATE sync_state SET seen = MAX($NOW, seen + 1), seq = seq + 1;"

private fun note(kind: String, id: String, deleted: Boolean, born: Boolean) =
    (if (deleted) "DELETE FROM change WHERE kind = '$kind' AND id = $id AND NOT $GROUPED; " else "") +
        "INSERT INTO change (kind, id, born, number, phone, deleted, seq, seenBy) " +
        "SELECT '$kind', $id, seen, seen, phone, ${if (deleted) 1 else 0}, seq, ${if (deleted) "phone" else "''"} " +
        "FROM sync_state WHERE ${if (deleted) GROUPED else "true"} ON CONFLICT (kind, id) DO UPDATE SET " +
        (if (born) "born = excluded.born, " else "") +
        "number = excluded.number, phone = excluded.phone, deleted = excluded.deleted, seq = excluded.seq, " +
        "movedTo = NULL, seenBy = excluded.seenBy;"

private fun trigger(name: String, on: String, condition: String, body: String) = listOf(
    "DROP TRIGGER IF EXISTS sync_$name",
    "CREATE TRIGGER sync_$name $on WHEN $LOCAL$condition BEGIN $TICK $body END",
)

private fun triggers(table: String, key: String, changed: String = "") =
    trigger("${table}_insert", "AFTER INSERT ON $table", "", note(table, "NEW.$key", deleted = false, born = true)) +
        trigger("${table}_update", "AFTER UPDATE ON $table", changed, note(table, "NEW.$key", deleted = false, born = false)) +
        trigger("${table}_delete", "AFTER DELETE ON $table", "", note(table, "OLD.$key", deleted = true, born = false))

/** A change to what belongs to a budget is a change to the budget, unless it is going too. */
private fun childTriggers(table: String) = listOf("INSERT" to "NEW", "UPDATE" to "NEW", "DELETE" to "OLD")
    .flatMap { (event, row) ->
        trigger(
            "${table}_${event.lowercase()}",
            "AFTER $event ON $table",
            " AND EXISTS (SELECT 1 FROM budget WHERE id = $row.budgetId)",
            note("budget", "$row.budgetId", deleted = false, born = false),
        )
    }

/**
 * A rate arriving for a waiting expense is not a change: every phone fetches its own. A figure typed
 * in its place has no rate, and is one.
 */
private const val NOT_JUST_A_RATE =
    " AND NOT (OLD.ratePending AND NEW.rate IS NOT NULL AND NEW.originalMinor IS OLD.originalMinor AND NEW.currency IS OLD.currency " +
        "AND NEW.day IS OLD.day AND NEW.categoryId IS OLD.categoryId AND NEW.name IS OLD.name " +
        "AND NEW.logo IS OLD.logo AND NEW.subscriptionId IS OLD.subscriptionId)"

private fun existing(table: String) =
    "INSERT INTO change (kind, id, born, number, phone, deleted, seq, seenBy) " +
        "SELECT '$table', id, createdAt, updatedAt, (SELECT phone FROM sync_state), 0, 1, '' FROM $table"

/** Run on every opening: notes what was there before sync, once, and sets the triggers. */
object SyncTriggers : RoomDatabase.Callback() {
    override suspend fun onOpen(connection: SQLiteConnection) {
        val first = connection.prepare("SELECT COUNT(*) FROM sync_state").use { it.step(); it.getLong(0) == 0L }
        connection.execSQL("BEGIN IMMEDIATE")
        try {
            if (first) {
                connection.execSQL(
                    "INSERT INTO sync_state (one, phone, seen, seq, applying) " +
                        "VALUES (0, lower(hex(randomblob(16))), $NOW, 1, 0)",
                )
                listOf("category", "expense", "budget", "subscription").forEach { connection.execSQL(existing(it)) }
            }
            val all = triggers("category", "id") + triggers("expense", "id", NOT_JUST_A_RATE) +
                triggers("budget", "id") + triggers("subscription", "id") + triggers("member", "id") +
                triggers("shared", "name") + childTriggers("budget_category") + childTriggers("budget_limit")
            all.forEach { connection.execSQL(it) }
            dropPending(connection)
            connection.execSQL("COMMIT")
        } catch (error: Throwable) {
            runCatching { connection.execSQL("ROLLBACK") }
            throw error
        }
    }
}

/**
 * Removes members whose handover was cut off before it finished. Runs on every opening before
 * anything else sees the records. The pending markers live only in [peer], never in a backup or a
 * change sent to another phone.
 */
private fun dropPending(connection: SQLiteConnection) {
    val prefix = PENDING_PEER
    val length = prefix.length
    val pending = "SELECT substr(id, ${length + 1}) FROM peer WHERE substr(id, 1, $length) = '$prefix'"
    val any = connection.prepare("SELECT EXISTS(SELECT 1 FROM peer WHERE substr(id, 1, $length) = '$prefix')")
        .use { it.step(); it.getLong(0) != 0L }
    if (!any) return
    // The member trigger notes the removal so other phones drop the ghost too, unless the group ends.
    connection.execSQL("DELETE FROM member WHERE id IN ($pending)")
    connection.execSQL("DELETE FROM peer WHERE substr(id, 1, $length) != '$prefix' AND id IN ($pending)")
    connection.execSQL("DELETE FROM peer WHERE substr(id, 1, $length) = '$prefix'")
    val over = connection.prepare(
        "SELECT EXISTS(SELECT 1 FROM member) AND ((SELECT COUNT(*) FROM member) = 1 " +
            "OR NOT EXISTS(SELECT 1 FROM member WHERE id = (SELECT phone FROM sync_state)))",
    ).use { it.step(); it.getLong(0) != 0L }
    if (!over) return
    connection.execSQL("UPDATE sync_state SET applying = 1")
    connection.execSQL("DELETE FROM member")
    connection.execSQL("DELETE FROM peer")
    connection.execSQL("DELETE FROM shared")
    connection.execSQL("DELETE FROM change WHERE deleted OR kind IN ('member', 'shared')")
    connection.execSQL("UPDATE sync_state SET applying = 0")
}
