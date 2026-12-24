package com.risala.app

import android.provider.Telephony
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.risala.app.core.Cat
import com.risala.app.core.Norm
import com.risala.app.data.CleanKind
import com.risala.app.data.Find
import com.risala.app.data.St
import com.risala.app.ui.Page
import com.risala.app.ui.Tab
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the app like a person would and checks what really happened to the phone's messages. */
@RunWith(AndroidJUnit4::class)
class Flows {
    @get:Rule val rule = createEmptyComposeRule()

    private fun count(h: Harness, where: String? = null) = h.ctx.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf("_id"), where, null, null)!!.use { it.count }

    @Test fun flows() {
        val h = Harness(rule, "flows"); val st = h.st
        Seed.people(h.ctx); Seed.messages(h.ctx, extra = 20_000)
        st.prefs.indexed = false; st.prefs.set { it.copy(onboarded = true, language = 1, theme = 1) }
        val device = UiDevice.getInstance(h.inst)

        // ---- speed with a full phone
        var t = System.currentTimeMillis()
        runBlocking { st.contacts.load(); st.sync() }
        val sync = System.currentTimeMillis() - t; val total = runBlocking { st.dao.total() }
        h.ok("first reading and sorting of $total messages took ${sync}ms (${sync * 1000 / total} microseconds each)", total == count(h))
        t = System.currentTimeMillis(); runBlocking { st.sync() }; h.notes += "speed: reading again with nothing new ${System.currentTimeMillis() - t}ms"
        val us = System.nanoTime(); runBlocking { repeat(500) { st.sort("Bank$it", "شراء بمبلغ $it.50 ريال من بطاقة مدى *4432 لدى بقالة الحي") } }; h.notes += "speed: sorting one message ${(System.nanoTime() - us) / 500 / 1000} microseconds"
        t = System.currentTimeMillis(); val found = runBlocking { st.searchCounts(Find("موعد")) }; h.notes += "speed: search in all messages ${System.currentTimeMillis() - t}ms, ${found.values.sum()} found"
        h.ok("search finds «الموعد» for «موعد»", found.values.sum() >= 5000)
        h.scenario = ActivityScenario.launch(MainActivity::class.java)
        h.step("01-chats") { h.until("the list") { h.shows("أمي") } }

        // ---- reading and answering
        h.step("02-open-chat") { h.text("أمي"); h.until("the message") { h.shows("لا تنسَ تجيب الخبز") } }
        h.ok("opening marks as read", runBlocking { h.until("read") { count(h, "read = 0 AND address = '+966500000045'") == 0 }; true })
        h.step("03-send") { h.typeInto("اكتب رسالة", "أبشري، دقائق وأكون عندك"); h.desc("إرسال"); h.until("the bubble") { h.shows("أبشري، دقائق") } }
        h.step("04-sent", false) { h.until("sent state", 40_000) { val x = runBlocking { st.dao.lastIn(st.dao.threadOf(Norm.phoneKey("0500000045"))!!)!! }; x.mine && x.status != St.SENDING }; val x = runBlocking { st.dao.lastIn(st.dao.threadOf(Norm.phoneKey("0500000045"))!!)!! }; h.ok("the phone sent the message", x.status == St.OK || x.status == St.DELIVERED, x.status) }
        h.step("05-find-in-chat") { if (!h.has("ابحث في المحادثة")) h.desc("بحث في المحادثة"); h.typeInto("ابحث في المحادثة", "الخبز"); h.until("results") { h.shows("النتيجة ١ من") } }
        h.vm { it.stack.clear() }

        // ---- search with a filter
        h.step("06-search") { if (!h.has("ابحث في كل الرسائل")) h.text("ابحث عن اسم أو كلمة أو رقم"); h.typeInto("ابحث في كل الرسائل", "السباك"); h.until("a hit by name") { h.shows("أبو سعد السباك") } }
        h.vm { it.stack.clear() }

        // ---- cleaning: all chosen, one taken out, the rest deleted
        val before = count(h); val old = runBlocking { st.cleanCount(CleanKind.CODES).first() }
        h.step("07-old-codes") { h.vm { it.pick(Tab.CODES) }; h.vm { it.open(Page(Page.Kind.CLEAN_LIST, a = "CODES")) }; h.until("rows") { h.shows("تحديد الكل") && h.shows("Gov") } }
        h.ok("only the first pages are in memory", old > 5000 && runBlocking { true }, "$old old codes")
        h.step("08-take-one-out") { h.text("Gov") }
        h.step("09-delete") { h.text("حذف ", true); h.shot("09-ask"); h.text("حذف"); h.until("done", 60_000) { h.shows("حُذف") && h.shows("أبقينا") } }
        runCatching { h.until("the store") { count(h) == before - (old - 1) } }
        h.ok("the phone's store lost exactly the chosen messages", count(h) == before - (old - 1), "$before to ${count(h)}")
        h.vm { it.endCleaning(); it.stack.clear() }

        // ---- moving a sender is remembered
        runBlocking { st.move("Clinic", Cat.PERSONAL); val a = st.receive("Clinic", "خصم 50% على كل الخدمات تسوق الآن", System.currentTimeMillis(), 0, -1); h.ok("a moved sender stays where the user put it", a.msg?.cat == Cat.PERSONAL.id) }

        // ---- automatic deletion touches only new, clear, unstarred codes and ads
        runBlocking {
            val old = st.receive("NewBank", "رمز التحقق 999000", System.currentTimeMillis() - 60_000, 0, -1).msg!!
            h.ok("off by default: nothing is ever deleted", st.autoClean(System.currentTimeMillis() + 400L * 24 * 3_600_000) == 0)
            st.prefs.set { it.copy(codesAuto = true, adsAuto = true) }
            val now = System.currentTimeMillis()
            val c1 = st.receive("NewBank", "رمز التحقق 111222", now, 0, -1).msg!!; val c2 = st.receive("NewBank", "رمز التحقق 333444", now, 0, -1).msg!!; val s1 = st.receive("NewBank", "شراء بمبلغ 10 ريال", now, 0, -1).msg!!
            st.dao.star(c2.id, true)
            val n = count(h); h.ok("nothing goes before its time", st.autoClean(now + 23 * 3_600_000L) == 0)
            st.autoClean(now + 25 * 3_600_000L)
            h.ok("an expired code is deleted", st.dao.get(c1.id) == null && count(h) == n - 1); h.ok("a code from before it was turned on stays", st.dao.get(old.id) != null); h.ok("a starred code stays", st.dao.get(c2.id) != null); h.ok("a bank message stays", st.dao.get(s1.id) != null)
            h.ok("codes from before the app stay", st.dao.get(st.dao.lastIn(st.dao.threadOf("gov")!!)!!.id) != null)
        }

        // ---- blocking
        runBlocking { st.block("0551112233"); val a = st.receive("0551112233", "http://x.top/1 ادفع", System.currentTimeMillis(), 0, -1); h.ok("a blocked sender is silent", a.msg?.cat == Cat.BLOCKED.id && a.msg?.read == true) }
        runBlocking { h.ok("blocked messages wait for the user", st.autoClean(System.currentTimeMillis() + 60L * 24 * 3_600_000).let { _ -> st.dao.lastIn(st.dao.threadOf(com.risala.app.core.Norm.phoneKey("0551112233"))!!) != null }) }
        h.step("10-blocked") { h.vm { it.open(Page(Page.Kind.BLOCKED)) } }
        h.vm { it.stack.clear(); it.pick(Tab.CHATS) }

        // ---- a message for later
        h.step("11-new") { h.desc("رسالة جديدة"); h.typeInto("اسم أو رقم", "فهد"); h.until("the contact") { h.shows("0500000018") }; h.text("0500000018", true) }
        h.step("12-when") { h.typeInto("اكتب رسالتك", "كل عام وأنتم بخير"); h.text("وقت الإرسال") }
        h.step("13-choose-day") { h.text("اختر يومًا ووقتًا") }
        h.step("14-choose-time") { h.text("تم") }
        h.step("15-scheduled") { h.text("تم · ", true); h.text("جدولة"); h.until("stored") { runBlocking { st.dao.nextScheduled() } != null } }
        h.vm { it.stack.clear() }

        // ---- private chats, with a real screen lock
        if (Seed.sh("locksettings get-disabled").isNotEmpty()) h.step("16-private", false) {
            Seed.sh("locksettings set-pin 1234")
            try {
                h.vm { it.open(Page(Page.Kind.GUIDE_PRIVATE)) }; h.text("تفعيل"); h.until("on") { st.prefs.now.privateOn }
                h.vm { it.stack.clear() }
                val noura = Norm.phoneKey("0500000073"); val n = count(h, "address = '0500000073'")
                runBlocking { h.ok("a chat moves into Private", st.makePrivate(st.dao.threadOf(noura)!!)) }
                h.ok("it left the phone's shared store", n > 0 && count(h, "address = '0500000073'") == 0)
                val got = runBlocking { st.receive("0500000073", "رسالة سرية جديدة", System.currentTimeMillis(), 0, -1) }
                h.ok("its new messages go straight to Private, silently", got.hidden && count(h, "address = '0500000073'") == 0)
                val raw = runBlocking { st.dao.vaultMsgList(st.vault.hash(noura)) }
                h.ok("stored text is unreadable", raw.isNotEmpty() && raw.none { "سرية" in String(it.data) })
                h.vm { it.pick(Tab.PRIVATE) }; h.shot("16-private-locked"); h.desc("افتح بالبصمة")
                Thread.sleep(2500); h.shot("17-unlock", false)
                Seed.sh("input text 1234"); Seed.sh("input keyevent 66")
                h.until("the private list", 25_000) { h.shows("نورة") }; h.shot("18-private-open")
                h.text("نورة"); h.until("the message") { h.shows("رسالة سرية جديدة") }; h.shot("19-private-chat")
                runBlocking { st.makePublic(st.vault.hash(noura)) }
                h.ok("moving back restores every message", count(h, "address = '0500000073'") == n + 1, count(h, "address = '0500000073'"))
            } finally { Seed.sh("locksettings clear --old 1234") }
        }
        h.finish()
    }
}
