package com.risala.app.sms

import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.provider.Telephony
import com.risala.app.data.Store
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A text message has arrived and this is the phone's messaging app. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(i) ?: return
        val first = parts.firstOrNull() ?: return
        val address = first.displayOriginatingAddress ?: first.originatingAddress ?: return
        val body = parts.joinToString("") { it.displayMessageBody ?: "" }
        val sub = i.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", i.getIntExtra("subscription", -1))
        val st = Store.get(ctx); val p = goAsync()
        st.launch {
            try {
                val a = st.receive(address, body, System.currentTimeMillis(), first.timestampMillis, sub)
                a.msg?.let { Notifier.arrived(st, it) }
            } finally { p.finish() }
        }
    }
}

/** «Reply with a message» from the phone app when a call is declined. */
class QuickReplyService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val to = i?.data?.schemeSpecificPart?.substringBefore('?')?.let(Uri::decode); val text = i?.getStringExtra(Intent.EXTRA_TEXT)
        if (to.isNullOrBlank() || text.isNullOrBlank()) stopSelf(startId)
        else { val st = Store.get(this); st.launch { Sender.send(st, to, text, st.prefs.now.sub); stopSelf(startId) } }
        return START_NOT_STICKY
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val st = Store.get(ctx); val p = goAsync()
        CleanJob.plan(ctx)
        st.launch { try { Sender.sendDue(st) } finally { p.finish() } }
    }
}

/** Deletes expired codes and ads a few times a day, when the phone is not busy. */
class CleanJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(p: JobParameters): Boolean {
        val st = Store.get(this)
        job = st.launch { try { st.autoClean() } finally { jobFinished(p, false) } }
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean { job?.cancel(); return true }

    companion object {
        fun plan(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            if (js.allPendingJobs.any { it.id == 7 }) return
            js.schedule(JobInfo.Builder(7, ComponentName(ctx, CleanJob::class.java)).setPeriodic(3 * 3_600_000L).setPersisted(true).setRequiresBatteryNotLow(true).build())
        }
    }
}
