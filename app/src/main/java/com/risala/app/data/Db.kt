package com.risala.app.data

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

/** Sending state of a message. */
object St { const val OK = 0; const val SENDING = 1; const val FAILED = 2; const val DELIVERED = 3 }

/**
 * One message, copied from the phone's message store together with what the app worked out about it, so
 * lists, search and clean-up never have to read or sort the phone's store again.
 */
@Entity(
    tableName = "msg",
    indices = [Index("threadId", "date"), Index("cat", "date"), Index("mms", "provId", unique = true), Index("key")],
)
data class Msg(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val provId: Long,
    val mms: Boolean = false,
    val threadId: Long,
    val address: String,
    val key: String,
    val body: String,
    val idx: String,
    val date: Long,
    val mine: Boolean,
    val status: Int = St.OK,
    val read: Boolean = true,
    val sub: Int = -1,
    val cat: Int = 0,
    val sure: Boolean = false,
    val code: String? = null,
    val flags: Int = 0,
    val why: Int = 0,
    val star: Boolean = false,
    /** Arrived while the app was in charge: only these are deleted automatically. */
    val fresh: Boolean = false,
    val media: String? = null,
)

@Fts4(contentEntity = Msg::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "msg_fts")
data class MsgFts(@ColumnInfo(name = "idx") val idx: String)

/** The newest message of each sender, ready for the lists. tab 0: people, 1: companies, 2: everything in one place. */
@Entity(tableName = "conv", primaryKeys = ["threadId", "tab"], indices = [Index("tab", "date")])
data class Conv(
    val threadId: Long, val tab: Int, val address: String, val key: String, val snippet: String, val date: Long,
    val mine: Boolean, val status: Int, val unread: Int, val scam: Boolean, val media: Boolean, val lastId: Long, val known: Boolean,
    /** The kind of the newest message ([com.risala.app.core.Cat]), its code if it is one, and what the company is ([com.risala.app.core.Company]). */
    val cat: Int, val code: String?, val kind: Int,
)

/** What the user decided for a sender by moving or blocking a message. */
@Entity(tableName = "rule")
data class Rule(@PrimaryKey val key: String, val cat: Int, val address: String)

@Entity(tableName = "sched")
data class Sched(@PrimaryKey(autoGenerate = true) val id: Long = 0, val address: String, val body: String, val at: Long, val sub: Int, val media: String? = null)

// Private chats: everything readable is inside [data], locked with a key only the user's unlock opens (Vault.kt).
@Entity(tableName = "vault_key") data class VaultKey(@PrimaryKey(autoGenerate = true) val id: Long = 0, val wrapped: ByteArray)
@Entity(tableName = "vault_thread") data class VaultThread(@PrimaryKey val hash: String, val keyId: Long, val data: ByteArray)
@Entity(tableName = "vault_msg", indices = [Index("hash", "date")])
data class VaultMsg(@PrimaryKey(autoGenerate = true) val id: Long = 0, val hash: String, val keyId: Long, val date: Long, val mine: Boolean, val read: Boolean, val status: Int, val data: ByteArray)

/** Just enough of an indexed message to see whether the phone still has the same one. */
data class Known(val provId: Long, val date: Long, val read: Boolean)
data class CatCount(val cat: Int, val n: Int)
data class IdProv(val id: Long, val provId: Long, val mms: Boolean, val threadId: Long)
data class MonthCount(val m: String, val n: Int)

