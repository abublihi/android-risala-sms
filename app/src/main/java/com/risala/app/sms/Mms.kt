package com.risala.app.sms

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import androidx.core.content.FileProvider
import com.risala.app.core.Pdu
import com.risala.app.data.Att
import com.risala.app.data.Pictures
import com.risala.app.data.Msg
import com.risala.app.data.St
import com.risala.app.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Picture messages. The phone's own MMS service moves the data over the mobile network, so the app needs no
 * internet permission; it only writes and reads the message file.
 */
object Mms {
    private const val DOWNLOADED = "com.risala.app.MMS_DOWNLOADED"
    private const val MAX = 280 * 1024

    private fun file(ctx: Context, name: String) = File(ctx.cacheDir, "mms").apply { mkdirs() }.let { File(it, name) }
    private fun share(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    private fun flags() = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0

    /** A picture small enough for every network. */
    fun shrink(ctx: Context, uri: Uri): ByteArray? = runCatching {
        val bmp = Pictures.decode(Pictures.bytes(ctx, uri.toString()) ?: return null, 1280) ?: return null
        val k = 1280f / maxOf(bmp.width, bmp.height)
        var b = if (k < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true) else bmp
        var q = 85
        while (true) {
            val out = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()
            if (out.size <= MAX || b.width < 200) return out
            if (q > 50) q -= 15 else { b = Bitmap.createScaledBitmap(b, b.width * 3 / 4, b.height * 3 / 4, true); q = 75 }
        }
        @Suppress("UNREACHABLE_CODE") null
    }.getOrNull()

    suspend fun send(st: Store, address: String, body: String, picture: Uri, sub: Int): Long {
        val ctx = st.ctx
        val img = shrink(ctx, picture)
        val thread = st.threadFor(address)
        val tx = "T" + java.lang.Long.toHexString(System.currentTimeMillis())
        val parts = ArrayList<Pdu.Part>()
        if (img != null) parts += Pdu.Part("image/jpeg", "image.jpg", img)
        if (body.isNotBlank()) parts += Pdu.Part("text/plain", "text.txt", body.toByteArray())
        val prov = store(ctx, thread, tx, listOf(address), null, parts, mine = true, date = System.currentTimeMillis())
        st.addOutgoingMms(address, body, prov.first, thread, prov.second)
        runCatching { check(img != null); hand(ctx, address, parts, tx, sub, "msg://mms/${prov.first}/0/1") }.onFailure { st.sent(prov.first, true, St.FAILED) }
        return thread
    }

    private fun hand(ctx: Context, address: String, parts: List<Pdu.Part>, tx: String, sub: Int, state: String) {
        val f = file(ctx, "$tx.pdu").apply { writeBytes(Pdu.send(listOf(address), parts, tx)) }
        val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, Sender.StateReceiver::class.java).setAction("com.risala.app.SENT").setData(Uri.parse(state)), flags())
        Sender.manager(ctx, sub).sendMultimediaMessage(ctx, share(ctx, f), null, null, pi)
    }

    /** From a private chat: the picture is locked before it is sent, and nothing goes to the phone's shared store. */
    suspend fun sendPrivate(st: Store, hash: String, address: String, body: String, picture: Uri, sub: Int) {
        val img = shrink(st.ctx, picture); val tx = "T" + java.lang.Long.toHexString(System.currentTimeMillis())
        val parts = listOfNotNull(img?.let { Pdu.Part("image/jpeg", "image.jpg", it) }, if (body.isBlank()) null else Pdu.Part("text/plain", "text.txt", body.toByteArray()))
        val id = st.addVaultOutgoing(hash, address, body, img?.let { Att.write(listOf(st.vault.keep(hash, it, "image/jpeg"))) })
        runCatching { check(img != null); hand(st.ctx, address, parts, tx, sub, "msg://vault/$id/0/1") }.onFailure { st.dao.vaultStatus(id, St.FAILED) }
    }

    /** Puts back into the phone's store a message that was in a private chat. */
    fun put(st: Store, address: String, body: String, files: List<Pair<String, ByteArray>>, mine: Boolean, date: Long, read: Boolean) {
        val parts = files.mapIndexed { i, (t, b) -> Pdu.Part(t, "file$i." + t.substringAfter('/').substringBefore(';').take(5), b) } + (if (body.isBlank()) emptyList() else listOf(Pdu.Part("text/plain", "text.txt", body.toByteArray())))
        val (id, _) = store(st.ctx, st.threadFor(address), "", if (mine) listOf(address) else emptyList(), if (mine) null else address, parts, mine, date)
        st.ctx.contentResolver.update(Uri.parse("content://mms/$id"), ContentValues().apply { put(Telephony.Mms.READ, if (read) 1 else 0); if (mine) put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_SENT) }, null, null)
    }

    /** Writes a message with its parts into the phone's store. Returns its id and the picture's address. */
    private fun store(ctx: Context, thread: Long, tx: String, people: List<String>, from: String?, parts: List<Pdu.Part>, mine: Boolean, date: Long): Pair<Long, String?> {
        val cr = ctx.contentResolver
        val uri = cr.insert(if (mine) Telephony.Mms.Outbox.CONTENT_URI else Telephony.Mms.Inbox.CONTENT_URI, ContentValues().apply {
            put(Telephony.Mms.THREAD_ID, thread); put(Telephony.Mms.DATE, date / 1000); put(Telephony.Mms.READ, if (mine) 1 else 0); put(Telephony.Mms.SEEN, if (mine) 1 else 0)
            put(Telephony.Mms.MESSAGE_TYPE, if (mine) Pdu.SEND_REQ else Pdu.RETRIEVED); put(Telephony.Mms.MMS_VERSION, 0x12); put(Telephony.Mms.TRANSACTION_ID, tx)
            put(Telephony.Mms.CONTENT_TYPE, "application/vnd.wap.multipart.related"); put(Telephony.Mms.MESSAGE_CLASS, "personal")
        }) ?: return -System.nanoTime() to null
        val id = ContentUris.parseId(uri)
        fun addr(a: String, type: Int) = runCatching { cr.insert(Uri.parse("content://mms/$id/addr"), ContentValues().apply { put("address", a); put("charset", 106); put("type", type) }) }
        addr(from ?: "insert-address-token", 137)
        people.forEach { addr(it, 151) }
        val atts = ArrayList<Att>()
        for ((i, p) in parts.withIndex()) runCatching {
            val u = cr.insert(Uri.parse("content://mms/$id/part"), ContentValues().apply {
                put("seq", i); put("ct", p.type); put("name", p.name); put("cl", p.name); put("cid", "<${p.name}>")
                if (p.type == "text/plain") { put("chset", 106); put("text", String(p.data)) }
            }) ?: return@runCatching
            if (p.type != "text/plain") cr.openOutputStream(u)?.use { it.write(p.data) }
            if (!Att.hidden(p.type)) atts += Att("content://mms/part/${ContentUris.parseId(u)}", p.type)
        }
        return id to Att.write(atts)
    }

    /** Shows a file with whatever app the phone has for it. */
    suspend fun open(ctx: Context, data: ByteArray?, type: String): Boolean = withContext(Dispatchers.IO) { runCatching {
        val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: type.substringAfter('/').take(4)
        val u = share(ctx, file(ctx, "open.$ext").apply { writeBytes(data!!) })
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)); true
    }.getOrDefault(false) }

    suspend fun toGallery(ctx: Context, data: ByteArray): Boolean = withContext(Dispatchers.IO) { runCatching {
        val u = ctx.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put("_display_name", "Risala-${System.currentTimeMillis()}.jpg"); put("mime_type", "image/jpeg"); if (Build.VERSION.SDK_INT >= 29) put("relative_path", "Pictures/Risala")
        })!!
        ctx.contentResolver.openOutputStream(u)!!.use { it.write(data) }; true
    }.getOrDefault(false) }

    /** Stores a picture message that has been downloaded, and tells the user. */
    suspend fun keep(st: Store, m: Pdu.Message, from: String): Msg? {
        val text = m.parts.filter { it.type == "text/plain" }.joinToString("\n") { String(it.data) }
        val key = com.risala.app.core.Norm.phoneKey(from)
        if (st.prefs.now.privateOn && st.vault.has(key)) { // straight into the private chat, without a sound
            val h = st.vault.hash(key); val atts = m.parts.filter { !Att.hidden(it.type) }.map { st.vault.keep(h, it.data, it.type) }
            st.vault.add(h, from, listOf(st.incoming(from, text, System.currentTimeMillis(), Att.write(atts)))); return null
        }
        val thread = st.threadFor(from); val date = System.currentTimeMillis()
        val (prov, media) = store(st.ctx, thread, m.transaction ?: "", m.to, from, m.parts, mine = false, date = date)
        return st.receiveMms(from, listOf(from), text, date, prov, thread, media).also { Notifier.arrived(st, it) }
    }

    /** The network says a picture message is waiting. */
    class PushReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            if (i.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
            val n = Pdu.notification(i.getByteArrayExtra("data") ?: return) ?: return
            val sub = i.getIntExtra("subscription", -1)
            val name = "in" + java.lang.Long.toHexString(System.currentTimeMillis()) + ".pdu"
            val f = file(ctx, name).apply { createNewFile() }
            val done = Intent(ctx, DoneReceiver::class.java).setAction(DOWNLOADED).setData(Uri.parse("mms://$name")).putExtra("from", n.from).putExtra("sub", sub)
            runCatching { Sender.manager(ctx, sub).downloadMultimediaMessage(ctx, n.location, share(ctx, f), null, PendingIntent.getBroadcast(ctx, 0, done, flags())) }
                .onFailure { val st = Store.get(ctx); st.launch { Notifier.mmsWaiting(st, n.from) } }
        }
    }

    class DoneReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            val f = file(ctx, i.data?.host ?: i.data?.schemeSpecificPart?.trim('/') ?: return)
            val st = Store.get(ctx); val ok = resultCode == Activity.RESULT_OK; val p = goAsync()
            st.launch {
                try {
                    val m = if (ok && f.length() > 0) Pdu.message(f.readBytes()) else null
                    if (m == null) { Notifier.mmsWaiting(st, i.getStringExtra("from")); return@launch }
                    keep(st, m, m.from ?: i.getStringExtra("from") ?: return@launch)
                    m.transaction?.let { tx ->
                        val a = file(ctx, "ack-${f.name}").apply { writeBytes(Pdu.ack(tx)) }
                        runCatching { Sender.manager(ctx, i.getIntExtra("sub", -1)).sendMultimediaMessage(ctx, share(ctx, a), null, null, null) }
                    }
                } finally { f.delete(); p.finish() }
            }
        }
    }
}
