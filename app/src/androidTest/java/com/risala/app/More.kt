package com.risala.app

import android.app.NotificationManager
import android.app.RemoteInput
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Telephony
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.risala.app.core.Norm
import com.risala.app.core.Pdu
import com.risala.app.data.Att
import com.risala.app.data.Backup
import com.risala.app.data.Pictures
import com.risala.app.data.Sched
import com.risala.app.data.St
import com.risala.app.sms.Mms
import com.risala.app.core.Cat
import com.risala.app.sms.Notifier
import com.risala.app.sms.Sender
import com.risala.app.ui.Page
import com.risala.app.ui.Tab
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/** The less common cases: an empty phone, pictures, long texts, no network, replies from a notification, backup, app lock. */
@RunWith(AndroidJUnit4::class)
class More {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun more() {
        val h = Harness(rule, "more"); val st = h.st; val cr = h.ctx.contentResolver; val fahad = "0500000018"; val key = Norm.phoneKey(fahad)
        fun count(where: String? = null, uri: Uri = Telephony.Sms.CONTENT_URI) = cr.query(uri, arrayOf("_id"), where, null, null)!!.use { it.count }
        val mum = "+966500000045"
        /** Where one conversation is: in the phone, in the app's index, in the list. */
        fun where(who: String) = runBlocking { val k = Norm.phoneKey(who); val t = st.dao.threadOf(k); "phone ${count("address = '$who'")}, index ${t?.let { st.dao.allOfThread(it).size }} in thread $t (${cr.query(Telephony.Sms.CONTENT_URI, arrayOf("DISTINCT thread_id"), "address = '$who'", null, null)?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }}), list ${t?.let { st.dao.convIn(it) }}" }
        fun last() = runBlocking { st.dao.threadOf(key)?.let { st.dao.lastIn(it) } }

        // ---- an empty phone
        cr.delete(Telephony.Sms.CONTENT_URI, null, null); Seed.people(h.ctx)
        st.prefs.indexed = false; st.prefs.set { it.copy(onboarded = true, language = 1, theme = 1) }; runBlocking { st.contacts.load(); st.sync() }
        h.scenario = ActivityScenario.launch(MainActivity::class.java)
        for (t in listOf(Tab.ALL, Tab.COMPANIES, Tab.CODES, Tab.ADS)) h.step("01-empty-" + t.name.lowercase()) { h.vm { it.pick(t) } }
        h.step("02-empty-clean") { h.vm { it.open(Page(Page.Kind.CLEAN)) } }
        h.step("03-empty-old-codes") { h.vm { it.open(Page(Page.Kind.CLEAN_LIST, a = "CODES")) } }
        h.vm { it.endCleaning(); it.stack.clear(); it.pick(Tab.ALL) }

        // ---- first message ever, a long one, one with only emoji
        val long = "السلام عليكم، هذه رسالة طويلة جدًا لنتأكد أن الهاتف يقسمها ويرسلها كاملة. ".repeat(9).trim()
        h.step("04-long", false) {
            runBlocking { Sender.send(st, fahad, long, -1) }
            h.until("the long message to go", 60_000) { last()?.let { it.body == long && it.status != St.SENDING } == true }; h.ok("a message of ${long.length} letters is sent whole", last()!!.status != St.FAILED, last()!!.status)
            runBlocking { Sender.send(st, fahad, "👍🏽❤️😂", -1) }; h.until("the emoji to go", 60_000) { last()?.let { it.body == "👍🏽❤️😂" && it.status != St.SENDING } == true }; h.ok("emoji are sent", last()!!.status != St.FAILED)
        }
        val thread = runBlocking { st.dao.threadOf(key)!! }
        h.step("05-long-shown") { h.vm { it.open(Page(Page.Kind.THREAD, thread, fahad)) }; h.until("the emoji") { h.shows("👍🏽") } }