@Dao
interface MsgDao {
    // ---- lists
    @Query("SELECT * FROM conv WHERE tab = :tab ORDER BY date DESC") fun convs(tab: Int): PagingSource<Int, Conv>
    @Query("SELECT * FROM conv WHERE tab = :tab AND unread > 0 ORDER BY date DESC") fun convsUnread(tab: Int): PagingSource<Int, Conv>
    @Query("SELECT * FROM conv WHERE tab = :tab AND known = 0 ORDER BY date DESC") fun convsUnknown(tab: Int): PagingSource<Int, Conv>
    @Query("SELECT * FROM conv WHERE tab = 1 AND (:kind = 0 OR kind = :kind) ORDER BY kind, date DESC") fun companies(kind: Int): PagingSource<Int, Conv>
    @Query("SELECT kind AS cat, COUNT(*) AS n FROM conv WHERE tab = 1 GROUP BY kind ORDER BY kind") fun companyKinds(): Flow<List<CatCount>>
    @Query("SELECT * FROM conv WHERE tab = 0 AND scam = 0 ORDER BY date DESC LIMIT :n") fun recent(n: Int): Flow<List<Conv>>
    @Query("SELECT COUNT(*) FROM conv WHERE tab = :tab AND known = 0") fun unknownConvs(tab: Int): Flow<Int>
    @Query("SELECT COUNT(*) FROM conv WHERE tab = :tab AND unread > 0") fun unreadConvs(tab: Int): Flow<Int>
    @Query("SELECT * FROM msg WHERE threadId = :t AND cat != 5 ORDER BY date DESC, id DESC") fun thread(t: Long): PagingSource<Int, Msg>
    @Query("SELECT * FROM msg WHERE cat = :cat AND mine = 0 ORDER BY date DESC, id DESC") fun byCat(cat: Int): PagingSource<Int, Msg>
    @Query("SELECT * FROM msg WHERE cat = 2 AND mine = 0 AND (fresh = 1 OR date > :after) ORDER BY date DESC, id DESC") fun codesNow(after: Long): PagingSource<Int, Msg>
    @Query("SELECT * FROM msg WHERE cat = 3 AND mine = 0 AND (fresh = 1 OR date > :after) ORDER BY date DESC, id DESC") fun adsNow(after: Long): PagingSource<Int, Msg>
    @Query("SELECT * FROM msg WHERE cat IN (4, 5) AND mine = 0 AND star = 0 ORDER BY date DESC, id DESC") fun bad(): PagingSource<Int, Msg>
    @Query("SELECT COUNT(*) FROM msg WHERE cat IN (4, 5) AND mine = 0 AND star = 0") fun badCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM msg WHERE threadId = :t") fun threadCount(t: Long): Flow<Int>
    @Query("SELECT * FROM msg WHERE id = :id") suspend fun get(id: Long): Msg?
    @Query("SELECT * FROM msg WHERE threadId = :t ORDER BY date DESC, id DESC LIMIT 1") suspend fun lastIn(t: Long): Msg?
    @Query("SELECT threadId FROM msg WHERE `key` = :key ORDER BY date DESC LIMIT 1") suspend fun threadOf(key: String): Long?

    // ---- search
    @RawQuery(observedEntities = [Msg::class]) fun search(q: SupportSQLiteQuery): PagingSource<Int, Msg>
    @RawQuery suspend fun counts(q: SupportSQLiteQuery): List<CatCount>
    @Query("SELECT id FROM msg WHERE threadId = :t AND id IN (SELECT rowid FROM msg_fts WHERE msg_fts MATCH :q) ORDER BY date DESC LIMIT 500") suspend fun findIn(t: Long, q: String): List<Long>
    @Query("SELECT COUNT(*) FROM msg WHERE threadId = :t AND (date > :date OR (date = :date AND id > :id)) AND cat != 5") suspend fun positionOf(t: Long, date: Long, id: Long): Int

    // ---- clean-up
    @Query("SELECT COUNT(*) FROM msg WHERE cat = :cat AND mine = 0 AND star = 0 AND date < :before") fun oldCount(cat: Int, before: Long): Flow<Int>
    @Query("SELECT COUNT(*) FROM msg WHERE cat = 1 AND (flags & 16) != 0 AND mine = 0 AND star = 0 AND date < :before") fun deliveredCount(before: Long): Flow<Int>
    @Query("SELECT * FROM msg WHERE cat = :cat AND mine = 0 AND star = 0 AND date < :before ORDER BY date DESC, id DESC") fun old(cat: Int, before: Long): PagingSource<Int, Msg>
    @Query("SELECT * FROM msg WHERE cat = 1 AND (flags & 16) != 0 AND mine = 0 AND star = 0 AND date < :before ORDER BY date DESC, id DESC") fun delivered(before: Long): PagingSource<Int, Msg>
    @Query("SELECT id, provId, mms, threadId FROM msg WHERE cat = :cat AND mine = 0 AND star = 0 AND date < :before") suspend fun oldIds(cat: Int, before: Long): List<IdProv>
    @Query("SELECT id, provId, mms, threadId FROM msg WHERE cat = 1 AND (flags & 16) != 0 AND mine = 0 AND star = 0 AND date < :before") suspend fun deliveredIds(before: Long): List<IdProv>
    @Query("SELECT id, provId, mms, threadId FROM msg WHERE cat = :cat AND fresh = 1 AND sure = 1 AND star = 0 AND mine = 0 AND date >= :since AND date < :before") suspend fun expired(cat: Int, since: Long, before: Long): List<IdProv>
    @Query("SELECT id, provId, mms, threadId FROM msg WHERE threadId = :t") suspend fun idsOfThread(t: Long): List<IdProv>
    @Query("SELECT * FROM msg WHERE threadId = :t ORDER BY date") suspend fun allOfThread(t: Long): List<Msg>
    @Query("SELECT id, provId, mms, threadId FROM msg WHERE id IN (:ids)") suspend fun idProv(ids: List<Long>): List<IdProv>
    @Query("DELETE FROM msg WHERE id IN (:ids)") suspend fun delete(ids: List<Long>)

