package com.risala.app.sms

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import com.risala.app.data.Sched
import com.risala.app.data.St
import com.risala.app.data.Store
import kotlinx.coroutines.launch

data class Sim(val id: Int, val slot: Int, val name: String)

/** Sends text messages and keeps their state (sending, sent, delivered, failed) up to date. */
object Sender {
    private const val SENT = "com.risala.app.SENT"
    private const val DELIVERED = "com.risala.app.DELIVERED"
    private const val DUE = "com.risala.app.DUE"

    /** Two invented SIMs for the screen tests; the emulator has only one. */
    var fake: List<Sim>? = null

    @SuppressLint("MissingPermission")
    fun sims(ctx: Context): List<Sim> {
        fake?.let { return it }
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != android.content.pm.PackageManager.PERMISSION_GRANTED) return emptyList()
        return runCatching {
            ctx.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty().let { all ->
                // The company («Mobily»), unless both SIMs are from the same one: then the name set on the phone tells them apart.
                val own = all.map { it.carrierName?.toString().orEmpty() }.let { n -> n.all { it.isNotBlank() } && n.distinct().size == n.size }
                all.map { Sim(it.subscriptionId, it.simSlotIndex + 1, (if (own) it.carrierName else it.displayName ?: it.carrierName)?.toString().orEmpty()) }
            }
        }.getOrDefault(emptyList())
    }

    fun manager(ctx: Context, sub: Int): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java).let { if (sub >= 0) it.createForSubscriptionId(sub) else it }
        else @Suppress("DEPRECATION") (if (sub >= 0) SmsManager.getSmsManagerForSubscriptionId(sub) else SmsManager.getDefault())

    private fun pending(ctx: Context, action: String, data: String, mutable: Boolean) = PendingIntent.getBroadcast(
        ctx, 0, Intent(ctx, StateReceiver::class.java).setAction(action).setData(Uri.parse(data)),
        PendingIntent.FLAG_UPDATE_CURRENT or (if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else if (mutable) 0 else PendingIntent.FLAG_IMMUTABLE),
    )

    /** Sends a text: stored first, so it is on screen at once and never lost. */
    suspend fun send(st: Store, address: String, body: String, sub: Int): Long {
        val m = st.addOutgoing(address, body, sub)
        hand(st, address, body, sub, "msg://sms/${m.provId}") { st.sent(m.provId, false, St.FAILED) }
        return m.threadId
    }

    suspend fun sendPrivate(st: Store, hash: String, address: String, body: String, sub: Int) {
        val id = st.addVaultOutgoing(hash, address, body)
        hand(st, address, body, sub, "msg://vault/$id") { st.dao.vaultStatus(id, St.FAILED) }
    }

    private suspend fun hand(st: Store, address: String, body: String, sub: Int, uri: String, failed: suspend () -> Unit) {
        runCatching {
            val sm = manager(st.ctx, sub)
            val parts = sm.divideMessage(body)
            val sent = ArrayList<PendingIntent>(); val got = ArrayList<PendingIntent?>()
            for (i in parts.indices) {
                sent += pending(st.ctx, SENT, "$uri/$i/${parts.size}", false)
                got += if (i == parts.lastIndex) pending(st.ctx, DELIVERED, "$uri/$i/${parts.size}", true) else null
            }
            if (parts.size == 1) sm.sendTextMessage(address, null, body, sent[0], got[0])
            else sm.sendMultipartTextMessage(address, null, parts, sent, got)
        }.onFailure { failed() }
    }

    class StateReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            val u = i.data ?: return
            val st = Store.get(ctx)
            val id = u.pathSegments.getOrNull(0)?.toLongOrNull() ?: return
            val part = u.pathSegments.getOrNull(1)?.toIntOrNull() ?: 0
            val of = u.pathSegments.getOrNull(2)?.toIntOrNull() ?: 1
            val status = when (i.action) {
                SENT -> if (resultCode != Activity.RESULT_OK) St.FAILED else if (part == of - 1) St.OK else return
                DELIVERED -> {
                    val pdu = i.getByteArrayExtra("pdu") ?: return
                    val s = runCatching { SmsMessage.createFromPdu(pdu, i.getStringExtra("format")).status }.getOrDefault(-1)
                    if (s != 0) return
                    St.DELIVERED
                }
                else -> return
            }
            val p = goAsync()
            st.launch {
                try {
                    if (u.host == "vault") st.dao.vaultStatus(id, status) else st.sent(id, u.host == "mms", status)
                    if (status == St.FAILED && u.host != "vault") Notifier.failed(st, id, u.host == "mms")
                } finally { p.finish() }
            }
        }
    }

    // ---------------------------------------------------------------- later

    fun exact(ctx: Context) = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    suspend fun cancel(st: Store, s: Sched) { st.dao.dropScheduled(s.id); arm(st) }
    suspend fun sendNow(st: Store, s: Sched) {
        if (st.dao.dropScheduled(s.id) == 0) return
        if (s.media != null) Mms.send(st, s.address, s.body, Uri.parse(s.media), s.sub) else send(st, s.address, s.body, s.sub)
        arm(st)
    }
    suspend fun schedule(st: Store, s: Sched) { st.dao.addScheduled(s); arm(st) }

    suspend fun arm(st: Store) {
        val am = st.ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(st.ctx, 0, Intent(st.ctx, DueReceiver::class.java).setAction(DUE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val next = st.dao.nextScheduled()
        if (next == null) { am.cancel(pi); return }
        // Exact when the phone allows it; otherwise within the few minutes Android gives itself.
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
    }

    suspend fun sendDue(st: Store) {
        for (s in st.dao.due(System.currentTimeMillis() + 1000)) {
            if (st.dao.dropScheduled(s.id) == 0) continue // the alarm and the app opening can come together: one of them sends
            if (s.media != null) Mms.send(st, s.address, s.body, Uri.parse(s.media), s.sub) else send(st, s.address, s.body, s.sub)
        }
        arm(st)
    }

    class DueReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            val st = Store.get(ctx); val p = goAsync()
            st.launch { try { sendDue(st) } finally { p.finish() } }
        }
    }
}