        // ---- a picture message arrives
        h.step("06-picture") {
            val bmp = Bitmap.createBitmap(640, 420, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(14, 124, 102)); android.graphics.Canvas(this).drawCircle(320f, 210f, 120f, android.graphics.Paint().apply { color = Color.rgb(246, 232, 199) }) }
            val jpg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
            val pdu = Pdu.send(listOf("0500000001"), listOf(Pdu.Part("image/jpeg", "image.jpg", jpg), Pdu.Part("text/plain", "text.txt", "شوف الصورة".toByteArray())), "T77")
            val m = runBlocking { Mms.keep(st, Pdu.message(pdu)!!, fahad) }!!
            h.ok("a picture message is stored in the phone", m.media != null && count(null, Telephony.Mms.CONTENT_URI) == 1, m.media)
            h.ok("its picture can be read back", runBlocking { st.bytes(Att.read(m.media).single().uri) }?.size == jpg.size)
            h.until("the picture's text") { h.shows("شوف الصورة") }; h.ok("it is in the same conversation", m.threadId == thread)
        }
        h.step("06-video-and-two-pictures") {
            fun jpg(c: Int) = ByteArrayOutputStream().also { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
            val pdu = Pdu.send(listOf("0500000001"), listOf(Pdu.Part("image/jpeg", "a.jpg", jpg(Color.rgb(47, 95, 134))), Pdu.Part("image/jpeg", "b.jpg", jpg(Color.rgb(163, 40, 90))), Pdu.Part("video/mp4", "c.mp4", ByteArray(2000) { 7 })), "T78")
            val m = runBlocking { Mms.keep(st, Pdu.message(pdu)!!, fahad) }!!; h.ok("two pictures and a video are all kept", Att.read(m.media).map { it.type } == listOf("image/jpeg", "image/jpeg", "video/mp4"), m.media)
            h.until("the video") { h.shows("فيديو") }
        }
        h.step("06-photo-turned", false) {
            val f = File(h.ctx.cacheDir, "turned.jpg"); f.outputStream().use { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }
            android.media.ExifInterface(f.path).apply { setAttribute("Orientation", "6"); saveAttributes() }
            h.ok("a photo taken upright is shown and sent upright", Pictures.decode(f.readBytes(), 1000)!!.let { it.height > it.width } && Pictures.decode(Mms.shrink(h.ctx, Uri.fromFile(f))!!, 1000)!!.let { it.height > it.width })
            val t0 = count(null, Telephony.Mms.CONTENT_URI); runBlocking { Mms.send(st, fahad, "صورة مني", Uri.fromFile(f), -1) }; h.until("my picture") { h.shows("صورة مني") }
            h.ok("a picture being sent is stored at once, with its picture", count(null, Telephony.Mms.CONTENT_URI) == t0 + 1 && runBlocking { st.bytes(Att.read(last()!!.media).single().uri) } != null, last()?.status)
        }
        h.step("07-after-reading-again", false) { val n = runBlocking { st.dao.total() }; runBlocking { st.sync() }; h.ok("reading the phone again adds nothing twice", runBlocking { st.dao.total() } == n, n) }

        // ---- no network: the message stays, marked, and can be sent again
        h.step("08-no-network", false) {
            Seed.sh("cmd connectivity airplane-mode enable"); val off = System.currentTimeMillis() + 40_000
            while (System.currentTimeMillis() < off && "POWER_OFF" !in Seed.sh("dumpsys telephony.registry")) Thread.sleep(1000)
            Thread.sleep(4000)
            try {
                runBlocking { Sender.send(st, fahad, "بلا شبكة", -1) }
                h.until("the failure", 90_000) { last()?.let { it.body == "بلا شبكة" && it.status == St.FAILED } == true }
                h.settle(); h.shot("08-not-sent")
            } finally { Seed.sh("cmd connectivity airplane-mode disable"); Thread.sleep(9000) }
            h.hold("بلا شبكة", true); h.shot("08-not-sent-menu"); h.text("إعادة الإرسال")
            h.until("the second try", 90_000) { last()?.let { it.body == "بلا شبكة" && it.status != St.SENDING && it.status != St.FAILED } == true }
            h.ok("a failed message goes when sent again, and is there once", count("body = 'بلا شبكة'") == 1)
        }

        // ---- star, forward, delete one
        h.step("09-star", false) { h.hold("بلا شبكة", true); h.text("تمييز: لا تُحذف تلقائيًا"); h.until("the star") { last()?.star == true }; h.ok("a message is starred", true) }
        h.step("10-forward") { h.hold("بلا شبكة", true); h.text("إعادة توجيه"); h.until("the text in a new message") { h.has("اسم أو رقم") && h.shows("بلا شبكة") } }
        h.vm { it.stack.clear() }

        // ---- a reply from the notification
        val nm = h.ctx.getSystemService(NotificationManager::class.java); nm.cancelAll()
        h.step("11-reply", false) {
            val a = runBlocking { st.receive(fahad, "وينك؟", System.currentTimeMillis(), 0, -1).msg!!.also { Notifier.arrived(st, it) } }
            h.until("the notification") { nm.activeNotifications.isNotEmpty() }
            val n = nm.activeNotifications.first().notification; val act = n.actions.first { it.remoteInputs?.isNotEmpty() == true }
            val i = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND); RemoteInput.addResultsToIntent(act.remoteInputs, i, Bundle().apply { putCharSequence("text", "في الطريق") }); act.actionIntent.send(h.ctx, 0, i)
            h.until("the reply", 30_000) { last()?.let { it.mine && it.body == "في الطريق" } == true }
            h.ok("a reply from the notification is sent", true); h.until("read") { runBlocking { st.dao.get(a.id)?.read } == true }; h.ok("and the message is marked as read", true)
            h.until("the notification to go") { nm.activeNotifications.none { it.notification.actions?.any { x -> x.remoteInputs?.isNotEmpty() == true } == true } }; h.ok("and the notification goes", true)
        }

