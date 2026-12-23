package com.risala.app.core

/** Where a message belongs. The numbers are stored, so they never change. */
enum class Cat(val id: Int) {
    PERSONAL(0), SERVICE(1), CODE(2), AD(3), SCAM(4), BLOCKED(5);
    companion object { fun of(id: Int) = entries.firstOrNull { it.id == id } ?: PERSONAL }
}

/** What a message contains, for the search filters. */
object Flag {
    const val LINK = 1
    const val PHONE = 2
    const val AMOUNT = 4
    const val APPOINTMENT = 8
    const val DELIVERED = 16
    const val IMAGE = 32
}

/** Why a message looks like fraud; the app shows these to the user. */
enum class Why { LINK, SHORT_LINK, ODD_LINK, UNKNOWN_SENDER, URGENT, PAYMENT, PRIZE, ASKS_SECRET, IMPERSONATES, ACCOUNT_THREAT }

/**
 * @property sure true only when a clear rule decided. Automatic deletion touches nothing else.
 * @property code the one-time code, when there is one
 */
data class Verdict(
    val cat: Cat,
    val sure: Boolean,
    val flags: Int = 0,
    val code: String? = null,
    val why: List<Why> = emptyList(),
)

/**
 * Sorts messages on the phone: clear rules first, then a very small text model for what they leave open.
 * It keeps no state, so it can run on any thread.
 */
class Classifier(private val model: TextModel? = null) {

    private val rLink = Regex("""(?:https?://|www\.)[^\s<>"«»]+|\b(?:[a-z0-9-]{1,40}\.)+(?:com|net|org|sa|ae|kw|qa|bh|om|eg|jo|io|co|me|ly|gl|xyz|top|info|click|link|site|online|shop|store|app|live|vip|icu|cc|ru|cn|tk|ml|ga|cf|buzz|club|example|page|dev|us|uk|to|gd|gy|at)\b(?:/[^\s<>"«»]*)?""")
    private val shorteners = setOf("bit.ly", "tinyurl.com", "t.co", "goo.gl", "is.gd", "cutt.ly", "rb.gy", "rebrand.ly", "ow.ly", "shorturl.at", "t.ly", "s.id", "tiny.cc", "v.gd", "lnkd.in", "short.gy", "bl.ink")
    /** Places people really share with each other. */
    private val trusted = setOf("maps.app.goo.gl", "goo.gl/maps", "maps.google.com", "maps.apple.com", "g.co", "youtu.be", "youtube.com", "wa.me", "x.com", "instagram.com", "haraj.com.sa", "google.com")
    private val oddTlds = setOf("xyz", "top", "click", "link", "site", "online", "icu", "cc", "ru", "cn", "tk", "ml", "ga", "cf", "buzz", "club", "vip", "live", "info", "example", "page")
    private val rPhone = Regex("""(?<![\d.])(?:\+?\d{1,3}[ -]?)?(?:05\d|5\d|0?1[1-9]|9200|800|0\d{2,3})[ -]?\d{3}[ -]?\d{3,4}(?![\d.])""")
    private val rAmount = Regex("""(?:\b(?:sar|sr|usd|aed|kwd|qar|bhd|omr|egp|jod|eur|gbp)\b\.? ?|[$€£﷼] ?)\d[\d,.]*|\d[\d,.]* ?(?:ريال|ر\.س|رس\b|درهم|دينار|جنيه|دولار|يورو|هلله|﷼|(?:sar|sr|usd|aed|kwd|qar|bhd|omr|egp|jod|eur|gbp)\b)""")
    private val rCode = Regex("""(?<![\w.,/:*#+-])(?:[a-z]{1,2}-)?(\d{3}[ -]\d{3}|\d{4,8})(?![\d/:*]|[.,]\d|-\d{2,})""")

    private class Words(vararg words: String) {
        private val list = words.map { Norm.text(it) }
        fun count(t: String) = list.count { it in t }
        fun any(t: String) = list.any { it in t }
        fun nearest(t: String, at: IntRange): Int {
            var best = Int.MAX_VALUE
            for (w in list) {
                var i = t.indexOf(w)
                while (i >= 0) {
                    val d = if (i > at.last) i - at.last else if (i + w.length <= at.first) at.first - (i + w.length) else 0
                    if (d < best) best = d
                    i = t.indexOf(w, i + 1)
                }
            }
            return best
        }
    }

