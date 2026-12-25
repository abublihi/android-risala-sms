package com.risala.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.window.layout.FoldingFeature
import androidx.window.testing.layout.FoldingFeature
import androidx.window.testing.layout.TestWindowLayoutInfo
import androidx.window.testing.layout.WindowLayoutInfoPublisherRule
import com.risala.app.core.Norm
import com.risala.app.ui.Page
import com.risala.app.ui.Tab
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A foldable half open: like a book the two pages part at the hinge, like a laptop the keyboard side is the lower half. */
@RunWith(AndroidJUnit4::class)
class Folds {
    @get:Rule(order = 0) val fold = WindowLayoutInfoPublisherRule()
    @get:Rule(order = 1) val rule = createEmptyComposeRule()

    private fun bend(h: Harness, o: FoldingFeature.Orientation) = h.scenario.onActivity { a ->
        fold.overrideWindowLayoutInfo(TestWindowLayoutInfo(listOf(FoldingFeature(activity = a, state = FoldingFeature.State.HALF_OPENED, orientation = o, size = 0))))
    }

    @Test fun folds() {
        val h = Harness(rule, "folds"); val st = h.st
        Seed.people(h.ctx); Seed.messages(h.ctx)
        st.prefs.indexed = false; st.prefs.set { it.copy(onboarded = true, language = 1, theme = 1) }; runBlocking { st.contacts.load(); st.sync() }
        val mum = runBlocking { st.dao.threadOf(Norm.phoneKey("+966500000045"))!! }
        h.scenario = ActivityScenario.launch(MainActivity::class.java)
        val chat = Page(Page.Kind.THREAD, mum, "+966500000045")
        h.step("01-flat") { h.vm { it.stack.add(chat) }; h.until("the chat") { h.shows("لا تنسَ تجيب الخبز") } }
        val w = h.screen.width(); val ht = h.screen.height()
        fun box(d: String) = rule.onAllNodesWithContentDescription(d).fetchSemanticsNodes().last().boundsInWindow
        if (w / h.dm.density >= 600) h.step("02-book") {
            bend(h, FoldingFeature.Orientation.VERTICAL); Thread.sleep(700); rule.waitForIdle()
            val b = box("اكتب رسالة"); h.ok("nothing of the chat crosses the hinge", b.right <= w / 2f + 2 || b.left >= w / 2f - 2, "${b.left.toInt()}..${b.right.toInt()} of $w")
        }
        h.step("03-laptop") {
            bend(h, FoldingFeature.Orientation.HORIZONTAL); Thread.sleep(700); rule.waitForIdle()
            val b = box("اكتب رسالة"); h.ok("writing is on the lower half", b.top >= ht / 2f - 2, "${b.top.toInt()} of $ht")
        }
        // Folding, unfolding or turning restarts the screen: the open chat and the unsent text stay.
        h.step("04-kept") { h.typeInto("اكتب رسالة", "نص لم يُرسل"); h.scenario.recreate(); h.until("the chat again") { h.shows("لا تنسَ تجيب الخبز") }; h.ok("unsent text stays", h.shows("نص لم يُرسل")) }
        // Really opening and closing the phone, with something half written.
        val size = "${h.screen.width()}x${h.screen.height()}"; val other = if (w / h.dm.density >= 600) "903x2315" else "1811x2176"
        try {
            h.step("05-new") { h.scenario.onActivity { fold.overrideWindowLayoutInfo(TestWindowLayoutInfo(emptyList())) }; h.vm { it.stack.clear(); it.stack.add(Page(Page.Kind.NEW)) }; h.typeInto("اسم أو رقم", "0500000018"); h.typeInto("اكتب رسالتك", "أكتب وأنا أفتح الجهاز") }
            for ((n, s) in listOf("06-other-side" to other, "07-back" to size)) h.step(n) {
                Seed.sh("wm size $s"); Thread.sleep(2500); h.settle()
                h.ok("$n: the new message is still there", h.shows("أكتب وأنا أفتح الجهاز") && h.shows("0500000018"), "${h.screen.width()}x${h.screen.height()}")
            }
            h.step("08-find", false) { h.vm { it.stack.clear(); it.stack.add(Page(Page.Kind.SEARCH)) }; h.typeInto("ابحث في كل الرسائل", "الخبز"); h.until("results") { h.shows("جبت الخبز") } }
            for ((n, s) in listOf("09-find-other-side" to other, "10-find-back" to size)) h.step(n) {
                Seed.sh("wm size $s"); Thread.sleep(2500); h.settle(); h.ok("$n: the search is still there", h.shows("جبت الخبز"))
            }
        } finally { Seed.sh("wm size $size"); Thread.sleep(1500) }
        // Pages opened, closed and turned faster than they can appear: nothing may stop the app.
        h.step("11-hurry") {
            val bank = runBlocking { st.dao.threadOf("albank")!! }; val pages = listOf(chat, Page(Page.Kind.SEARCH), Page(Page.Kind.THREAD, bank, "AlBank"), Page(Page.Kind.NEW), Page(Page.Kind.SETTINGS), Page(Page.Kind.CLEAN_LIST, a = "CODES"))
            try { for (i in 0 until 120) {
                h.scenario.onActivity { a -> val v = androidx.lifecycle.ViewModelProvider(a)[com.risala.app.ui.AppVm::class.java]; when (i % 4) { 0 -> v.open(pages[i / 4 % pages.size], h.screen.width() / h.dm.density >= 600); 1 -> if (i % 8 == 1) v.back(); 2 -> v.pick(Tab.entries[i / 4 % 4]); else -> v.stack.clear() } }
                if (i % 30 == 29) Seed.sh("wm size ${if (i % 60 == 29) other else size}")
                Thread.sleep(listOf(15L, 40L, 90L, 160L)[i % 4])
            } } finally { Seed.sh("wm size $size"); Thread.sleep(2000) }
            h.vm { it.pick(Tab.ALL) }; h.until("the list") { h.shows("أمي") }
        }
        h.step("11-tabs") { h.vm { it.pick(Tab.COMPANIES) } }
        h.finish()
    }
}