        // ---- a code can be marked as read, and that touches nothing else from the same sender
        nm.cancelAll()
        h.step("11-code-read", false) {
            fun arrive(text: String) = runBlocking { st.receive("NotiBank", text, System.currentTimeMillis(), 0, -1).msg!!.also { Notifier.arrived(st, it) } }
            fun isRead(id: Long) = runBlocking { st.dao.get(id)?.read } == true
            fun codes() = nm.activeNotifications.map { it.notification }.filter { n -> n.actions?.any { it.title == "نسخ الرمز" } == true }
            val bill = arrive("شراء\nبطاقة:1234\nمبلغ:SAR 90\nلدى:Noon"); val code = arrive("ننصح بعدم مشاركة الرمز لحمايتك من الاحتيال\nالرمز:305172\nبطاقة:1234\nمبلغ:SAR 90")
            h.ok("one is a notice, the other a code", bill.cat == Cat.SERVICE.id && code.cat == Cat.CODE.id && code.code == "305172")
            h.until("both notifications") { codes().size == 1 && nm.activeNotifications.size >= 2 }
            val n = codes().first(); h.ok("the title is the sender", n.extras.getCharSequence("android.title").toString() == "NotiBank", n.extras.getCharSequence("android.title"))
            h.ok("a late code shows in the folded text", n.extras.getCharSequence("android.text").toString() == "الرمز: ٣٠٥١٧٢", n.extras.getCharSequence("android.text"))
            n.actions.first { it.title == "تمييز كمقروء" }.actionIntent.send()
            h.until("the code to be read") { isRead(code.id) }; h.until("its notification to go") { codes().isEmpty() }
            h.ok("the notice stays unread, with its notification", !isRead(bill.id) && nm.activeNotifications.any { it.notification.extras.getCharSequence("android.title").toString() == "NotiBank" })
            val next = arrive("Your login OTP is 622779 and expires in 5 minutes."); h.until("the next code") { codes().size == 1 }
            h.ok("an early code keeps the message's own text", codes().first().extras.getCharSequence("android.text").toString().startsWith("Your login OTP is 622779"))
            androidx.test.uiautomator.UiDevice.getInstance(h.inst).openNotification(); Thread.sleep(2500); h.raw("11-code-notification"); androidx.test.uiautomator.UiDevice.getInstance(h.inst).pressBack(); Thread.sleep(800)
            codes().first().actions.first { it.title == "نسخ الرمز" }.actionIntent.send(); h.until("copied is read too") { isRead(next.id) }; h.ok("copying leaves the notice alone too", !isRead(bill.id))
        }