    private val codeStrong = Words("رمز التحقق", "رمز تحقق", "كود التحقق", "رمز الدخول", "رمز التفعيل", "كود التفعيل", "رمز التأكيد", "رمز الأمان", "رمز لمرة واحدة", "لمرة واحدة", "الرمز السري", "السري المؤقت", "رمزك هو", "كلمة المرور المؤقتة", "كلمة مرور مؤقتة", "كلمة المرور لمرة", "رقم التحقق", "رمز المصادقة", "رمز التوثيق", "otp", "verification code", "security code", "one-time", "one time pass", "passcode", "login code", "confirmation code", "authentication code", "activation code", "verify code", "2fa", "sign-in code", "access code")
    private val codeWeak = Words("رمز", "كود", "الرمز", "code", "pin", "تفعيل", "التحقق", "كلمة المرور", "الرقم السري", "password", "verify", "to log in", "to sign in", "لتسجيل الدخول")
    private val pickup = Words("رمز الاستلام", "كود الاستلام", "رمز التسليم", "رقم الاستلام", "pickup code", "pick-up code", "collection code", "delivery code", "رمز الخزانة", "locker")
    private val promo = Words("كود خصم", "كود الخصم", "رمز الخصم", "كوبون", "الكوبون", "بروموكود", "promo", "coupon", "discount code", "voucher", "استخدم كود", "استخدم الكود", "استخدمي كود", "use code")
    private val notCode = Words("تنتهي ب", "المنتهية ب", "المنتهي ب", "ينتهي ب", "ending", "ends with", "رقم الطلب", "طلب رقم", "رقم الفاتورة", "رقم الشحنة", "شحنة رقم", "رقم العملية", "order", "invoice", "ref", "tracking", "رقم البلاغ", "رقم التذكرة", "ticket", "الحساب", "account", "بطاقة رقم", "card")

    private val urgent = Words("فورا", "حالا", "عاجل", "خلال ٢٤ ساعة", "خلال 24", "خلال ساعة", "خلال ساعات", "آخر فرصة", "اليوم فقط", "قبل الإيقاف", "سيتم إيقاف", "سيتم حظر", "سيتم إلغاء", "لتفادي", "لتجنب", "urgent", "immediately", "within 24", "final notice", "last warning", "act now", "will be suspended", "will be closed", "expires today", "سيتم إعادتها", "will be returned")
    private val payWords = Words("ادفع", "سدد", "سداد الرسوم", "دفع الرسوم", "الرسوم", "رسوم", "تسديد", "حول المبلغ", "تحويل مبلغ", "pay ", "payment", "fee", "customs", "الجمارك", "غرامة", "مخالفة")
    private val prize = Words("ربحت", "فزت", "مبروك", "جائزة", "الفائز", "سحب على", "هدية نقدية", "you won", "you have won", "winner", "prize", "congratulations", "lottery", "gift card", "مليون", "أرباح يومية", "دخل يومي", "استثمر", "الاستثمار", "فرصة استثمار", "استثمار في", "أرباح", "تداول", "عملات رقمية", "bitcoin", "crypto", "قرض", "قروض", "تمويل بدون", "سداد مديونيات", "بدون كفيل", "وظيفة عن بعد", "راتب يومي", "work from home", "earn ", "part-time job", "part time job", "دوام جزئي من البيت")
    private val secret = Words("أرسل الرمز", "ارسل رمز", "أرسل لي الرمز", "زودنا بالرمز", "أعطني الرمز", "ارسل الكود", "عطني الكود", "وصلك كود", "وصلك رمز", "رقم البطاقة", "الرقم السري للبطاقة", "بياناتك البنكية", "send me the code", "send the code", "card number", "bank details", "your pin", "share the code")
    private val threat = Words("تم إيقاف", "تم تعليق", "تم تجميد", "إيقاف بطاقتك", "إيقاف حسابك", "حسابك معلق", "تجميد حسابك", "تحديث بياناتك", "حدث بياناتك", "تحديث معلوماتك", "تحديث البيانات", "شحنتك معلقة", "شحنتك متوقفة", "تعذر تسليم", "لم نتمكن من تسليم", "has been suspended", "has been blocked", "has been locked", "on hold", "update your", "verify your account", "confirm your", "could not be delivered", "unable to deliver", "failed delivery", "unusual activity")
    /** «Mum, I lost my phone, send money»: a new number, a reason and a transfer, together. */
    private val family = Words("انا ولدك", "انا بنتك", "يمه", "يبه", "انا اخوك", "انا اختك", "hi mum", "hi mom", "hi dad", "it's me")
    private val lostPhone = Words("جوالي انكسر", "جوالي خرب", "جوالي ضاع", "رقمي الجديد", "رقم صاحبي", "رقم جديد", "lost my phone", "broke my phone", "new number")
    private val sendMoney = Words("حول لي", "حولي", "حوللي", "ارسل لي فلوس", "سلفني", "احتاج مبلغ", "send me money", "send money", "transfer me")
    private val contactMe = Words("تواصل", "راسلنا", "راسلني", "whatsapp", "واتساب", "telegram", "تيليجرام", "message me", "contact us", "contact me")
    private val brands = Words("البنك", "مصرف", "الراجحي", "الأهلي", "الإنماء", "بنك", "أبشر", "ابشر", "نفاذ", "سداد", "البريد السعودي", "سبل", "أرامكس", "سمسا", "ساما", "وزارة", "الجمارك", "الضمان", "حساب المواطن", "stc", "اس تي سي", "absher", "nafath", "bank", "aramex", "smsa", "dhl", "fedex", "saudi post", "customs", "paypal", "apple", "netflix", "whatsapp", "واتساب", "الدعم الفني")
    private val stop = Words("لن نطلب", "لا تشارك", "لا تعط", "do not share", "never share", "don't share", "لا تفصح", "عدم مشاركة", "عدم الإفصاح")

