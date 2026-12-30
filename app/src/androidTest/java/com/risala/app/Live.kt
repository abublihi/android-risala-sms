package com.risala.app

import android.app.NotificationManager
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.risala.app.core.Cat
import com.risala.app.core.Norm
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The script sends real text messages to the emulator while this waits for them. */
@RunWith(AndroidJUnit4::class)
class Live {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun live() {
        val h = Harness(rule, "live"); val st = h.st
        Seed.people(h.ctx); Seed.messages(h.ctx)
        st.prefs.indexed = false; st.prefs.set { it.copy(onboarded = true, language = 1, theme = 1) }; runBlocking { st.contacts.load(); st.sync() }
        h.scenario = ActivityScenario.launch(MainActivity::class.java)
        h.step("01-ready") { h.until("the list") { h.shows("أمي") } }
        android.util.Log.i("RISALA_LIVE", "READY")
        fun wait(n: String, key: String, part: String, cat: Cat) = h.step(n, false) {
            h.until("$n to arrive", 90_000) { runBlocking { st.dao.threadOf(key)?.let { st.dao.lastIn(it) } }?.body?.contains(part) == true }
            val m = runBlocking { st.dao.lastIn(st.dao.threadOf(key)!!)!! }
            h.ok("$n went to $cat", m.cat == cat.id, Cat.of(m.cat)); h.ok("$n is marked new", m.fresh && !m.mine)
        }
        wait("a message from a contact", Norm.phoneKey("0500000018"), "Maghrib", Cat.PERSONAL)
        wait("a code", Norm.phoneKey("0509990001"), "739104", Cat.CODE)
        wait("a fraud message", Norm.phoneKey("0551239999"), "parcel", Cat.SCAM)
        val nm = h.ctx.getSystemService(NotificationManager::class.java)
        h.step("02-notifications", false) {
            h.until("notifications") { nm.activeNotifications.size >= 2 }
            val all = nm.activeNotifications.map { it.notification }
            h.ok("the code's notification can copy it", all.any { n -> n.actions?.any { it.title == "نسخ الرمز" } == true }); h.ok("and mark it as read", all.any { n -> n.actions?.map { it.title.toString() } == listOf("نسخ الرمز", "تمييز كمقروء") })
            h.ok("a title is the sender, not the code", all.none { n -> n.extras.getCharSequence("android.title").toString().let { "739104" in it || "٧٣٩١٠٤" in it } }); h.ok("the lock screen version hides the text", all.all { it.publicVersion?.extras?.getCharSequence("android.text")?.contains("739104") != true })
            UiDevice.getInstance(h.inst).openNotification(); Thread.sleep(2500); h.shot("02-notifications", false); UiDevice.getInstance(h.inst).pressBack(); Thread.sleep(800)
        }
        h.step("03-codes") { h.vm { it.pick(com.risala.app.ui.Tab.CODES) }; h.until("the new code") { h.shows("٧٣٩ ١٠٤") } }
        h.step("04-chats") { h.vm { it.pick(com.risala.app.ui.Tab.ALL) } }
        h.finish()
    }
}