        // ---- a message for later: seen, cancelled, sent once at its time
        nm.cancelAll(); Thread.sleep(6000) // the notification that came down over the title goes
        h.step("12-waiting") { runBlocking { Sender.schedule(st, Sched(address = fahad, body = "تهنئة العيد", at = System.currentTimeMillis() + 86_400_000L, sub = -1)) }; h.until("the waiting message") { h.shows("تهنئة العيد") } }
        h.step("13-waiting-open") { h.text("تهنئة العيد", true); h.until("its sheet") { h.shows("إلغاء الرسالة") } }
        h.step("14-cancelled") { h.text("إلغاء الرسالة"); h.until("gone") { runBlocking { st.dao.nextScheduled() } == null }; h.ok("a waiting message can be cancelled", count("body = 'تهنئة العيد'") == 0) }
        h.step("15-due", false) {
            Seed.sh("appops set ${h.ctx.packageName} SCHEDULE_EXACT_ALARM allow")
            runBlocking { Sender.schedule(st, Sched(address = fahad, body = "في وقتها", at = System.currentTimeMillis() + 15_000, sub = -1)) }
            h.until("the alarm", 120_000) { count("body = 'في وقتها'") > 0 }; h.ok("a waiting message goes at its time", true)
            runBlocking { st.dao.addScheduled(Sched(address = fahad, body = "مرة واحدة", at = System.currentTimeMillis() - 1000, sub = -1)); (1..4).map { async(kotlinx.coroutines.Dispatchers.IO) { Sender.sendDue(st) } }.awaitAll() }
            Thread.sleep(1500); h.ok("it is never sent twice", count("body = 'مرة واحدة'") == 1, count("body = 'مرة واحدة'"))
        }

        // ---- another app hands over a number and a text
        h.step("16-from-another-app") {
            h.ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:0500000073")).putExtra("sms_body", "نص من تطبيق آخر").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setPackage(h.ctx.packageName))
            h.until("the new message") { h.shows("نص من تطبيق آخر") && (h.shows("0500000073") || h.shows("نورة")) }
        }
        h.vm { it.stack.clear() }

        // ---- backup and restore
        h.step("17-backup", false) {
            Seed.messages(h.ctx); runBlocking { st.sync() }
            val f = File(h.ctx.cacheDir, "test.risala"); val u = Uri.fromFile(f); val n = count()
            val saved = runBlocking { Backup.write(st, u, "كلمة-سر1".toCharArray()) }; h.ok("the file holds every message", saved == n, "$saved of $n, ${f.length() / 1024} KB")
            h.ok("a wrong password opens nothing", runBlocking { Backup.read(st, u, "غلط".toCharArray()) } == -1 && count() == n)
            h.ok("restoring over the same messages adds nothing", runBlocking { Backup.read(st, u, "كلمة-سر1".toCharArray()) } == 0 && count() == n)
            cr.delete(Telephony.Sms.CONTENT_URI, null, null); runBlocking { st.sync() }; h.ok("messages deleted elsewhere leave the lists", runBlocking { st.dao.total() } == count(null, Telephony.Mms.CONTENT_URI), runBlocking { st.dao.total() })
            val back = runBlocking { Backup.read(st, u, "كلمة-سر1".toCharArray()) }; h.ok("every message comes back on a new phone", back == n && count() == n, "$back of $n"); f.delete()
            h.ok("each conversation is in the list again", runBlocking { st.dao.threadOf(Norm.phoneKey(mum))?.let { st.dao.convIn(it) } } == 2 /* among people, and in the list of everything */, where(mum) + "; the other: " + where(fahad))
        }