    private val adWords = Words("خصم", "خصومات", "تخفيض", "تخفيضات", "عرض خاص", "عروض", "عرضنا", "العرض", "أقوى العروض", "مجانا", "هدية مع", "تسوق", "تسوقي", "اشتر", "كاش باك", "استرداد نقدي", "لفترة محدودة", "محدودة", "وفر", "بنصف السعر", "نصف السعر", "تصفية", "أسعار تبدأ", "ابتداء من", "يبدأ من", "سارع", "اطلب الآن", "احجز الآن", "سجل الآن", "اشترك الآن", "حمل التطبيق", "زورونا", "افتتاح", "جديدنا", "تشكيلة", "sale", "% off", "off ", "discount", "offer", "deal", "free ", "shop now", "buy ", "limited time", "save ", "cashback", "new collection", "download the app", "book now", "order now", "subscribe now", "الجمعة البيضاء", "اليوم الوطني", "black friday", "white friday", "clearance", "للبيع", "احجزي", "سجلي", "سجل اهتمامك", "أسعار تنافسية", "أفضل الأسعار", "أرخص الأسعار", "بأقل الأسعار", "هذا الأسبوع فقط", "فقط هذا الأسبوع", "لا تفوتك", "لا يفوتك", "لا تفوت", "بسعر ", "لدينا", "تمويل شخصي", "بدون فوائد", "لأول", "احصل على", "احصلي على", "جميع الفروع", "for sale", "get ", "ends soon", "ends sunday", "exclusive")
    /** Words of people talking to each other; an offer from a private number needs none of these. */
    private val personal = Words("السلام عليكم", "هل فيها", "إعلانك", "إعلانك في", "حراج", "يا غالي", "أخوي", "ابشر", "تم وصلت", "is this still", "still available")
    private val optOut = Words("لإلغاء الاشتراك", "لإيقاف الرسائل", "للإلغاء أرسل", "لإلغاء الرسائل", "إلغاء الإشتراك", "unsubscribe", "opt out", "opt-out", "to stop", "reply stop", "stop to")

