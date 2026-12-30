package com.risala.app.sms

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import com.risala.app.MainActivity
import com.risala.app.R
import com.risala.app.core.Cat
import com.risala.app.core.Norm
import com.risala.app.data.Msg
import com.risala.app.data.Store
import kotlinx.coroutines.launch

object Notifier {
    private const val CHATS = "chats"; private const val CODES = "codes"; private const val SERVICES = "services"; private const val BAD = "suspicious"
    private const val REPLY = "reply"
    /** How far into a text a code may stand and still be seen in a folded notification. */
    private const val EARLY = 30

    fun channels(st: Store) {
        val nm = st.ctx.getSystemService(NotificationManager::class.java) ?: return
        val l = st.prefs.now.lang
        fun ch(id: String, name: String, level: Int) = nm.createNotificationChannel(NotificationChannel(id, name, level).apply { lockscreenVisibility = Notification.VISIBILITY_PRIVATE })
        ch(CHATS, l.t("People", "الأشخاص"), NotificationManager.IMPORTANCE_HIGH)
        ch(CODES, l.t("Codes", "الرموز"), NotificationManager.IMPORTANCE_HIGH)
        ch(SERVICES, l.t("Companies", "الشركات"), NotificationManager.IMPORTANCE_DEFAULT)
        ch(BAD, l.t("Suspicious messages", "الرسائل المشبوهة"), NotificationManager.IMPORTANCE_LOW)
    }