    // ---- writing
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(list: List<Msg>): List<Long>
    @Query("UPDATE msg SET read = 1 WHERE threadId = :t AND read = 0") suspend fun markRead(t: Long): Int
    @Query("SELECT id, provId, mms, threadId FROM msg WHERE cat = :cat AND read = 0 AND threadId IN (:ts)") suspend fun unreadIn(ts: List<Long>, cat: Int): List<IdProv>
    @Query("UPDATE msg SET read = 1 WHERE id IN (:ids)") suspend fun markIdsRead(ids: List<Long>)
    @Query("SELECT COUNT(*) FROM msg WHERE cat = :cat AND read = 0 AND mine = 0") fun unreadIn(cat: Int): Flow<Int>
    @Query("UPDATE msg SET star = :on WHERE id = :id") suspend fun star(id: Long, on: Boolean)
    @Query("UPDATE msg SET status = :s WHERE provId = :prov AND mms = :mms") suspend fun status(prov: Long, mms: Boolean, s: Int)
    @Query("UPDATE msg SET provId = :prov WHERE id = :id") suspend fun setProv(id: Long, prov: Long)
    @Query("UPDATE msg SET cat = :cat, sure = 1 WHERE `key` = :key AND mine = 0") suspend fun setCat(key: String, cat: Int)
    @Query("SELECT * FROM msg WHERE mine = 0 AND id > :after ORDER BY id LIMIT :n") suspend fun received(after: Long, n: Int): List<Msg>
    @Query("UPDATE msg SET cat = :cat, sure = :sure, code = :code, flags = :flags, why = :why WHERE id = :id") suspend fun setVerdict(id: Long, cat: Int, sure: Boolean, code: String?, flags: Int, why: Int)
    @Query("UPDATE msg SET cat = 0, sure = 1 WHERE `key` IN (:keys) AND cat != 5") suspend fun makePersonal(keys: List<String>)
    @Query("SELECT DISTINCT threadId FROM msg WHERE `key` = :key") suspend fun threadsOf(key: String): List<Long>
    @Query("SELECT DISTINCT threadId FROM msg WHERE `key` IN (:keys)") suspend fun threadsOfAll(keys: List<String>): List<Long>
    @Query("SELECT DISTINCT `key` FROM msg WHERE cat != 0 AND mine = 0") suspend fun keysNotPersonal(): List<String>
    @Query("SELECT provId, date, read FROM msg WHERE mms = :mms") suspend fun known(mms: Boolean): List<Known>
    @Query("SELECT DISTINCT threadId FROM msg WHERE mms = :mms AND provId IN (:ids)") suspend fun threadsOfProv(mms: Boolean, ids: List<Long>): List<Long>
    @Query("DELETE FROM msg WHERE mms = :mms AND provId IN (:ids)") suspend fun deleteProv(mms: Boolean, ids: List<Long>)
    @Query("UPDATE msg SET read = 1 WHERE mms = 0 AND provId IN (:ids)") suspend fun markProvRead(ids: List<Long>)
    @Query("SELECT DISTINCT `key` FROM msg WHERE mine = 1") suspend fun repliedKeys(): List<String>
    @Query("SELECT COUNT(*) FROM msg") suspend fun total(): Int
    @Query("SELECT * FROM msg WHERE `key` = :key AND body = :body AND ABS(date - :date) < 2000 LIMIT 1") suspend fun same(key: String, body: String, date: Long): Msg?