    private val serviceWords = Words("شراء", "سحب", "إيداع", "حوالة", "حواله", "رصيد", "رصيدك", "فاتورة", "فاتورتك", "المبلغ المستحق", "سداد فاتورة", "تم خصم", "تم تحويل", "تم الدفع", "عملية", "بطاقة", "مدى", "مشتريات", "موعدك", "موعد", "تذكير", "حجزك", "شحنتك", "شحنة", "طلبك", "الطلب", "المندوب", "تم تسليم", "تم التسليم", "تم إصدار", "تم استلام", "تم تجديد", "صلاحية", "باقتك", "الباقة", "استهلاك", "مخالفة مرورية", "وصفتك", "نتيجة", "التقرير", "الاختبار", "الطالب", "ولي الأمر", "purchase", "withdrawal", "deposit", "transfer", "balance", "invoice", "bill", "appointment", "reminder", "booking", "shipment", "your order", "delivered", "out for delivery", "transaction", "debited", "credited", "statement", "renewed", "flight", "check-in")
    private val apptWords = Words("موعد", "موعدك", "حجزك", "الحجز", "تذكير", "رحلتك", "جلسة", "اجتماع", "appointment", "booking", "reservation", "flight", "check-in", "meeting")
    private val doneWords = Words("تم تسليم", "تم التسليم", "تم توصيل", "تم التوصيل", "تم استلام الشحنة", "تم استلام طلبك", "has been delivered", "was delivered", "delivered successfully", "order delivered")

    /**
     * @param contact the sender is in the phone's contacts
     * @param replied the user has written to this sender before
     * @param rule the category the user chose for this sender by moving a message
     * @param home the phone's own country code, digits only («966»)
     */
    fun classify(address: String, body: String, contact: Boolean, replied: Boolean = false, rule: Cat? = null, home: String = "966"): Verdict {
        val t = Norm.text(body)
        val links = rLink.findAll(t).map { it.value }.toList()
        val bare = if (links.isEmpty()) t else rLink.replace(t, " ")
        var flags = 0
        if (links.isNotEmpty()) flags = flags or Flag.LINK
        val hasDigit = bare.any { it in '0'..'9' }
        val amount = hasDigit && rAmount.containsMatchIn(bare)
        if (amount) flags = flags or Flag.AMOUNT
        if (hasDigit && rPhone.containsMatchIn(bare)) flags = flags or Flag.PHONE
        if (apptWords.any(bare)) flags = flags or Flag.APPOINTMENT
        if (doneWords.any(bare)) flags = flags or Flag.DELIVERED

        if (rule != null) return Verdict(rule, true, flags, if (rule == Cat.CODE) findCode(bare)?.first else null)
        if (contact || replied) return Verdict(Cat.PERSONAL, true, flags)

        val a = address.trim()
        val named = a.any { it.isLetter() }
        val digits = a.count { it.isDigit() }
        val business = named || digits in 1..6
        val up = a.uppercase()

        // Saudi rule: a sender that advertises ends in -AD (some networks put it first, or with a space).
        if (named && (up.endsWith("-AD") || up.endsWith(" AD") || up.startsWith("AD-") || up.startsWith("AD "))) return Verdict(Cat.AD, true, flags)

        val scam = fraud(bare, links.filterNot { l -> trusted.any { host(l) == it || host(l).endsWith(".$it") } }, a, business, home)
        if (scam.first >= (if (business) 7 else 5)) return Verdict(Cat.SCAM, scam.first >= 7, flags, null, scam.second)

        if (hasDigit && !promo.any(bare)) {
            findCode(bare)?.takeIf { business || it.second }?.let { (code, strong) ->
                val isPickup = pickup.any(bare)
                // A parcel's pick-up code can be needed for days, so it is never deleted by itself.
                return Verdict(Cat.CODE, strong && !isPickup && links.size <= 1, flags, code)
            }
        }

        var ad = adWords.count(bare) * 2
        if (promo.any(bare)) ad += 3
        if (optOut.any(bare)) ad += 4
        if (Regex("""\d ?%|% ?\d""").containsMatchIn(bare)) ad += 2
        if (links.isNotEmpty()) ad += 1
        val service = serviceWords.count(bare) * 2 + (if (amount) 1 else 0)
        if (ad >= 4 && ad > service && (business || !personal.any(bare))) return Verdict(Cat.AD, ad >= 8 && service <= 2, flags)
        if (business && service >= 2) return Verdict(Cat.SERVICE, true, flags)

        val guess = model?.predict(t)
        if (guess != null && guess.p >= 0.7f) {
            if (guess.cat == Cat.SCAM && !business && scam.first >= 2) return Verdict(Cat.SCAM, false, flags, null, scam.second)
            if (guess.cat == Cat.AD && (business || links.isNotEmpty() || ad > 0)) return Verdict(Cat.AD, false, flags)
        }
        return Verdict(if (business) Cat.SERVICE else Cat.PERSONAL, false, flags)
    }

