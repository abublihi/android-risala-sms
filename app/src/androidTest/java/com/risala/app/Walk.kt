package com.risala.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.risala.app.core.Norm
import com.risala.app.data.CleanKind
import com.risala.app.ui.Page
import com.risala.app.ui.Tab
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opens every screen in Arabic (light) and English (dark) on the size and font the script has set, and checks every text on it. */
@RunWith(AndroidJUnit4::class)
class Walk {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun walk() {
        val h = Harness(rule, "walk"); val st = h.st
        Seed.people(h.ctx); Seed.messages(h.ctx)
        st.prefs.indexed = false
        st.prefs.set { it.copy(onboarded = false, language = 1, theme = 1, dates = 1) }
        h.scenario = ActivityScenario.launch(MainActivity::class.java)
        h.step("00-start") {}
        h.until("the first reading") { runBlocking { st.contacts.load(); st.sync(); st.dao.total() > 100 } }
        val mum = runBlocking { st.dao.threadOf(Norm.phoneKey("+966500000045"))!! }; val bank = runBlocking { st.dao.threadOf("albank")!! }; val scam = runBlocking { st.dao.threadOf(Norm.phoneKey("0551112233"))!! }
        for ((lang, theme) in listOf(1 to 1, 2 to 2)) {
            val p = if (lang == 1) "ar" else "en"
            st.prefs.set { it.copy(onboarded = false, language = lang, theme = theme, privateOn = false, dates = 0) }
            com.risala.app.sms.Sender.fake = listOf(com.risala.app.sms.Sim(1, 1, if (lang == 1) "موبايلي" else "Mobily"), com.risala.app.sms.Sim(2, 2, "STC"))
            h.step("$p-00-start") {}
            h.step("$p-00-start-dates") { h.text(if (lang == 1) "التالي" else "Next") }
            h.step("$p-00-start-clean") { h.text(if (lang == 1) "التالي" else "Next") }
            h.ok("nothing is deleted by itself unless asked", !st.prefs.now.codesAuto && !st.prefs.now.adsAuto)
            h.step("$p-00-start-clean-on") { h.text(if (lang == 1) "رموز التحقق" else "Codes"); h.text(if (lang == 1) "الإعلانات" else "Ads") }
            h.ok("the user turns both on", st.prefs.now.codesAuto && st.prefs.now.adsAuto); st.prefs.set { it.copy(codesAuto = false, adsAuto = false) }
            st.prefs.set { it.copy(onboarded = true) }
            fun page(name: String, x: Page?, tab: Tab = Tab.ALL) = h.step("$p-$name") { h.vm { v -> v.tab = tab; v.stack.clear(); if (x != null) v.stack.add(x) } }
            fun scrolled(name: String) = h.step("$p-$name") { rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp(height * 0.75f, height * 0.2f, 500) } }
            page("01-chats", null); scrolled("01-chats-2")
            st.prefs.set { it.copy(dates = 1) }; page("01-chats-hijri", null); st.prefs.set { it.copy(dates = 2) }; page("01-chats-gregorian", null); st.prefs.set { it.copy(dates = 0) }
            h.step("$p-01-filter") { h.desc(if (lang == 1) "تصفية" else "Filter") }; h.step("$p-01-people") { h.text(if (lang == 1) "الأشخاص" else "People") }; h.vm { v -> v.filter.value = 0; v.filterOpen = false }
            h.step("$p-01-more") { h.desc(if (lang == 1) "المزيد: التنظيف والإعدادات" else "More: clean up and settings") }; runCatching { androidx.test.espresso.Espresso.pressBackUnconditionally() }; h.settle()
            page("02-companies", null, Tab.COMPANIES); scrolled("02-companies-2"); page("03-codes", null, Tab.CODES); page("04-ads", null, Tab.ADS)
            page("05-chat", Page(Page.Kind.THREAD, mum, "+966500000045")); page("06-bank", Page(Page.Kind.THREAD, bank, "AlBank")); page("07-suspicious", Page(Page.Kind.THREAD, scam, "0551112233"))
            page("08-new", Page(Page.Kind.NEW))
            // The sheets that come up from the bottom.
            fun tr(ar: String, en: String) = if (lang == 1) ar else en
            fun sheet(name: String, from: () -> Unit, open: () -> Unit) = h.step("$p-$name") { h.vm { v -> v.stack.clear() }; from(); h.settle(); open(); h.settle() }
            fun close() { runCatching { androidx.test.espresso.Espresso.pressBackUnconditionally() }; h.settle() }
            val inChat = { h.vm { v -> v.stack.add(Page(Page.Kind.THREAD, mum, "+966500000045")) }; h.until("the chat") { h.shows("لا تنسَ تجيب الخبز") } }
            sheet("20-message-menu", inChat) { h.hold("لا تنسَ تجيب الخبز وأنت راجع", true) }; close()
            sheet("21-chat-menu", inChat) { h.desc(tr("المزيد", "More")) }; h.step("$p-22-move") { h.text(tr("نقل إلى تبويب آخر", "Move to another tab")) }; close()
            sheet("23-delete-chat", inChat) { h.desc(tr("المزيد", "More")); h.text(tr("حذف المحادثة", "Delete the conversation")) }; close()
            sheet("24-block", { h.vm { v -> v.stack.add(Page(Page.Kind.THREAD, scam, "0551112233")) } }) { h.text(tr("حظر وحذف", "Block and delete")) }; close()
            sheet("25-when", { h.vm { v -> v.stack.add(Page(Page.Kind.NEW)) } }) { h.text(tr("وقت الإرسال", "When")) }
            h.step("$p-26-day") { h.text(tr("اختر يومًا ووقتًا", "Choose a day and time")) }; h.step("$p-27-time") { h.text(tr("تم", "Done")) }; close()
            page("09-search", Page(Page.Kind.SEARCH)); h.step("$p-10-found") { h.vm { v -> v.stack.clear(); v.stack.add(Page(Page.Kind.SEARCH, a = "x")) }; rule.waitForIdle(); h.typeInto(if (lang == 1) "ابحث في كل الرسائل" else "Search all messages", "موعد"); Thread.sleep(900) }
            page("11-clean", Page(Page.Kind.CLEAN)); page("12-old-codes", Page(Page.Kind.CLEAN_LIST, a = CleanKind.CODES.name))
            page("13-settings", Page(Page.Kind.SETTINGS)); scrolled("13-settings-2"); scrolled("13-settings-3")
            page("14-guide", Page(Page.Kind.GUIDE)); h.step("$p-14-guide-open") { h.text(if (lang == 1) "كيف تُرتّب الرسائل" else "How messages are sorted") }
            page("15-guide-private", Page(Page.Kind.GUIDE_PRIVATE)); scrolled("15-guide-private-2"); page("16-privacy", Page(Page.Kind.PRIVACY)); page("17-blocked", Page(Page.Kind.BLOCKED))
            st.prefs.set { it.copy(privateOn = true) }
            page("18-private-locked", null, Tab.PRIVATE); page("19-chats-five-tabs", null)
            st.prefs.set { it.copy(privateOn = false) }
        }
        com.risala.app.sms.Sender.fake = null
        h.finish()
    }
}