    private fun open(ctx: Context, m: Msg) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).setAction("com.risala.app.OPEN").setData(Uri.parse("risala://open/${if (m.cat == Cat.CODE.id) "codes" else "thread"}/${m.threadId}")).putExtra("address", m.address)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    private fun act(ctx: Context, action: String, m: Msg, mutable: Boolean = false) = PendingIntent.getBroadcast(
        ctx, 0, Intent(ctx, ActionReceiver::class.java).setAction(action).setData(Uri.parse("risala://act/$action/${m.id}/${m.threadId}")).putExtra("address", m.address).putExtra("code", m.code).putExtra("sub", m.sub).putExtra("cat", m.cat),
        PendingIntent.FLAG_UPDATE_CURRENT or if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else if (mutable) 0 else PendingIntent.FLAG_IMMUTABLE,
    )

    private fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Ads and blocked senders make no sound at all. */
    @SuppressLint("MissingPermission")
    suspend fun arrived(st: Store, m: Msg) {
        val cat = Cat.of(m.cat)
        if (cat == Cat.AD || cat == Cat.BLOCKED || !allowed(st.ctx) || Visible.thread == m.threadId) return
        channels(st)
        val ctx = st.ctx; val s = st.prefs.now; val l = s.lang
        val who = st.contacts.find(m.address); val name = who?.name ?: m.address
        val face = if (s.photos) who?.photo?.let { st.contacts.picture(it) } else null
        val hiddenText = l.t("New message", "رسالة جديدة")
        val body = when {
            cat == Cat.SCAM -> l.t("Suspicious message. Open it with care.", "رسالة مشبوهة، افتحها بحذر.")
            m.body.isBlank() && m.media != null -> if (com.risala.app.data.Att.read(m.media).any { it.image }) l.t("Picture", "صورة") else l.t("File", "ملف مرفق")
            else -> m.body
        }
        fun base(channel: String) = NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_notification).setColor(0xFF0E7C66.toInt()).setAutoCancel(true)
        val public = base(CHATS).setContentTitle(if (cat == Cat.CODE) l.t("Code from $name", "رمز من $name") else name)
            .setContentText(if (cat == Cat.CODE) l.t("Unlock your phone to see it", "الرمز مخفي حتى تفتح هاتفك") else hiddenText).build()
        val b = base(when (cat) { Cat.CODE -> CODES; Cat.SERVICE -> SERVICES; Cat.SCAM -> BAD; else -> CHATS })
            .setContentIntent(open(ctx, m)).setWhen(m.date).setShowWhen(true).setGroup("t${m.threadId}")
            .setVisibility(when (s.lockScreen) { 1 -> NotificationCompat.VISIBILITY_PUBLIC; 2 -> NotificationCompat.VISIBILITY_SECRET; else -> NotificationCompat.VISIBILITY_PRIVATE })
            .setPublicVersion(public)
        val read = NotificationCompat.Action.Builder(0, l.t("Mark as read", "تمييز كمقروء"), act(ctx, "read", m)).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false).build()
        if (cat == Cat.CODE && m.code != null) {
            // The title is who sent it. Folded, only the start of the text shows, so a code that comes later is put there.
            val early = Norm.text(m.body).indexOf(m.code) in 0..EARLY
            b.setContentTitle(name).setContentText(if (early) m.body else l.t("Code: ", "الرمز: ") + l.num(m.code)).setStyle(NotificationCompat.BigTextStyle().bigText(m.body))
                .addAction(0, l.t("Copy code", "نسخ الرمز"), act(ctx, "copy", m)).addAction(read)
        } else if (cat == Cat.PERSONAL) {
            val p = Person.Builder().setName(name).setKey(m.key).apply { face?.let { setIcon(IconCompat.createWithBitmap(it)) } }.build()
            val me = Person.Builder().setName(l.t("You", "أنت")).build()
            b.setCategory(NotificationCompat.CATEGORY_MESSAGE).setContentTitle(name).setContentText(body)
                .setStyle(NotificationCompat.MessagingStyle(me).addMessage(body, m.date, p))
                .addAction(NotificationCompat.Action.Builder(0, l.t("Reply", "رد"), act(ctx, REPLY, m, true)).addRemoteInput(RemoteInput.Builder("text").setLabel(l.t("Message", "الرسالة")).build()).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY).build())
                .addAction(read)
        } else {
            b.setContentTitle(name).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body)).addAction(read)
        }
        face?.let(b::setLargeIcon)
        NotificationManagerCompat.from(ctx).notify(id(m.threadId, cat), b.build())
    }

    private fun id(thread: Long, cat: Cat) = (thread * 8 + cat.id).toInt()
    fun clear(ctx: Context, thread: Long) { val nm = NotificationManagerCompat.from(ctx); Cat.entries.forEach { nm.cancel(id(thread, it)) } }

    @SuppressLint("MissingPermission")
    fun simple(st: Store, id: Int, title: String, text: String, intent: PendingIntent? = null) {
        if (!allowed(st.ctx)) return
        channels(st)
        NotificationManagerCompat.from(st.ctx).notify(id, NotificationCompat.Builder(st.ctx, SERVICES).setSmallIcon(R.drawable.ic_notification).setColor(0xFF0E7C66.toInt()).setAutoCancel(true)
            .setContentTitle(title).setContentText(text).apply { intent?.let(::setContentIntent) }.build())
    }

    suspend fun failed(st: Store, prov: Long, mms: Boolean) {
        val l = st.prefs.now.lang
        simple(st, 900_001, l.t("Message not sent", "لم تُرسل الرسالة"), l.t("Open the chat to try again.", "افتح المحادثة وحاول مرة أخرى."))
    }
    suspend fun mmsWaiting(st: Store, from: String?) {
        val l = st.prefs.now.lang; val hide = from != null && st.prefs.now.privateOn && st.vault.has(com.risala.app.core.Norm.phoneKey(from)); val name = from?.takeIf { !hide }?.let { st.contacts.find(it)?.name ?: it } ?: ""
        simple(st, 900_002, name.ifEmpty { l.t("Picture message", "رسالة مصورة") }, l.t("A picture message could not be downloaded. Check mobile data.", "تعذر تنزيل رسالة مصورة. تأكد من بيانات الجوال."))
    }

    fun copy(ctx: Context, code: String) {
        val clip = ClipData.newPlainText("code", code)
        if (Build.VERSION.SDK_INT >= 24) clip.description.extras = PersistableBundle().apply { putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true) }
        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
    }

    class ActionReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            val st = Store.get(ctx)
            val thread = i.data?.pathSegments?.getOrNull(2)?.toLongOrNull() ?: return
            val p = goAsync()
            when (i.action) {
                "copy" -> i.getStringExtra("code")?.let { copy(ctx, it) }
            }
            val text = RemoteInput.getResultsFromIntent(i)?.getCharSequence("text")?.toString()
            val address = i.getStringExtra("address")
            st.launch {
                try {
                    if (i.action == REPLY) {
                        st.markRead(thread)
                        if (!text.isNullOrBlank() && address != null) Sender.send(st, address, text, i.getIntExtra("sub", -1))
                        clear(ctx, thread)
                    } else {
                        val cat = Cat.of(i.getIntExtra("cat", 0))
                        st.markRead(listOf(thread), cat); NotificationManagerCompat.from(ctx).cancel(id(thread, cat))
                    }
                } finally { p.finish() }
            }
        }
    }
}

/** The conversation on screen now, so its own messages do not notify. */
object Visible { @Volatile var thread: Long? = null }
