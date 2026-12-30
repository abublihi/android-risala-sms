package com.risala.app.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.BlockedNumberContract
import android.provider.Telephony
import android.telephony.TelephonyManager
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.risala.app.core.Cat
import com.risala.app.core.Classifier
import com.risala.app.core.Company
import com.risala.app.core.Flag
import com.risala.app.core.Norm
import com.risala.app.core.TextModel
import com.risala.app.core.Verdict
import com.risala.app.core.Why
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What to look for. [cats] null means everywhere. */
data class Find(
    val text: String = "", val cats: List<Int>? = null, val keys: List<String>? = null, val flag: Int = 0,
    val star: Boolean = false, val from: Long = 0, val to: Long = 0,
) { val empty get() = text.isBlank() && keys == null && flag == 0 && !star && from == 0L && to == 0L }

enum class CleanKind { CODES, ADS, DELIVERED, BAD }

/** The one place that reads and writes messages: the phone's store, the app's index and the private chats. */
class Store private constructor(val ctx: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = Db.get(ctx)
    val dao = db.dao()
    val prefs = Prefs.get(ctx)
    val contacts = Contacts.get(ctx, scope)
    val vault = Vault(ctx, dao)
    private val classifier by lazy { Classifier(runCatching { ctx.assets.open("model.bin").use { TextModel.read(it) } }.getOrNull()) }
    private val home: String by lazy {
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val iso = tm?.simCountryIso?.ifBlank { tm.networkCountryIso }?.lowercase().orEmpty()
        COUNTRY[iso] ?: "966"
    }
    private val syncLock = Mutex()
    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    /** Messages sorted so far and in total while the phone's old messages are being read; null when done. */
    val progress: StateFlow<Pair<Int, Int>?> = _progress
    @Volatile private var replied: MutableSet<String>? = null
    @Volatile private var rules: MutableMap<String, Int>? = null

    init { contacts.onChange = { contactsChanged() } }

    fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    val isDefault: Boolean get() =
        if (Build.VERSION.SDK_INT >= 29) ctx.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_SMS) == true
        else Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName

    // ------------------------------------------------------------------ sorting

    private suspend fun rules(): MutableMap<String, Int> = rules ?: dao.rules().associateTo(HashMap()) { it.key to it.cat }.also { rules = it }
    private suspend fun replied(): MutableSet<String> = replied ?: dao.repliedKeys().toHashSet().also { replied = it }

    suspend fun sort(address: String, body: String): Verdict {
        val key = Norm.phoneKey(address)
        return classifier.classify(address, body, contacts.find(address) != null, key in replied(), rules()[key]?.let(Cat::of), home)
    }

    private fun build(
        prov: Long, mms: Boolean, thread: Long, address: String, body: String, date: Long, mine: Boolean, status: Int, read: Boolean, sub: Int,
        v: Verdict, fresh: Boolean, media: String? = null, star: Boolean = false,
    ) = Msg(
        provId = prov, mms = mms, threadId = thread, address = address, key = Norm.phoneKey(address), body = body, idx = Norm.index(body), date = date,
        mine = mine, status = status, read = read, sub = sub, cat = v.cat.id, sure = v.sure, code = v.code,
        flags = v.flags or (if (Att.read(media).any { it.image }) Flag.IMAGE else 0), why = bits(v), star = star, fresh = fresh, media = media,
    )

    private fun bits(v: Verdict) = v.why.fold(0) { a, w -> a or (1 shl w.ordinal) }

    /** After the rules change: every received message goes through them again, except from senders the user placed. */
    private suspend fun resort() {
        val touched = HashSet<Long>()
        var after = 0L
        while (true) {
            val part = dao.received(after, 500)
            if (part.isEmpty()) break
            after = part.last().id
            db.withTransaction {
                for (m in part) {
                    if (m.key in rules()) continue
                    val v = sort(m.address.substringBefore(", "), m.body)
                    if (v.cat.id == m.cat && v.sure == m.sure && v.code == m.code) continue
                    dao.setVerdict(m.id, v.cat.id, v.sure, v.code, v.flags or (m.flags and Flag.IMAGE), bits(v))
                    if (v.cat.id != m.cat || v.code != m.code) touched += m.threadId
                }
            }
        }
        rebuild(touched.toList())
    }

    // ------------------------------------------------------------------ reading the phone's messages

    /** Copies what the index lacks, newest first, in small batches, and drops what was deleted elsewhere. */
    suspend fun sync() = syncLock.withLock {
        withContext(Dispatchers.IO) {
            if (!has(Manifest.permission.READ_SMS)) return@withContext
            if (contacts.all.value.isEmpty()) contacts.load()
            val first = !prefs.indexed
            if (prefs.rows < 2) { if (!first) rebuild(dao.threads()); prefs.rows = 2 }
            val read = runCatching { syncSms(first) }.onFailure { android.util.Log.w("Risala", "reading texts stopped: ${it.javaClass.simpleName}") }
            runCatching { syncMms() }.onFailure { android.util.Log.w("Risala", "reading picture messages stopped: ${it.javaClass.simpleName}") }
            if (prefs.sorting < Classifier.RULES) { if (!first) resort(); prefs.sorting = Classifier.RULES }
            // Stopped half way: the next opening goes on from there, with its progress shown.
            if (read.isSuccess) prefs.indexed = true
            _progress.value = null
        }
    }

    private suspend fun syncSms(first: Boolean) {
        val have = dao.known(false).associateBy { it.provId }
        val gone = HashSet(have.keys)
        val seen = ArrayList<Long>()
        // Who the user has written to, known before anything is sorted.
        val out = HashSet<String>()
        ctx.contentResolver.query(Telephony.Sms.Sent.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS), null, null, null)?.use { c -> while (c.moveToNext()) c.getString(0)?.let { out += Norm.phoneKey(it) } }
        replied = (dao.repliedKeys() + out).toHashSet()
        val hidden = if (prefs.now.privateOn) dao.vaultThreadList().map { it.hash }.toSet() else emptySet()
        ctx.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ, Telephony.Sms.SUBSCRIPTION_ID, Telephony.Sms.STATUS),
            null, null, Telephony.Sms.DATE + " DESC",
        )?.use { c ->
            val total = c.count
            val batch = ArrayList<Msg>(BATCH)
            suspend fun flush() {
                if (batch.isEmpty()) return
                // The phone gives the number of a deleted message to a new one: the old one leaves the index first.
                val reused = batch.map { it.provId }.filter { it in have }
                val old = if (reused.isEmpty()) emptyList() else dao.threadsOfProv(false, reused)
                db.withTransaction { if (reused.isNotEmpty()) dao.deleteProv(false, reused); dao.insert(batch) }
                rebuild((batch.map { it.threadId } + old).distinct())
                batch.clear()
            }
            var n = 0
            while (c.moveToNext()) {
                n++
                val id = c.getLong(0)
                gone.remove(id)
                val k = have[id]
                if (k != null && k.date == c.getLong(4)) { if (!k.read && c.getInt(6) == 1) seen += id; continue }
                val type = c.getInt(5)
                if (type == Telephony.Sms.MESSAGE_TYPE_DRAFT) continue
                val address = c.getString(2) ?: continue
                if (hidden.isNotEmpty() && vault.hash(Norm.phoneKey(address)) in hidden) continue
                val body = c.getString(3) ?: ""
                val mine = type != Telephony.Sms.MESSAGE_TYPE_INBOX
                val st = when { type == Telephony.Sms.MESSAGE_TYPE_FAILED -> St.FAILED; mine && c.getInt(8) == Telephony.Sms.STATUS_COMPLETE -> St.DELIVERED; type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED -> St.FAILED; else -> St.OK }
                val v = if (mine) Verdict(Cat.PERSONAL, true) else sort(address, body)
                batch += build(id, false, c.getLong(1), address, body, c.getLong(4), mine, st, c.getInt(6) == 1 || mine, c.getInt(7), v, fresh = false)
                if (batch.size >= BATCH) { flush(); if (first) _progress.value = n to total }
            }
            flush()
        }
        // Read in another app.
        for (part in seen.chunked(400)) { val ts = dao.threadsOfProv(false, part); dao.markProvRead(part); rebuild(ts) }
        if (gone.isNotEmpty()) forget(false, gone.toList())
    }

    private suspend fun forget(mms: Boolean, prov: List<Long>) {
        val ts = HashSet<Long>()
        for (part in prov.chunked(400)) { ts += dao.threadsOfProv(mms, part); dao.deleteProv(mms, part) }
        rebuild(ts.toList())
    }

    private suspend fun syncMms() {
        val have = dao.known(true).associateBy { it.provId }
        val gone = HashSet(have.keys)
        val batch = ArrayList<Msg>(); val reused = ArrayList<Long>()
        ctx.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf("_id", "thread_id", "date", "msg_box", "read", "m_type"), null, null, "date DESC")?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0); gone.remove(id)
                if (c.getInt(5) == 130) continue // only a notice that a message is waiting
                val k = have[id]
                if (k != null) { if (k.date / 1000 == c.getLong(2)) continue; reused += id }
                val mine = c.getInt(3) != Telephony.Mms.MESSAGE_BOX_INBOX
                batch += readMms(id, c.getLong(1), c.getLong(2) * 1000, mine, c.getInt(4) == 1) ?: continue
            }
        }
        if (reused.isNotEmpty()) forget(true, reused)
        if (batch.isNotEmpty()) { db.withTransaction { dao.insert(batch) }; rebuild(batch.map { it.threadId }.distinct()) }
        if (gone.isNotEmpty()) forget(true, gone.toList())
    }

    private suspend fun readMms(id: Long, thread: Long, date: Long, mine: Boolean, read: Boolean): Msg? {
        val text = StringBuilder(); val atts = ArrayList<Att>()
        ctx.contentResolver.query(Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text"), "mid = $id", null, null)?.use { p ->
            while (p.moveToNext()) {
                val ct = p.getString(1) ?: continue
                if (ct == "text/plain") { if (text.isNotEmpty()) text.append('\n'); text.append(p.getString(2) ?: "") }
                else if (!Att.hidden(ct)) atts += Att("content://mms/part/${p.getLong(0)}", ct)
            }
        }
        val who = ArrayList<String>()
        ctx.contentResolver.query(Uri.parse("content://mms/$id/addr"), arrayOf("address", "type"), null, null, null)?.use { a ->
            while (a.moveToNext()) { val x = a.getString(0) ?: continue; if (x == "insert-address-token") continue; if ((a.getInt(1) == 137) != mine) who += x }
        }
        val address = who.distinct().joinToString(", ").ifEmpty { return null }
        if (prefs.now.privateOn && vault.has(Norm.phoneKey(address))) return null
        val v = if (mine) Verdict(Cat.PERSONAL, true) else sort(who.first(), text.toString())
        return build(id, true, thread, address, text.toString(), date, mine, St.OK, read || mine, -1, v, fresh = false, media = Att.write(atts))
    }

    // ------------------------------------------------------------------ conversation rows

    private val chats = listOf(Cat.PERSONAL.id, Cat.SCAM.id)
    private val services = listOf(Cat.SERVICE.id)
    private val all = listOf(Cat.PERSONAL.id, Cat.SERVICE.id, Cat.CODE.id, Cat.AD.id, Cat.SCAM.id)
    /** An ad never asks for attention in the list of everything. */
    private val loud = all - Cat.AD.id

    suspend fun rebuild(threads: Collection<Long>) {
        for (part in threads.chunked(100)) db.withTransaction {
            val rows = ArrayList<Conv>()
            for (t in part) {
                dao.dropConv(t)
                var kind = 0
                for ((tab, cats) in listOf(2 to all, 0 to chats, 1 to services)) {
                    val m = dao.last(t, cats) ?: continue
                    val known = contacts.find(m.address) != null
                    if (tab == 2 && !known) kind = Company.byName(m.address) ?: dao.companyTexts(t).let { if (it.isEmpty()) Company.OTHER else Company.byTexts(it) }
                    // A bank's thread is not a chat because the user once answered it: a chat needs a message of its own.
                    if (tab == 0 && m.mine && dao.last(t, services) != null && !known) continue
                    val k = m.key
                    rows += Conv(t, tab, m.address, k, m.body.take(140).replace('\n', ' '), m.date, m.mine, m.status, dao.unread(t, if (tab == 2) loud else cats), m.cat == Cat.SCAM.id, m.media != null, m.id, known, m.cat, m.code, if (kind == 0) Company.OTHER else kind)
                }
            }
            if (rows.isNotEmpty()) dao.putConv(rows)
        }
    }

    /** Someone was added to the contacts: their messages are chats from now on. */
    private suspend fun contactsChanged() {
        val people = contacts.all.value
        val now = dao.keysNotPersonal().filter { it in people && it !in rules() }
        for (part in now.chunked(400)) dao.makePersonal(part)
        rebuild(dao.threads())
    }
    suspend fun contactsGranted() { contacts.load(); contactsChanged() }

    // ------------------------------------------------------------------ new messages

    class Arrived(val msg: Msg?, val hidden: Boolean)

    suspend fun receive(address: String, body: String, date: Long, sentAt: Long, sub: Int): Arrived = withContext(Dispatchers.IO) {
        val key = Norm.phoneKey(address)
        if (contacts.all.value.isEmpty()) contacts.load()
        if (prefs.now.privateOn && vault.has(key)) {
            vault.add(vault.hash(key), address, listOf(plain(address, body, date, mine = false, read = false, sub = sub)))
            return@withContext Arrived(null, true)
        }
        val v = sort(address, body)
        val quiet = v.cat == Cat.BLOCKED
        val cv = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address); put(Telephony.Sms.BODY, body); put(Telephony.Sms.DATE, date); put(Telephony.Sms.DATE_SENT, sentAt)
            put(Telephony.Sms.READ, if (quiet) 1 else 0); put(Telephony.Sms.SEEN, if (quiet) 1 else 0)
            if (sub >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, sub)
        }
        val uri = ctx.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, cv)
        val (prov, thread) = idAndThread(uri, address)
        val m = build(prov, false, thread, address, body, date, false, St.OK, quiet, sub, v, fresh = true)
        val id = syncLock.withLock { dao.insert(listOf(m)).firstOrNull() ?: -1L }
        rebuild(listOf(thread))
        Arrived(m.copy(id = id), false)
    }

    suspend fun receiveMms(from: String, all: List<String>, body: String, date: Long, prov: Long, thread: Long, media: String?): Msg {
        val v = sort(from, body)
        val m = build(prov, true, thread, all.joinToString(", "), body, date, false, St.OK, false, -1, v, fresh = true, media = media)
        val id = dao.insert(listOf(m)).firstOrNull() ?: -1L
        rebuild(listOf(thread))
        return m.copy(id = id)
    }

    private fun plain(address: String, body: String, date: Long, mine: Boolean, read: Boolean, sub: Int, status: Int = St.OK) =
        build(0, false, 0, address, body, date, mine, status, read, sub, Verdict(Cat.PERSONAL, true), false)

    fun incoming(address: String, body: String, date: Long, media: String?) = plain(address, body, date, mine = false, read = false, sub = -1).copy(media = media)

    private fun idAndThread(uri: Uri?, address: String): Pair<Long, Long> {
        val id = uri?.let { runCatching { ContentUris.parseId(it) }.getOrNull() } ?: -System.nanoTime()
        var thread = 0L
        if (uri != null) runCatching { ctx.contentResolver.query(uri, arrayOf(Telephony.Sms.THREAD_ID), null, null, null)?.use { if (it.moveToFirst()) thread = it.getLong(0) } }
        if (thread == 0L) thread = threadFor(address)
        return id to thread
    }

    fun threadFor(address: String): Long = runCatching { Telephony.Threads.getOrCreateThreadId(ctx, address) }.getOrElse { -(Norm.phoneKey(address).hashCode().toLong() and 0x7fffffff) - 1 }

    // ------------------------------------------------------------------ sending

    suspend fun addOutgoing(address: String, body: String, sub: Int): Msg = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address); put(Telephony.Sms.BODY, body); put(Telephony.Sms.DATE, now); put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX); if (sub >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, sub)
        }
        val uri = runCatching { ctx.contentResolver.insert(Telephony.Sms.CONTENT_URI, cv) }.getOrNull()
        val (prov, thread) = idAndThread(uri, address)
        val m = build(prov, false, thread, address, body, now, true, St.SENDING, true, sub, Verdict(Cat.PERSONAL, true), true)
        val id = dao.insert(listOf(m)).firstOrNull() ?: -1L
        replied().add(m.key)
        rebuild(listOf(thread))
        m.copy(id = id)
    }

    suspend fun addOutgoingMms(address: String, body: String, prov: Long, thread: Long, media: String?): Msg {
        val m = build(prov, true, thread, address, body, System.currentTimeMillis(), true, St.SENDING, true, -1, Verdict(Cat.PERSONAL, true), true, media)
        val id = dao.insert(listOf(m)).firstOrNull() ?: -1L
        rebuild(listOf(thread))
        return m.copy(id = id)
    }

    suspend fun sent(prov: Long, mms: Boolean, status: Int) = withContext(Dispatchers.IO) {
        dao.status(prov, mms, status)
        if (mms) runCatching { ctx.contentResolver.update(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, prov), ContentValues().apply { put(Telephony.Mms.MESSAGE_BOX, if (status == St.FAILED) Telephony.Mms.MESSAGE_BOX_FAILED else Telephony.Mms.MESSAGE_BOX_SENT) }, null, null) }
        else runCatching {
            ctx.contentResolver.update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, prov), ContentValues().apply {
                put(Telephony.Sms.TYPE, if (status == St.FAILED) Telephony.Sms.MESSAGE_TYPE_FAILED else Telephony.Sms.MESSAGE_TYPE_SENT)
                if (status == St.DELIVERED) put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_COMPLETE)
            }, null, null)
        }
        val q = SimpleSQLiteQuery("SELECT DISTINCT threadId AS cat, 0 AS n FROM msg WHERE provId = $prov AND mms = ${if (mms) 1 else 0}")
        rebuild(dao.counts(q).map { it.cat.toLong() })
    }

    suspend fun addVaultOutgoing(hash: String, address: String, body: String, media: String? = null): Long =
        vault.add(hash, address, listOf(plain(address, body, System.currentTimeMillis(), mine = true, read = true, sub = -1, status = St.SENDING).copy(media = media))).first()

    /** The bytes of a picture or another attachment, wherever it is kept. Null when it cannot be read. */
    suspend fun bytes(uri: String): ByteArray? = withContext(Dispatchers.IO) { if (uri.startsWith("vault:")) runCatching { vault.file(uri) }.getOrNull() else Pictures.bytes(ctx, uri) }

    // ------------------------------------------------------------------ changes by the user

    suspend fun markRead(thread: Long) = withContext(Dispatchers.IO) {
        if (dao.markRead(thread) > 0) {
            rebuild(listOf(thread))
            val cv = ContentValues().apply { put("read", 1); put("seen", 1) }
            runCatching { ctx.contentResolver.update(Telephony.Sms.CONTENT_URI, cv, "thread_id = $thread AND read = 0", null) }
            runCatching { ctx.contentResolver.update(Telephony.Mms.CONTENT_URI, cv, "thread_id = $thread AND read = 0", null) }
        }
    }
    suspend fun markCatRead(cat: Cat) = markRead(dao.threadsUnread(cat.id), cat)

    /** Only this kind of message in these chats: a code that was used does not make the bank's other messages read. */
    suspend fun markRead(threads: List<Long>, cat: Cat) = withContext(Dispatchers.IO) {
        for (ts in threads.chunked(400)) {
            val list = dao.unreadIn(ts, cat.id)
            if (list.isEmpty()) continue
            val cv = ContentValues().apply { put("read", 1); put("seen", 1) }
            for (part in list.chunked(200)) {
                dao.markIdsRead(part.map { it.id })
                for ((mms, group) in part.filter { it.provId > 0 }.groupBy { it.mms })
                    runCatching { ctx.contentResolver.update(if (mms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI, cv, "_id IN (${group.joinToString { it.provId.toString() }})", null) }
            }
            rebuild(ts)
        }
    }

    suspend fun delete(list: List<IdProv>) = withContext(Dispatchers.IO) {
        for (part in list.chunked(200)) {
            val sms = part.filter { !it.mms && it.provId > 0 }.map { it.provId }
            val mms = part.filter { it.mms && it.provId > 0 }.map { it.provId }
            if (sms.isNotEmpty()) runCatching { ctx.contentResolver.delete(Telephony.Sms.CONTENT_URI, "_id IN (${sms.joinToString()})", null) }
            if (mms.isNotEmpty()) runCatching { ctx.contentResolver.delete(Telephony.Mms.CONTENT_URI, "_id IN (${mms.joinToString()})", null) }
            dao.delete(part.map { it.id })
        }
        rebuild(list.map { it.threadId }.distinct())
    }
    suspend fun deleteThread(thread: Long) = delete(dao.idsOfThread(thread))
    suspend fun deleteIds(ids: List<Long>) = delete(ids.chunked(400).flatMap { dao.idProv(it) })

    /** The user says where this sender's messages belong; it is remembered for the next ones. */
    suspend fun move(address: String, cat: Cat) = withContext(Dispatchers.IO) {
        val key = Norm.phoneKey(address)
        dao.putRule(Rule(key, cat.id, address)); rules()[key] = cat.id
        dao.setCat(key, cat.id)
        rebuild(dao.threadsOf(key))
    }

    suspend fun block(address: String) {
        move(address, Cat.BLOCKED)
        if (address.none { it.isLetter() }) runCatching {
            ctx.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, address) })
        }
    }
    suspend fun unblock(r: Rule) = withContext(Dispatchers.IO) {
        dao.dropRule(r.key); rules().remove(r.key)
        runCatching { ctx.contentResolver.delete(BlockedNumberContract.BlockedNumbers.CONTENT_URI, "${BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER} = ?", arrayOf(r.address)) }
        for (t in dao.threadsOf(r.key)) {
            for (m in dao.allOfThread(t).filter { !it.mine }) { val v = sort(m.address, m.body); db.openHelper.writableDatabase.execSQL("UPDATE msg SET cat = ${v.cat.id}, sure = ${if (v.sure) 1 else 0} WHERE id = ${m.id}") }
            db.invalidationTracker.refreshVersionsAsync()
            rebuild(listOf(t))
        }
    }

    // ------------------------------------------------------------------ search

    private fun where(f: Find, withCat: Boolean): String? {
        val w = ArrayList<String>()
        w += "cat != 5"
        if (f.text.isNotBlank()) {
            val q = Norm.query(f.text)
            val names = contacts.search(f.text, 60).map { it.key }
            val digits = Norm.text(f.text).filter { it.isDigit() }
            val or = ArrayList<String>()
            if (q != null) or += "id IN (SELECT rowid FROM msg_fts WHERE msg_fts MATCH '$q')"
            if (names.isNotEmpty()) or += "`key` IN (${names.joinToString { "'" + it.replace("'", "''") + "'" }})"
            if (digits.length >= 3) or += "`key` LIKE '%$digits%'"
            val t = Norm.text(f.text).trim().replace("'", "''")
            if (t.length >= 2 && t.any { it.isLetter() }) or += "`key` LIKE '$t%'"
            if (or.isEmpty()) return null
            w += "(${or.joinToString(" OR ")})"
        }
        f.keys?.let { ks -> w += "`key` IN (${ks.joinToString { "'" + it.replace("'", "''") + "'" }})" }
        if (f.flag != 0) w += "(flags & ${f.flag}) != 0"
        if (f.star) w += "star = 1"
        if (f.from > 0) w += "date >= ${f.from}"
        if (f.to > 0) w += "date < ${f.to}"
        if (withCat) f.cats?.let { w += "cat IN (${it.joinToString()})" }
        return w.joinToString(" AND ")
    }
    fun search(f: Find) = dao.search(SimpleSQLiteQuery("SELECT * FROM msg WHERE ${where(f, true) ?: "0"} ORDER BY date DESC, id DESC"))
    suspend fun searchCounts(f: Find): Map<Int, Int> = dao.counts(SimpleSQLiteQuery("SELECT cat, COUNT(*) AS n FROM msg WHERE ${where(f, false) ?: "0"} GROUP BY cat")).associate { it.cat to it.n }

    // ------------------------------------------------------------------ clean-up

    fun cleanBefore(k: CleanKind, now: Long = System.currentTimeMillis()): Long = when (k) {
        CleanKind.CODES -> now - prefs.now.codesHours.coerceAtMost(24) * HOUR
        CleanKind.ADS -> now - prefs.now.adsDays.coerceAtMost(7) * DAY
        CleanKind.DELIVERED -> now - 2 * DAY
        CleanKind.BAD -> now + DAY
    }
    fun cleanCount(k: CleanKind) = when (k) {
        CleanKind.CODES -> dao.oldCount(Cat.CODE.id, cleanBefore(k)); CleanKind.ADS -> dao.oldCount(Cat.AD.id, cleanBefore(k))
        CleanKind.DELIVERED -> dao.deliveredCount(cleanBefore(k)); CleanKind.BAD -> dao.badCount()
    }
    fun cleanList(k: CleanKind, before: Long) = when (k) {
        CleanKind.CODES -> dao.old(Cat.CODE.id, before); CleanKind.ADS -> dao.old(Cat.AD.id, before)
        CleanKind.DELIVERED -> dao.delivered(before); CleanKind.BAD -> dao.bad()
    }
    /** Deletes the whole list except [ids], or only [ids] when [all] is false. Returns how many went. */
    suspend fun clean(k: CleanKind, before: Long, all: Boolean, ids: Set<Long>): Int {
        val list = when (k) {
            CleanKind.CODES -> dao.oldIds(Cat.CODE.id, before); CleanKind.ADS -> dao.oldIds(Cat.AD.id, before)
            CleanKind.DELIVERED -> dao.deliveredIds(before)
            CleanKind.BAD -> dao.oldIds(Cat.SCAM.id, before) + dao.oldIds(Cat.BLOCKED.id, before)
        }.filter { (it.id in ids) != all }
        delete(list)
        return list.size
    }

    /** Automatic deletion: only what the user turned on, only what arrived since, and only what a clear rule sorted. */
    suspend fun autoClean(now: Long = System.currentTimeMillis()): Int {
        val s = prefs.now
        val list = ArrayList<IdProv>()
        if (s.codesAuto) list += dao.expired(Cat.CODE.id, s.codesSince, now - s.codesHours * HOUR)
        if (s.adsAuto) list += dao.expired(Cat.AD.id, s.adsSince, now - s.adsDays * DAY)
        if (list.isNotEmpty()) delete(list)
        return list.size
    }

    // ------------------------------------------------------------------ private chats

    suspend fun makePrivate(thread: Long): Boolean = withContext(Dispatchers.IO) {
        val all = dao.allOfThread(thread)
        val address = all.lastOrNull()?.address ?: return@withContext false
        val h = vault.addThread(Norm.phoneKey(address), address)
        // A message whose picture cannot be read stays where it is: nothing is deleted before it is kept.
        val list = all.mapNotNull { m ->
            if (m.media == null) m
            else { val kept = Att.read(m.media).map { a -> bytes(a.uri)?.let { vault.keep(h, it, a.type) } }; if (null in kept) null else m.copy(media = Att.write(kept.filterNotNull())) }
        }
        list.chunked(200).forEach { vault.add(h, address, it) }
        delete(list.map { IdProv(it.id, it.provId, it.mms, it.threadId) })
        true
    }

    /** Puts a private chat back among the others. Needs the user's unlock, like reading it. */
    suspend fun makePublic(hash: String): Boolean = withContext(Dispatchers.IO) {
        if (!isDefault) return@withContext false // the phone would refuse them, and they would be lost
        val rows = dao.vaultMsgList(hash)
        val read = rows.map { r -> val o = vault.read(r); Triple(r, o, Att.read(o.media).map { it to vault.file(it.uri) }) }
        val before = count()
        for ((r, o, files) in read)
            if (files.isEmpty()) restore(o.address, o.body, r.date, r.mine, r.read)
            else com.risala.app.sms.Mms.put(this@Store, o.address, o.body, files.map { (a, b) -> a.type to b }, r.mine, r.date, r.read)
        // The private copy goes only when every message is in the phone's store.
        if (count() - before < rows.size) return@withContext false
        vault.drop(hash)
        sync(); true
    }
    private fun count() = listOf(Telephony.Sms.CONTENT_URI, Telephony.Mms.CONTENT_URI).sumOf { u -> ctx.contentResolver.query(u, arrayOf("_id"), null, null, null)?.use { it.count } ?: 0 }

    private fun restore(address: String, body: String, date: Long, mine: Boolean, read: Boolean) {
        ctx.contentResolver.insert(Telephony.Sms.CONTENT_URI, ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address); put(Telephony.Sms.BODY, body); put(Telephony.Sms.DATE, date); put(Telephony.Sms.READ, if (read) 1 else 0); put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, if (mine) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_INBOX)
        })
    }
    /** Adds a message from a backup unless the phone already has it. */
    suspend fun restoreIfMissing(address: String, body: String, date: Long, mine: Boolean): Boolean {
        if (dao.same(Norm.phoneKey(address), body, date) != null) return false
        restore(address, body, date, mine, true); return true
    }

    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)

    companion object {
        const val HOUR = 3_600_000L; const val DAY = 24 * HOUR
        private const val BATCH = 300
        private val COUNTRY = mapOf("sa" to "966", "ae" to "971", "kw" to "965", "qa" to "974", "bh" to "973", "om" to "968", "eg" to "20", "jo" to "962", "ye" to "967", "iq" to "964", "us" to "1", "gb" to "44", "tr" to "90", "in" to "91", "pk" to "92")
        fun whyOf(bits: Int): List<Why> = Why.entries.filter { bits and (1 shl it.ordinal) != 0 }
        @Volatile private var inst: Store? = null
        fun get(ctx: Context): Store = inst ?: synchronized(this) { inst ?: Store(ctx.applicationContext).also { inst = it } }
    }
}