        // ---- another app deletes the newest message; the phone gives its number to the next one
        h.step("17-number-used-again", false) {
            val u = cr.insert(Telephony.Sms.CONTENT_URI, android.content.ContentValues().apply { put("address", "0500000073"); put("body", "ستُحذف"); put("date", System.currentTimeMillis() - 5000); put("type", 1); put("read", 0) })!!; val id = android.content.ContentUris.parseId(u)
            runBlocking { st.sync() }; h.ok("it is in the lists", where("0500000073").contains("index 2"), where("0500000073"))
            cr.delete(u, null, null)
            val u2 = cr.insert(Telephony.Sms.CONTENT_URI, android.content.ContentValues().apply { put("address", "0500000051"); put("body", "رسالة أخرى"); put("date", System.currentTimeMillis()); put("type", 1); put("read", 0) })!!
            runBlocking { st.sync() }
            h.ok("the phone used the number again", android.content.ContentUris.parseId(u2) == id, "$id")
            h.ok("the new message is under its own sender", runBlocking { st.dao.lastIn(st.dao.threadOf(Norm.phoneKey("0500000051"))!!) }?.body == "رسالة أخرى" && where("0500000073").contains("index 1"), where("0500000073"))
            cr.update(u2, android.content.ContentValues().apply { put("read", 1) }, null, null); runBlocking { st.sync() }; h.ok("reading it in another app counts here", runBlocking { st.dao.lastIn(st.dao.threadOf(Norm.phoneKey("0500000051"))!!) }?.read == true)
        }

        // ---- deleting a whole conversation, with its pictures
        h.step("18-delete-chat", false) {
            val all = count(); val his = runBlocking { st.dao.allOfThread(st.dao.threadOf(key)!!).count { !it.mms } }
            val t = runBlocking { st.dao.threadOf(key)!! }; h.vm { it.pick(Tab.ALL); it.open(Page(Page.Kind.THREAD, t, fahad)) }; h.desc("المزيد"); h.shot("18-chat-menu"); h.text("حذف المحادثة"); h.shot("18-delete-chat"); h.text("حذف")
            h.until("the conversation to go", 30_000) { count("thread_id = $t") == 0 }; h.ok("a conversation is deleted from the phone, pictures too", count(null, Telephony.Mms.CONTENT_URI) == 0)
            h.ok("only that conversation is deleted", count() == all - his && runBlocking { st.dao.threadOf(Norm.phoneKey(mum))?.let { st.dao.convIn(it) } } == 2 /* among people, and in the list of everything */, "$all - $his = ${count()}; " + where(mum))
        }

        // ---- the app's own lock
        h.step("19-app-lock", false) {
            Seed.sh("locksettings set-pin 1234")
            try {
                // The phone asks for the fingerprint or PIN by itself, over the locked page.
                st.prefs.set { it.copy(appLock = true) }; runCatching { h.vm { it.appOpen = false; it.stack.clear() } }; Thread.sleep(3000); h.raw("19-locked")
                h.ok("no message shows while locked", runCatching { h.shows("أمي") }.getOrDefault(false) == false)
                Seed.sh("input text 1234"); Seed.sh("input keyevent 66"); h.until("the chats", 25_000) { h.shows("أمي") }; h.ok("it opens with the phone's PIN", true); h.shot("19-open")
                // Pictures in a private chat, while the phone has just been unlocked.
                val noura = "0500000073"; val nk = Norm.phoneKey(noura); val pic = ByteArrayOutputStream().also { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(142, 91, 208)) }.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
                fun pdu(t: String) = Pdu.message(Pdu.send(listOf("0500000001"), listOf(Pdu.Part("image/jpeg", "a.jpg", pic), Pdu.Part("text/plain", "t.txt", t.toByteArray())), "T79"))!!
                val dir = File(h.ctx.filesDir, "vault"); fun mms() = count(null, Telephony.Mms.CONTENT_URI)
                runBlocking { st.vault.create() }; st.prefs.set { it.copy(privateOn = true) }; nm.cancelAll()
                val m0 = mms(); runBlocking { Mms.keep(st, pdu("قبل النقل"), noura) }; val texts = count("address = '$noura'")
                h.ok("a chat with a picture moves into Private", runBlocking { st.makePrivate(st.dao.threadOf(nk)!!) } && mms() == m0 && count("address = '$noura'") == 0 && dir.listFiles()!!.size == 1, "${dir.listFiles()?.size}")
                h.ok("its new picture goes straight there, without a notification", runBlocking { nm.cancelAll(); Mms.keep(st, pdu("بعد النقل"), noura) } == null && mms() == m0 && nm.activeNotifications.isEmpty() && dir.listFiles()!!.size == 2)
                h.ok("the picture files are locked", dir.listFiles()!!.none { f -> f.readBytes().let { b -> (0 until b.size - 2).any { b[it] == 0xFF.toByte() && b[it + 1] == 0xD8.toByte() && b[it + 2] == 0xFF.toByte() } && Pictures.decode(b, 500) != null } })
                val hash = st.vault.hash(nk); h.vm { it.privateOpen = true; it.pick(Tab.PRIVATE); it.privateOpen = true; it.stack.add(Page(Page.Kind.PRIVATE_THREAD, a = hash)) }; h.until("the private picture's text") { h.shows("بعد النقل") }; Thread.sleep(1500); h.shot("20-private-picture")
                h.ok("moving back brings the pictures too", runBlocking { st.makePublic(hash) } && mms() == m0 + 2 && count("address = '$noura'") == texts && dir.listFiles()!!.isEmpty(), "${mms()} of ${m0 + 2}")
                h.ok("and they can be seen", runBlocking { st.dao.allOfThread(st.dao.threadOf(nk)!!).filter { it.media != null }.all { m -> st.bytes(Att.read(m.media).first().uri)?.size == pic.size } })
                st.prefs.set { it.copy(privateOn = false) }; h.vm { it.pick(Tab.ALL) }
            } finally { Seed.sh("locksettings clear --old 1234") }
            h.vm { it.appOpen = false }; h.until("the chats without a screen lock") { h.shows("أمي") }; h.ok("the app opens when the phone no longer has a lock", true); st.prefs.set { it.copy(appLock = false) }
        }
        h.finish()
    }
}

