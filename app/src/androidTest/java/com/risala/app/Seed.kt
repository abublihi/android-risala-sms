package com.risala.app

import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream

/** Puts invented people and messages on the test phone. */
object Seed {
    private const val MIN = 60_000L; private const val HOUR = 60 * MIN; private const val DAY = 24 * HOUR
    val inst = InstrumentationRegistry.getInstrumentation()

    fun sh(c: String): String = inst.uiAutomation.executeShellCommand(c).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().toString(Charsets.UTF_8) }

    private fun face(bg: Int, fg: Int): ByteArray {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = fg; c.drawCircle(48f, 100f, 42f, p); c.drawCircle(48f, 42f, 26f, p); p.color = 0xFFE9BE98.toInt(); c.drawOval(33f, 24f, 63f, 60f, p)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    fun people(ctx: Context) {
        val list = listOf(Triple("أمي", "+966 50 000 0045", face(0xFFF3D9C4.toInt(), 0xFF8E5B6B.toInt())), Triple("فهد", "0500000018", face(0xFFBFD9D0.toInt(), 0xFF2B4A41.toInt())),
            Triple("نورة", "0500000073", face(0xFFCFE0EE.toInt(), 0xFF2F5F86.toInt())), Triple("خالد من العمل", "0500000029", face(0xFFE6DDC4.toInt(), 0xFF3F6E8C.toInt())),
            Triple("أبو سعد السباك", "0500000066", null), Triple("سارة", "0500000051", null))
        inst.uiAutomation.adoptShellPermissionIdentity("android.permission.WRITE_CONTACTS", "android.permission.READ_CONTACTS")
        try {
            ctx.contentResolver.delete(ContactsContract.RawContacts.CONTENT_URI, null, null)
            for ((n, num, pic) in list) {
                val ops = arrayListOf(
                    ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI).withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null).withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build(),
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference("raw_contact_id", 0).withValue("mimetype", ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE).withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, n).build(),
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference("raw_contact_id", 0).withValue("mimetype", ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE).withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, num).withValue(ContactsContract.CommonDataKinds.Phone.TYPE, 2).build(),
                )
                if (pic != null) ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference("raw_contact_id", 0).withValue("mimetype", ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE).withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, pic).build()
                ctx.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            }
        } finally { inst.uiAutomation.dropShellPermissionIdentity() }
    }

    private fun row(a: String, body: String, ago: Long, mine: Boolean = false, read: Boolean = true) = ContentValues().apply {
        put(Telephony.Sms.ADDRESS, a); put(Telephony.Sms.BODY, body); put(Telephony.Sms.DATE, System.currentTimeMillis() - ago); put(Telephony.Sms.READ, if (read) 1 else 0); put(Telephony.Sms.SEEN, 1)
        put(Telephony.Sms.TYPE, if (mine) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_INBOX)
    }

    fun messages(ctx: Context, extra: Int = 0) {
        // The phone takes a moment to make the app its messaging app, and until then it drops what the app writes.
        for (i in 1..60) { if (Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName) break; Thread.sleep(500) }
        val cr = ctx.contentResolver; cr.delete(Telephony.Sms.CONTENT_URI, null, null)
        val mum = "+966500000045"; val r = ArrayList<ContentValues>()
        r += row(mum, "كيف كان يومك؟", DAY + 3 * HOUR); r += row(mum, "الحمد لله، طويل شوي بس طيب. أمر عليكم بكرة", DAY + 2 * HOUR, true)
        r += row(mum, "جبت الخبز والحليب، تبين شي ثاني؟", 3 * DAY, true); r += row(mum, "لا يا قلبي، سلمت", 3 * DAY - 5 * MIN)
        r += row(mum, "ننتظرك على العشاء", 14 * MIN, read = false); r += row(mum, "لا تنسَ تجيب الخبز وأنت راجع", 12 * MIN, read = false)
        r += row("0500000018", "وين بنجتمع اليوم؟", 3 * HOUR); r += row("0500000018", "تمام، نلتقي بعد المغرب", 2 * HOUR, true)
        r += row("0551112233", "شحنتك معلقة، ادفع الرسوم عبر http://track-pay.example خلال ٢٤ ساعة", 5 * HOUR)
        r += row("0500000073", "وصلت الصور، شكرًا لك https://example.com/album", DAY + HOUR); r += row("0500000066", "الموعد بكرة الساعة ١٠ مناسب", DAY + 5 * HOUR, true)
        r += row("0500000029", "ممكن نغيّر موعد الاجتماع إلى الأحد؟", 4 * DAY); r += row("0500000051", "الله يسعدك، ما قصرت", 6 * DAY); r += row("0509998030", "السلام عليكم، السيارة متوفرة؟", 8 * DAY)
        r += row("AlBank", "شراء بمبلغ 84.00 ريال من بطاقة مدى *4432 لدى بقالة الحي", HOUR, read = false); r += row("AlBank", "رمز التحقق 482916 لإتمام عملية الشراء. لا تشاركه مع أحد", 2 * MIN)
        r += row("Shipping", "شحنتك رقم 7788120034 مع المندوب، وسيتم تسليمها اليوم", 6 * HOUR); r += row("Electric", "فاتورتك لهذا الشهر بمبلغ 312.40 ريال جاهزة", DAY + HOUR)
        r += row("Clinic", "تذكير: موعدك يوم الأحد الساعة 10:30 صباحًا", DAY + 4 * HOUR); r += row("School", "اجتماع أولياء الأمور يوم الاثنين الساعة السابعة مساءً", 4 * DAY)
        r += row("Store", "رمز الدخول 7719", 2 * HOUR); r += row("Mail", "Your verification code is 224910", 7 * HOUR); r += row("Taxi", "كود التفعيل الخاص بك 4417", 20 * HOUR)
        r += row("Sofa-AD", "خصم ٣٠٪ على غرف النوم حتى نهاية الأسبوع", 3 * HOUR); r += row("Perfume-AD", "اشترِ واحدًا والثاني مجانًا", 4 * HOUR); r += row("Burger-AD", "وجبة عائلية بنصف السعر", 2 * DAY); r += row("Gym-AD", "اشتراك ثلاثة أشهر بسعر شهرين", 3 * DAY)
        val from = listOf("AlBank" to "رمز التحقق ", "Store" to "رمز الدخول ", "Mail" to "verification code ", "Taxi" to "كود التفعيل ", "Gov" to "رمز الدخول ")
        for (i in 0 until 147) from[i % from.size].let { (a, b) -> r += row(a, b + (100000 + i * 977 % 899999), 3 * DAY + i * 15 * HOUR) }
        for (i in 0 until 32) r += row(listOf("Sofa-AD", "Perfume-AD", "Burger-AD", "Gym-AD", "Phones-AD")[i % 5], "عرض رقم ${i + 1}: خصم ${10 + i % 6 * 5}٪", 9 * DAY + i * 26 * HOUR)
        for (i in 0 until 24) r += row("Shipping", "تم تسليم شحنتك رقم ${77880000 + i}. شكرًا لك", 5 * DAY + i * 40 * HOUR)
        // A phone with years of messages, for the speed check.
        for (i in 0 until extra) r += when (i % 4) { 0 -> row("AlBank", "شراء بمبلغ ${i % 900}.50 ريال من بطاقة مدى *4432", 40 * DAY + i * 20 * MIN); 1 -> row("Gov", "رمز الدخول ${100000 + i}", 40 * DAY + i * 20 * MIN); 2 -> row("05${10000000 + i % 300}", "مرحبا، رسالة رقم $i عن الموعد", 40 * DAY + i * 20 * MIN); else -> row("Phones-AD", "خصم اليوم $i", 40 * DAY + i * 20 * MIN) }
        r.chunked(400).forEach { cr.bulkInsert(Telephony.Sms.CONTENT_URI, it.toTypedArray()) }
    }
}