    // ---- conversation rows
    @Query("DELETE FROM conv WHERE threadId = :t") suspend fun dropConv(t: Long)
    @Query("SELECT COUNT(*) FROM conv WHERE threadId = :t") suspend fun convIn(t: Long): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putConv(c: List<Conv>)
    @Query("SELECT * FROM msg WHERE threadId = :t AND cat IN (:cats) ORDER BY date DESC, id DESC LIMIT 1") suspend fun last(t: Long, cats: List<Int>): Msg?
    @Query("SELECT COUNT(*) FROM msg WHERE threadId = :t AND cat IN (:cats) AND read = 0 AND mine = 0") suspend fun unread(t: Long, cats: List<Int>): Int
    @Query("SELECT body FROM msg WHERE threadId = :t AND cat = 1 AND mine = 0 ORDER BY date DESC LIMIT 20") suspend fun companyTexts(t: Long): List<String>
    @Query("SELECT DISTINCT threadId FROM msg WHERE cat = :cat AND read = 0") suspend fun threadsUnread(cat: Int): List<Long>
    @Query("SELECT DISTINCT threadId FROM msg") suspend fun threads(): List<Long>

    // ---- rules and scheduled messages
    @Query("SELECT * FROM rule") suspend fun rules(): List<Rule>
    @Query("SELECT * FROM rule WHERE cat = 5") fun blocked(): Flow<List<Rule>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRule(r: Rule)
    @Query("DELETE FROM rule WHERE `key` = :key") suspend fun dropRule(key: String)
    @Query("SELECT * FROM sched ORDER BY at") fun scheduled(): Flow<List<Sched>>
    @Query("SELECT * FROM sched ORDER BY at LIMIT 1") suspend fun nextScheduled(): Sched?
    @Query("SELECT * FROM sched WHERE at <= :now ORDER BY at") suspend fun due(now: Long): List<Sched>
    @Insert suspend fun addScheduled(s: Sched): Long
    @Query("DELETE FROM sched WHERE id = :id") suspend fun dropScheduled(id: Long): Int

    // ---- private chats
    @Insert suspend fun addKey(k: VaultKey): Long
    @Query("SELECT * FROM vault_key WHERE id = :id") suspend fun vaultKey(id: Long): VaultKey?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putVaultThread(t: VaultThread)
    @Query("SELECT * FROM vault_thread") fun vaultThreads(): Flow<List<VaultThread>>
    @Query("SELECT * FROM vault_thread") suspend fun vaultThreadList(): List<VaultThread>
    @Query("DELETE FROM vault_thread WHERE hash = :h") suspend fun dropVaultThread(h: String)
    @Insert suspend fun addVault(m: List<VaultMsg>): List<Long>
    @Query("SELECT * FROM vault_msg WHERE hash = :h ORDER BY date DESC, id DESC") fun vaultMsgs(h: String): Flow<List<VaultMsg>>
    @Query("SELECT * FROM vault_msg WHERE hash = :h ORDER BY date") suspend fun vaultMsgList(h: String): List<VaultMsg>
    @Query("SELECT * FROM vault_msg ORDER BY date DESC") fun vaultAll(): Flow<List<VaultMsg>>
    @Query("UPDATE vault_msg SET read = 1 WHERE hash = :h AND read = 0") suspend fun vaultRead(h: String)
    @Query("UPDATE vault_msg SET status = :s WHERE id = :id") suspend fun vaultStatus(id: Long, s: Int)
    @Query("DELETE FROM vault_msg WHERE hash = :h") suspend fun dropVaultMsgs(h: String)
    @Query("SELECT COUNT(*) FROM vault_msg WHERE read = 0 AND mine = 0") fun vaultUnread(): Flow<Int>
}

@Database(
    entities = [Msg::class, MsgFts::class, Conv::class, Rule::class, Sched::class, VaultKey::class, VaultThread::class, VaultMsg::class],
    version = 2, exportSchema = false,
)
abstract class Db : RoomDatabase() {
    abstract fun dao(): MsgDao
    companion object {
        /** The list rows learned the kind of their message; Store fills them in at the next reading. */
        private val ROWS = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conv ADD COLUMN cat INTEGER NOT NULL DEFAULT 0"); db.execSQL("ALTER TABLE conv ADD COLUMN code TEXT"); db.execSQL("ALTER TABLE conv ADD COLUMN kind INTEGER NOT NULL DEFAULT 0")
            }
        }
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, Db::class.java, "risala.db").addMigrations(ROWS).build().also { inst = it }
        }
    }
}