/** The first minute: nothing allowed yet, and later another app taking over. The script takes the permissions away first. */
@RunWith(AndroidJUnit4::class)
class Bare {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun bare() {
        val h = Harness(rule, "bare"); val st = h.st
        st.prefs.set { it.copy(onboarded = false, language = 1, theme = 1) }
        h.ok("the app is not the main one", !st.isDefault)
        h.scenario = ActivityScenario.launch(MainActivity::class.java)
        h.step("01-first-run") { h.until("the start") { h.shows("مرحبًا بك في رسالة") } }
        val dev = androidx.test.uiautomator.UiDevice.getInstance(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation())
        fun button(vararg ids: String) = ids.firstNotNullOfOrNull { dev.findObject(androidx.test.uiautomator.By.res(java.util.regex.Pattern.compile(".*:id/$it"))) }
        // The phone asks for one thing after another; the answer is «no» every time.
        h.text("التالي"); var asked = 0; val end = System.currentTimeMillis() + 60_000
        while (System.currentTimeMillis() < end && !runCatching { h.shows("كيف تحب التاريخ؟") }.getOrDefault(false)) {
            val no = button("permission_deny_button", "permission_deny_and_dont_ask_again_button", "button2")
            if (no != null) { runCatching { no.click(); asked++ }; Thread.sleep(900) } else Thread.sleep(300)
        }
        h.ok("the phone asked one thing after another", asked >= 2, asked)
        h.step("02-refused-goes-on") { h.until("the next step") { h.shows("كيف تحب التاريخ؟") } }
        h.step("02-clean") { h.text("التالي"); h.until("the last step") { h.shows("نحذف القديم بدلًا عنك؟") } }
        h.step("02-started") { h.text("ابدأ"); h.until("the app") { st.prefs.now.onboarded } }
        h.ok("still not the main one, and nothing deletes itself", !st.isDefault && !st.prefs.now.codesAuto && !st.prefs.now.adsAuto)
        st.prefs.set { it.copy(onboarded = true) }
        for (t in Tab.entries.filter { it != Tab.PRIVATE }) h.step("03-not-main-" + t.name.lowercase()) { h.vm { it.resumed(); it.pick(t) } }
        h.ok("it says that another app receives the messages", h.shows("تطبيق آخر يستقبل رسائلك"))
        h.step("04-new") { h.vm { it.stack.add(Page(Page.Kind.NEW)) } }
        h.step("05-search") { h.vm { it.stack.clear(); it.stack.add(Page(Page.Kind.SEARCH)) } }
        h.step("06-settings") { h.vm { it.stack.clear(); it.stack.add(Page(Page.Kind.SETTINGS)) } }
        h.finish()
    }
}
