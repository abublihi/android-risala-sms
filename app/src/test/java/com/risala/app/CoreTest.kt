package com.risala.app

import com.risala.app.core.Cat
import com.risala.app.core.Classifier
import com.risala.app.core.Hijri
import com.risala.app.core.Lang
import com.risala.app.core.Norm
import com.risala.app.core.Pdu
import com.risala.app.core.TextModel
import com.risala.app.core.weekOffset
import com.risala.app.data.Backup
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

class CoreTest {
    private val sorter = Classifier(TextModel.read(File("src/main/assets/model.bin").inputStream()))
    private fun rows(name: String) = File("src/test/resources/$name.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split("\t") }

    @Test fun companies() {
        fun kind(name: String, vararg texts: String) = com.risala.app.core.Company.run { byName(name) ?: byTexts(texts.toList()) }
        for (n in listOf("AlRajhiBank", "SNB-AlAhli", "alinma", "stc pay", "D360 Bank", "بنك الرياض", "Tamara")) assertEquals(n, 1, kind(n))
        for (n in listOf("SMSA", "Aramex", "noon", "HungerStation", "سمسا")) assertEquals(n, 2, kind(n))
        for (n in listOf("Absher", "MOH", "Tawakkalna", "ZATCA", "أبشر", "وزارة الصحة")) assertEquals(n, 3, kind(n))
        for (n in listOf("STC", "Mobily", "Zain", "شركة الكهرباء")) assertEquals(n, 4, kind(n))
        assertEquals(1, kind("Pay99", "شراء بمبلغ 20 ريال", "تم إيداع مبلغ 300 ريال")); assertEquals(2, kind("Go", "طلبك مع المندوب"))
        assertEquals(4, kind("Home", "صدرت فاتورتك لهذا الشهر")); assertEquals(3, kind("Info", "رخصتك تنتهي بعد ٣٠ يومًا")); assertEquals(9, kind("Clinic", "تذكير: موعدك يوم الأحد"))
        assertEquals(9, kind("Zainab Salon", "أهلًا بك"))
    }

    /** The share of right answers on hand-written messages, and what matters more: nothing important is up for automatic deletion. */
    @Test fun sorting() {
        val floor = mapOf("messages" to 0.97, "messages2" to 0.92, "messages3" to 0.85, "messages4" to 0.97, "messages5" to 0.97, "messages6" to 0.97)
        for ((file, least) in floor) {
            val all = rows(file); var right = 0
            for (r in all) {
                val v = sorter.classify(r[1], r[3], r[2] == "1")
                if (v.cat.name == r[0]) right++ else println("$file: wanted ${r[0]}, got ${v.cat} sure=${v.sure}: ${r[3]}")
                val deletes = v.sure && (v.cat == Cat.CODE || v.cat == Cat.AD || v.cat == Cat.SCAM)
                if (deletes) assertEquals("would be deleted by mistake: ${r[3]}", r[0], v.cat.name)
            }
            println("$file: $right of ${all.size}")
            assertTrue("$file: $right of ${all.size}", right >= all.size * least)
        }
    }

    /** Only advertisements belong under Ads. When in doubt a message stays where it is seen: Companies or People. */
    @Test fun onlyAdsAreUnderAds() {
        val wrong = (listOf("messages") + (2..6).map { "messages$it" }).flatMap(::rows).filter { it[0] != "AD" && sorter.classify(it[1], it[3], it[2] == "1").cat == Cat.AD }
        assertTrue(wrong.joinToString("\n") { it[3] }, wrong.isEmpty())
        // The same words inside other words, and a receipt sent from an advertising name.
        for (t in listOf("المنتج غير متوفر حاليا", "Do not forget the paper", "شركة النور المحدودة ترحب بك")) assertEquals(t, Cat.SERVICE, sorter.classify("Company", t, false).cat)
        assertEquals(Cat.SERVICE, sorter.classify("Shop-AD", "تم استلام طلبك رقم 5512", false).cat); assertEquals(Cat.AD, sorter.classify("Shop-AD", "شيء جديد بانتظارك", false).cat)
    }

    /** Bank notices written as a list. The first one was reported from a real phone, under Ads; the numbers are made up. */
    @Test fun bankNoticesAreNotAds() {
        val notices = listOf(
            "خصم: قسط تمويل شخصي\nمن: 1234\nالقسط: 1,500.00 SAR\nالمبلغ المتبقي: 45,000.00 SAR\n\u061c25/12/26 20:06",
            "خصم: قسط تمويل شخصي\nمن: \nالقسط:  SAR\nالمبلغ المتبقي:  SAR", "خصم: قسط تأجيري\nمن: 1234\nالمبلغ: 1,900 SAR", "خصم: رسوم خدمات\nمن: 1234\nمبلغ: 15 SAR",
            "خصم\nأمر مستدام\nمن: 1234\nالى: 5678\nمبلغ: 500 SAR", "سداد: بطاقة ائتمانية\nبطاقة: 1234\nمبلغ: 700 SAR\nالرصيد المتاح: 5,000 SAR", "Purchase\nCard: 1234\nAmount: SAR 80\nAt: SALE & OFFERS STORE",
        )
        for (t in notices) for (from in listOf("AlRajhiBank", "Bank-AD")) assertEquals("$from: $t", Cat.SERVICE, sorter.classify(from, t, false).cat)
        for (t in notices) assertTrue(t, sorter.classify("8001240000", t, false).cat != Cat.AD)
        assertEquals(Cat.AD, sorter.classify("AlRajhiBank", "تمويل شخصي بدون رسوم إدارية، قدم الآن واحصل على خصم 50%", false).cat)
    }

    @Test fun codesAreFound() {
        fun code(s: String) = sorter.classify("Bank", s, false).code
        assertEquals("482916", code("رمز التحقق هو 482916 صالح لمدة 5 دقائق"))
        assertEquals("334521", code("رمز التفعيل ٣٣٤٥٢١"))
        assertEquals("918273", code("لإتمام شراء بمبلغ 1,250.00 ريال استخدم الرمز 918273"))
        assertEquals("771203", code("الرقم السري المؤقت لبطاقة مدى المنتهية بـ 4432 هو 771203"))
        assertEquals("583920", code("G-583920 is your Google verification code."))
        assertEquals("123456", code("Your WhatsApp code: 123-456"))
    }

    /** A purchase code written as a list, with no space after the colon. Reported from a real phone; the numbers are made up. */
    @Test fun codesInBankLists() {
        for (code in listOf("305172", "4821", "1446")) for (card in listOf("1234", "**1234", "1234;مدى")) for (amount in listOf("SAR 150", "SAR 1,250.00", "5000")) for (from in listOf("AlRajhiBank", "Bank-AD", "8001240000")) {
            val v = sorter.classify(from, "ننصح بعدم مشاركة الرمز لحمايتك من الاحتيال\nالرمز:$code\nبطاقة:$card\nمبلغ:$amount\nلدى:Noon\nفي:26/12/29 21:01", false)
            assertEquals("$from $code $card $amount", Cat.CODE, v.cat); assertEquals(code, v.code)
        }
        assertEquals("305172", sorter.classify("Bank", "بطاقة:1234\nمبلغ:SAR 90\nالرمز:305172", false).code); assertEquals("305172", sorter.classify("Bank", "Code:305172\nCard:1234\nAmount:5000", false).code)
        // The same list without a code: a receipt, even when it warns about codes.
        for (t in listOf("شراء\nبطاقة:1234\nمبلغ:SAR 90\nلدى:Noon\nفي:26/12/29 21:01", "شراء إنترنت\nبطاقة:1234\nمبلغ:5000\nلا تشارك الرمز مع أحد", "حوالة واردة\nمن:4321\nالى:1234\nمبلغ:SAR 500")) {
            val v = sorter.classify("AlRajhiBank", t, false); assertEquals(t, Cat.SERVICE, v.cat); assertEquals(null, v.code)
        }
    }

    /** A message that is only a number, reported from a real phone (the number is made up). */
    @Test fun aNumberAloneIsACode() {
        for ((text, code) in listOf("305172" to "305172", "4821" to "4821", "٣٠٥١٧٢" to "305172", " 305-172 \n" to "305172", "`305172`" to "305172", "\u200f305172." to "305172", "30517264" to "30517264"))
            for (from in listOf("Bank", "Shop-AD", "700123")) { val v = sorter.classify(from, text, false); assertEquals("$from: $text", Cat.CODE, v.cat); assertEquals(code, v.code); assertTrue("never deleted by itself", !v.sure) }
        assertEquals(Cat.CODE, sorter.classify("+966500000009", "4821", false).cat)
        // From a contact, or someone the user answers, a number is part of a chat.
        assertEquals(Cat.PERSONAL, sorter.classify("0500000009", "4821", true).cat); assertEquals(Cat.PERSONAL, sorter.classify("0500000009", "305172", false, replied = true).cat)
        for (t in listOf("12", "150", "0500000001", "4821234", "50%", "1,500.00", "10:30", "28/12/2026", "2500 SAR", "+966112345678")) assertTrue(t, sorter.classify("0500000009", t, false).cat != Cat.CODE)
    }

    @Test fun contactsAreNeverSortedAway() { for (f in listOf("messages", "messages2", "messages3", "messages4", "messages5", "messages6")) for (r in rows(f)) assertEquals(Cat.PERSONAL, sorter.classify("0501234567", r[3], true).cat) }

    @Test fun sortingIsFast() {
        val all = rows("messages"); repeat(20) { all.forEach { sorter.classify(it[1], it[3], false) } }
        val t = System.nanoTime(); repeat(50) { all.forEach { sorter.classify(it[1], it[3], false) } }
        val us = (System.nanoTime() - t) / 1000.0 / 50 / all.size
        println("sorting: $us microseconds a message"); assertTrue("$us", us < 1000)
    }

    @Test fun pictureMessages() {
        val img = ByteArray(70_000) { (it * 7).toByte() }
        val b = Pdu.send(listOf("+966500000001"), listOf(Pdu.Part("text/plain", "text.txt", "السلام عليكم".toByteArray()), Pdu.Part("image/jpeg", "image.jpg", img)), "T1")
        val m = Pdu.message(b)!!
        assertEquals(Pdu.SEND_REQ, Pdu.typeOf(b)); assertEquals(listOf("+966500000001"), m.to); assertEquals(3, m.parts.size)
        assertEquals("السلام عليكم", String(m.parts[1].data)); assertArrayEquals(img, m.parts[2].data)
        assertNull(Pdu.notification(ByteArray(12) { 9 })); assertNull(Pdu.message(ByteArray(0)))
    }

    @Test fun dates() {
        val l = Lang(true); val d = LocalDate.of(2026, 12, 23)
        assertEquals("١٤ رجب (٧) ١٤٤٨", l.full(d)); assertEquals("٢٣ ديسمبر (١٢) ٢٠٢٦", l.other(d))
        val both = Lang(true, true, true)
        assertEquals("الأربعاء ١٤ رجب (٧) · ٢٣ ديسمبر (١٢)", both.head(d)); assertEquals("الأربعاء ١٤ رجب (٧) ١٤٤٨", l.head(d))
        val old = LocalDate.of(2026, 12, 15); val ms = old.atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals("٦ رجب\n١٥ ديسمبر", both.ago(ms, d)); assertEquals("٦ رجب", l.ago(ms, d)); assertEquals("15 December", Lang(false, false).ago(ms, d))
        assertEquals("اليوم ١٤ رجب (٧) · ٢٣ ديسمبر (١٢)", both.dayLabel(d, d)); assertEquals("اليوم ٢٣ ديسمبر (١٢)", Lang(true, false).dayLabel(d, d))
        assertEquals("٢٠٦ رسائل", l.messages(206)); assertEquals("١٤٧ رمزًا", l.codes(147)); assertEquals("إعلانين", l.ads(2))
        assertEquals(0, weekOffset(LocalDate.of(2026, 12, 19))); assertEquals(6, weekOffset(LocalDate.of(2026, 12, 18)))
        // Every day of ten years goes to Hijri and back.
        var x = LocalDate.of(2024, 1, 1); repeat(3650) { val h = Hijri.of(x); assertEquals(x, Hijri.toGregorian(h.year, h.month, h.day)); x = x.plusDays(1) }
    }

    @Test fun searchWords() {
        assertTrue("موعد" in Norm.words(Norm.index("الموعد يوم الأحد")))
        assertEquals("احمد* ٥".replace("٥", "5*"), Norm.query("أحمد ٥")); assertNull(Norm.query(" ؟ "))
        assertEquals(listOf(7..10), Norm.marks("أنت: الموعد بكرة", "موعد"))
        assertEquals(Norm.phoneKey("0501234567"), Norm.phoneKey("+966 50 123 4567"))
    }

    @Test fun backupNeedsItsPassword() {
        val o = ByteArrayOutputStream(); val text = "{\"v\":1,\"x\":\"رسالة\"}".toByteArray()
        Backup.seal(text, "secret1".toCharArray(), o)
        assertArrayEquals(text, Backup.unseal(o.toByteArray().inputStream(), "secret1".toCharArray()))
        assertNull(Backup.unseal(o.toByteArray().inputStream(), "wrong".toCharArray()))
        assertTrue("رسالة" !in String(o.toByteArray()))
    }
}
