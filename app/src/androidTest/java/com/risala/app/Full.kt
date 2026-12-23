package com.risala.app

import android.content.ContentValues
import android.provider.Telephony
import androidx.paging.PagingSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.risala.app.core.Norm
import com.risala.app.data.CleanKind
import com.risala.app.data.Find
import com.risala.app.data.Store
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A phone with 100,000 messages: how long each thing takes. It leaves the messages behind, for the script to measure
 * opening, scrolling and memory (speed() in .github/e2e/run.sh). Fails when something a person waits for is slow.
 */
@RunWith(AndroidJUnit4::class)
class Full {
    @Test fun full() {
        val ctx = Seed.inst.targetContext; val st = Store.get(ctx); val label = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("label") ?: "local"
        val lines = ArrayList<String>(); val slow = ArrayList<String>()
        /** The middle of five tries, in milliseconds. */
        fun time(what: String, limit: Long, f: suspend () -> Any?): Any? {
            var r: Any? = null; val t = (1..5).map { val a = System.nanoTime(); r = runBlocking { f() }; (System.nanoTime() - a) / 1_000_000.0 }.sorted()
            lines += "%-52s %8.1f ms (slowest %.1f)  %s".format(java.util.Locale.US, what, t[2], t[4], if (r is Number) r else ""); if (t[2] > limit) slow += lines.last(); return r
        }
        suspend fun <T : Any> page(s: PagingSource<Int, T>, at: Int? = null) = (s.load(PagingSource.LoadParams.Refresh(at, 80, false)) as PagingSource.LoadResult.Page).data.size

        // Android 10's own message store takes far too long to fill with that many.
        val big = android.os.Build.VERSION.SDK_INT >= 30; val chat = if (big) 10_000 else 3_000
        Seed.people(ctx); Seed.messages(ctx, extra = if (big) 90_000 else 12_000)
        // One very long conversation.
        val mum = "+966500000045"; val now = System.currentTimeMillis()
        (0 until chat).chunked(400).forEach { part -> ctx.contentResolver.bulkInsert(Telephony.Sms.CONTENT_URI, part.map { i -> ContentValues().apply {
            put(Telephony.Sms.ADDRESS, mum); put(Telephony.Sms.BODY, if (i == chat - 1000) "كلمة نادرة: زعفران" else "رسالة $i في محادثة طويلة"); put(Telephony.Sms.DATE, now - 5 * 86_400_000L - i * 600_000L); put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, if (i % 2 == 0) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_INBOX)
        } }.toTypedArray()) }
        st.prefs.indexed = false; st.prefs.set { it.copy(onboarded = true, language = 1, theme = 1) }
        val a = System.nanoTime(); runBlocking { st.contacts.load(); st.sync() }; val total = runBlocking { st.dao.total() }
        lines += "first reading and sorting of $total messages: ${(System.nanoTime() - a) / 1_000_000_000} s, once"
        val t = runBlocking { st.dao.threadOf(Norm.phoneKey(mum))!! }
        time("reading the phone again, nothing new", 3000) { st.sync() }
        time("search, a common word: count", 300) { st.searchCounts(Find("موعد")).values.sum() }
        time("search, a common word: first page", 300) { page(st.search(Find("موعد"))) }
        time("search, one letter: first page", 500) { page(st.search(Find("م"))) }
        time("search, a rare word: first page", 100) { page(st.search(Find("زعفران"))) }
        time("search, by name: first page", 300) { page(st.search(Find("السباك"))) }
        time("search, a kind and a month: first page", 300) { page(st.search(Find("", flag = com.risala.app.core.Flag.AMOUNT, from = now - 30 * Store.DAY))) }
        time("the chats list: first page", 100) { page(st.dao.convs(0)) }
        time("a chat of $chat messages: first page", 100) { page(st.dao.thread(t)) }
        time("the same chat, jump to an old message", 200) { val id = st.dao.findIn(t, Norm.query("زعفران")!!).first(); val m = st.dao.get(id)!!; page(st.dao.thread(t), st.dao.positionOf(t, m.date, m.id)) }
        time("old codes: count", 200) { st.cleanCount(CleanKind.CODES).first() }
        time("old codes: first page", 200) { page(st.cleanList(CleanKind.CODES, st.cleanBefore(CleanKind.CODES))) }
        time("a new message: sort, store, update the list", 300) { st.receive("0500000018", "وصلت؟ ${System.nanoTime()}", System.currentTimeMillis(), 0, -1).msg?.id }
        time("automatic deletion: looking for what is due", 200) { st.autoClean(now) }
        val out = File(ctx.getExternalFilesDir(null), "e2e/$label/full").apply { mkdirs() }
        File(out, "report.txt").writeText("$label\nProblems: ${slow.size}\nSteps that could not run: 0\n\n" + lines.joinToString("\n") + "\n")
        if (slow.isNotEmpty()) throw AssertionError("${slow.size} problems, too slow\n" + slow.joinToString("\n"))
    }
}