    private fun host(link: String) = link.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/').substringBefore('?').substringBefore(':')

    /** The code and whether the words around it leave no doubt. */
    private fun findCode(t: String): Pair<String, Boolean>? {
        val strong = codeStrong.any(t) || pickup.any(t)
        if (!strong && !codeWeak.any(t)) return null
        val money = rAmount.findAll(t).map { it.range }.toList()
        val phones = rPhone.findAll(t).map { it.range }.toList()
        var best: Pair<String, Int>? = null
        for (m in rCode.findAll(t)) {
            val g = m.groups[1] ?: continue
            if (money.any { g.range.first in it } || phones.any { g.range.first in it }) continue
            val before = t.substring((g.range.first - 22).coerceAtLeast(0), g.range.first).let { b -> b.substring(b.indexOfLast { it in '0'..'9' } + 1) }
            if (notCode.any(before) && !codeStrong.any(before) && !codeWeak.any(before.takeLast(10))) continue
            val v = g.value.filter { it.isDigit() }
            // A year next to a date is not a code unless the word «رمز» is right beside it.
            val near = minOf(codeStrong.nearest(t, g.range), codeWeak.nearest(t, g.range), pickup.nearest(t, g.range))
            if (v.length == 4 && (v.startsWith("14") || v.startsWith("20")) && near > 6) continue
            if (near > 60) continue
            if (best == null || near < best.second) best = v to near
        }
        return best?.let { it.first to strong }
    }

    private fun fraud(t: String, links: List<String>, address: String, business: Boolean, home: String): Pair<Int, List<Why>> {
        val why = ArrayList<Why>()
        var s = 0
        if (links.isNotEmpty()) {
            s += 2
            val hosts = links.map(::host)
            when {
                hosts.any { it in shorteners } -> { s += 2; why += Why.SHORT_LINK }
                hosts.any { it.substringAfterLast('.') in oddTlds } -> { s += 2; why += Why.ODD_LINK }
                else -> why += Why.LINK
            }
        }
        if (!business) {
            s += 1; why += Why.UNKNOWN_SENDER
            val d = address.filter { it.isDigit() }.removePrefix("00")
            if ((address.startsWith("+") || address.startsWith("00")) && !d.startsWith(home)) s += 1
        }
        if (threat.any(t)) { s += 2; why += Why.ACCOUNT_THREAT }
        if (urgent.any(t)) { s += 1; why += Why.URGENT }
        if (payWords.any(t)) { s += 1; why += Why.PAYMENT }
        if (prize.any(t)) { s += 2; why += Why.PRIZE }
        if (secret.any(t) && !stop.any(t)) { s += 4; why += Why.ASKS_SECRET }
        if (!business && family.any(t) && sendMoney.any(t) && (lostPhone.any(t) || urgent.any(t))) { s += 4; why += Why.ASKS_SECRET }
        if (!business && brands.any(t)) { s += 1; why += Why.IMPERSONATES }
        // A registered company name with an ordinary link is not fraud, whatever it says about fees.
        if (business && why.none { it == Why.SHORT_LINK || it == Why.ODD_LINK || it == Why.ASKS_SECRET }) s = minOf(s, 4)
        // Someone unknown who only mentions a bank or a fee, with nothing to press and nothing asked.
        if (!business && links.isEmpty() && Why.ASKS_SECRET !in why && Why.PRIZE !in why && Why.ACCOUNT_THREAT !in why) s = minOf(s, 3)
        // Promises of profit from a stranger who wants to be contacted.
        if (!business && Why.PRIZE in why && contactMe.any(t)) s += 2
        return s to why
    }
}
