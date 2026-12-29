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
    companion object {
        /** Goes up when the rules change, so that messages already in the index are sorted again. */
        const val RULES = 5
    }

    private val rLink = Regex("""(?:https?://|www\.)[^\s<>"«»]+|\b(?:[a-z0-9-]{1,40}\.)+(?:com|net|org|sa|ae|kw|qa|bh|om|eg|jo|io|co|me|ly|gl|xyz|top|info|click|link|site|online|shop|store|app|live|vip|icu|cc|ru|cn|tk|ml|ga|cf|buzz|club|example|page|dev|us|uk|to|gd|gy|at)\b(?:/[^\s<>"«»]*)?""")
    private val shorteners = setOf("bit.ly", "tinyurl.com", "t.co", "goo.gl", "is.gd", "cutt.ly", "rb.gy", "rebrand.ly", "ow.ly", "shorturl.at", "t.ly", "s.id", "tiny.cc", "v.gd", "lnkd.in", "short.gy", "bl.ink")
    /** Places people really share with each other. */
    private val trusted = setOf("maps.app.goo.gl", "goo.gl/maps", "maps.google.com", "maps.apple.com", "g.co", "youtu.be", "youtube.com", "wa.me", "x.com", "instagram.com", "haraj.com.sa", "google.com")
    private val oddTlds = setOf("xyz", "top", "click", "link", "site", "online", "icu", "cc", "ru", "cn", "tk", "ml", "ga", "cf", "buzz", "club", "vip", "live", "info", "example", "page")
    private val rPhone = Regex("""(?<![\d.])(?:\+?\d{1,3}[ -]?)?(?:05\d|5\d|0?1[1-9]|9200|800|0\d{2,3})[ -]?\d{3}[ -]?\d{3,4}(?![\d.])""")
    private val rAmount = Regex("""(?:\b(?:sar|sr|usd|aed|kwd|qar|bhd|omr|egp|jod|eur|gbp)\b\.? ?|[$€£﷼] ?)\d[\d,.]*|\d[\d,.]* ?(?:ريال|ر\.س|رس\b|درهم|دينار|جنيه|دولار|يورو|هلله|﷼|(?:sar|sr|usd|aed|kwd|qar|bhd|omr|egp|jod|eur|gbp)\b)""")
    private val rCode = Regex("""(?<![\w.,/*#+-])(?<!\d:)(?:[a-z]{1,2}-)?(\d{3}[ -]\d{3}|\d{4,8})(?![\d/:*]|[.,]\d|-\d{2,})""")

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

    /**
     * Phrases with a weight, matched as whole words: «وفر» is not found inside «متوفر», nor "get" inside "forget".
     * An Arabic word may carry «و، ف، ب، ك، ل، ال» in front. A stretch of text counts once, for its longest phrase.
     */
    private class Signs(vararg groups: Pair<Int, String>) {
        private class Sign(val text: String, val weight: Int)
        private val all = groups.flatMap { (w, list) -> list.split('|').map { Sign(Norm.text(it), w) } }.sortedByDescending { it.text.length }

        /** What speaks for an advertisement (positive weights) and against it (negative ones). */
        fun weigh(t: String): Pair<Int, Int> {
            var plus = 0; var minus = 0
            val taken = java.util.BitSet(t.length)
            for (s in all) {
                var i = t.indexOf(s.text); var counted = false
                while (i >= 0) {
                    val end = i + s.text.length
                    if (whole(t, i, end) && taken.nextSetBit(i).let { it < 0 || it >= end }) {
                        taken.set(i, end)
                        if (!counted) { if (s.weight > 0) plus += s.weight else minus -= s.weight; counted = true }
                    }
                    i = t.indexOf(s.text, i + 1)
                }
            }
            return plus to minus
        }

        private fun whole(t: String, from: Int, end: Int): Boolean {
            if (end < t.length && t[end].isLetter()) return false
            var b = from
            while (b > 0 && t[b - 1].isLetter()) { b--; if (from - b > 3) return false }
            return b == from || (t[from] in '\u0600'..'\u06ff' && t.substring(b, from) in FRONT)
        }
        private companion object { val FRONT = setOf("و", "ف", "ب", "ك", "ل", "ال", "وال", "بال", "فال", "كال", "لل", "ولل", "وب", "ول") }
    }

    private val codeStrong = Words("رمز التحقق", "رمز تحقق", "كود التحقق", "رمز الدخول", "رمز التفعيل", "كود التفعيل", "رمز التأكيد", "رمز الأمان", "رمز لمرة واحدة", "لمرة واحدة", "الرمز السري", "السري المؤقت", "رمزك هو", "كلمة المرور المؤقتة", "كلمة مرور مؤقتة", "كلمة المرور لمرة", "رقم التحقق", "رمز المصادقة", "رمز التوثيق", "otp", "verification code", "security code", "one-time", "one time pass", "passcode", "login code", "confirmation code", "authentication code", "activation code", "verify code", "2fa", "sign-in code", "access code")
    private val codeWeak = Words("رمز", "كود", "الرمز", "code", "pin", "تفعيل", "التحقق", "كلمة المرور", "الرقم السري", "password", "verify", "to log in", "to sign in", "لتسجيل الدخول")
    private val pickup = Words("رمز الاستلام", "كود الاستلام", "رمز التسليم", "رقم الاستلام", "pickup code", "pick-up code", "collection code", "delivery code", "رمز الخزانة", "locker")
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

    /**
     * Advertisement or not. A single ordinary word («عرض», «مجانًا», «سجل الآن», "free") is never enough, and what tells
     * of something that happened to the reader (a payment, an order, an appointment) weighs against it.
     */
    private val adSigns = Signs(
        4 to "أقوى العروض|أقوى عروض|عرض خاص|عروض خاصة|عروض حصرية|لفترة محدودة|لمدة محدودة|بنصف السعر|نصف السعر|واحد والثاني مجانا|واحدة والثانية مجانا|الجمعة البيضاء|black friday|white friday|yellow friday|shop now|limited time|clearance|buy 1 get 1|buy one get one",
        3 to "تخفيضات|خصومات|عروض|عروضنا|عرضنا|العرض محدود|عرض محدود|الكمية محدودة|الكميات محدودة|تصفية|أسعار تبدأ|تسوق الآن|تسوقي الآن|أفضل الأسعار|أفضل الاسعار|أرخص الأسعار|أقل الأسعار|أعلى الأسعار|أسعار تنافسية|أسعار منافسة|زورونا|أسعار مجنونة|new collection|on us|for sale|limited period|offer ends|offer valid|best prices|days free|months free|month free|week free",
        2 to "خصم|تخفيض|تسوق|تسوقي|اشتر|تشكيلة|تشكيلتنا|جديدنا|سارع|سارعوا|بادر|افتتاح|اطلب الآن|اطلبها الآن|اطلبه الآن|اطلبي الآن|احجز الآن|احجزي الآن|احجز موعدك|احجزي موعدك|موعدك الآن|اشترك الآن|اشتركي الآن|للبيع|توصيل مجاني|أول طلب|طلبك القادم|طلبك الأول|أول 50|أول 100|جميع الفروع|تواصل واتساب|سجل اهتمامك|الأسبوع فقط|لضعف|ضعف البيانات|باقة جديدة|sale|offers|deals|exclusive|ends soon|ends sunday|book now|order now|pre-order|subscribe now|free delivery|free shipping|next order|first order|hurry|promo|recharge now|bonus on|bonus when|تأجيل القسط",
        1 to "عرض|العرض|مجانا|مجاني|مجانية|وفر|وفري|لا تفوت|لا تفوتك|لا يفوتك|لا تفوتوا|كاش باك|استرداد نقدي|بدون فوائد|تمويل شخصي|أقساط ميسرة|ابتداء من|يبدأ من|تبدأ من|احصل على|احصلي على|استمتع|استمتعي|استمتعوا|سجل الآن|سجلي الآن|حمل التطبيق|فقط|اليوم فقط|بسعر|لدينا|هدية|اليوم الوطني|يوم التأسيس|العرض ساري|ينتهي العرض|دفعة أولى|شهر مجانا|أشهر مجانا|discount|discounts|offer|deal|free|save|cashback|download the app|enjoy|today|bonus|extra|win|get",
        -5 to "تم خصم|خصم مبلغ|خصم مباشر|بعد خصم|بعد الخصم|بعد كود الخصم|الخصم من حسابك|عرض السعر|عرض سعر|عروض الأسعار|احذر|احذروا|لا تنخدع|الاحتيال|احتيال|إلغاء العرض|انتهى العرض|العرض المجاني|beware|fraud|fraudulent|scam|main bal|credit balance",
        -3 to "تم|تمت|المخالفات|مخالفة|مخالفات|إيداع|حوالة|شراء بمبلغ|مبلغ الشراء|كشف حساب|refund|purchase|free trial|free cancellation|withdrawal|deposit|your trip|was this you|you have used|you have received|have been given|has been credited|was added|credited|successful|successfully|unsubscribed|your balance|remaining|will expire|will be over|ends today.to continue|trial ends|trial of",
        -2 to "رصيدك|استهلاكك|استهلاك|اشتراكك|باقتك|بطاقتك|حجزك|رحلتك|شحنتك|طلبك|موعدك|موعد|فاتورتك|فاتورة|قسط|قسطك|القسط|مستحق|المستحق|وثيقتك|بلاغك|رقم البلاغ|رقم الطلب|وظيفة|وظيفية|وظيفتك|اجتماع|الاختبار|اختبار|ولي الأمر|الفصل الثاني|الفصل الأول|الإلغاء مجاني|الاشتراك دون رسوم|صيانة|الصيانة|السداد|سداد|انتهت|انتهى|تنتهي|تغير|تغيرت|تغيير|your order|shipment|parcel|appointment|invoice|balance|renewed|statement|booking|your account|detected",
        -1 to "حسابك|حسابكم|نأسف|يحق لك|يمكنك|يمكنكم|شكرا|نرجو|الرجاء|expires|charged",
    )
    /** A discount code, which is not a one-time code. */
    private val promoSigns = Signs(3 to "كود خصم|كود الخصم|رمز الخصم|كوبون|الكوبون|بروموكود|promo|coupon|discount code|voucher|استخدم كود|استخدم الكود|استخدمي كود|use code|promos|coupons")
    /** A bank's notice is a list: «خصم: قسط تمويل», «من: …», «المبلغ المتبقي: …». Two such lines make a receipt. */
    private val rReceipt = Regex("""(?:^|\n)\s*(?:خصم|ايداع|سحب|شراء|سداد|حواله|تحويل|من|الي|لدي|مبلغ|المبلغ|القسط|المبلغ المتبقي|المتبقي|الرصيد|الرصيد المتاح|رصيد|بطاقه|البطاقه|حساب|الحساب|رسوم|الرسوم|from|to|at|amount|balance|card|account|fee|fees) ?[:\n]""")
    /** «خصم ٣٠٪», «٥٠٪ خصم», "up to 70% off". */
    private val rDeal = Regex("""(?:خصم|خصما|خصومات|تخفيض|تخفيضات|وفر|وفري)(?: \p{L}+){0,3} ?(?:\d+ ?%|% ?\d+)|(?:\d+ ?%|% ?\d+) ?(?:off|خصم|تخفيض|discount)|(?:up to|extra|save) \d+ ?%|\d+ ?% (?:extra|bonus|free|more|slash|إضافي|اضافيه|زياده|مجانا)|(?:\d+|شهر|شهرين|اشهر|ايام|اسبوع) (?:days? |months? )?(?:free|مجانا) (?:عند|when|if|with)|(?:واحصل|واحصلي) علي (?:\p{L}+ ){0,3}مجانا""")
    /** An advertisement from a private number asks to be answered; a friend who tells of an offer does not. */
    private val answer = Signs(1 to "تواصل|للتواصل|تواصلوا|اتصل|اتصلوا|واتساب|واتس|للطلب|للحجز|للاستفسار|اطلب|احجز|توصيل|whatsapp|call|text|sms|reply|delivery|contact us|visit us|يوجد لدينا|عندنا|مؤسسة")
    /** Words of people talking to each other; an offer from a private number needs none of these. */
    private val personal = Words("السلام عليكم", "هل فيها", "إعلانك", "إعلانك في", "حراج", "يا غالي", "أخوي", "ابشر", "تم وصلت", "is this still", "still available")
    private val optOut = Words("لإلغاء الاشتراك", "لإيقاف الرسائل", "للإلغاء أرسل", "لإلغاء الرسائل", "إلغاء الإشتراك", "unsubscribe", "opt out", "opt-out", "reply stop", "text stop", "send stop", "stop to 5", "stop to 6", "stop to 7", "stop to 8")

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

        if (rule != null) return Verdict(rule, true, flags, if (rule == Cat.CODE) findCode(bare)?.first ?: alone(bare) else null)
        if (contact || replied) return Verdict(Cat.PERSONAL, true, flags)

        val a = address.trim()
        val named = a.any { it.isLetter() }
        val digits = a.count { it.isDigit() }
        val business = named || digits in 1..6
        val up = a.uppercase()

        // Nothing but a number. Without a word to confirm it, it is never deleted by itself; seven digits or more from
        // a private number may be a phone number.
        alone(bare)?.takeIf { business || it.length <= 6 }?.let { return Verdict(Cat.CODE, false, flags, it) }

        // Saudi rule: a sender that advertises ends in -AD (some networks put it first, or with a space).
        val adSender = named && (up.endsWith("-AD") || up.endsWith(" AD") || up.startsWith("AD-") || up.startsWith("AD "))
        val government = named && !adSender && Company.byName(a) == Company.GOV
        val promoCode = promoSigns.weigh(bare).first > 0
        val signs = adSigns.weigh(bare)
        var ad = signs.first
        val notice = signs.second + (if (government) 6 else 0) + (if (rReceipt.findAll(bare).take(2).count() == 2) 6 else 0)
        if (rDeal.containsMatchIn(bare)) ad += 2
        if (promoCode) ad += 3
        if (optOut.any(bare)) ad += 2
        // Some companies send receipts and notices from their advertising name too: those are not advertisements.
        if (adSender && !(notice >= 2 && notice > ad) && (promoCode || !hasDigit || findCode(bare)?.second != true)) return Verdict(Cat.AD, notice == 0 || ad > notice, flags)

        val scam = fraud(bare, links.filterNot { l -> trusted.any { host(l) == it || host(l).endsWith(".$it") } }, a, business, home)
        if (scam.first >= (if (business) 7 else 5)) return Verdict(Cat.SCAM, scam.first >= 7, flags, null, scam.second)

        if (hasDigit && !promoCode) {
            findCode(bare)?.takeIf { business || it.second }?.let { (code, strong) ->
                val isPickup = pickup.any(bare)
                // A parcel's pick-up code can be needed for days, so it is never deleted by itself.
                return Verdict(Cat.CODE, strong && !isPickup && links.size <= 1, flags, code)
            }
        }

        val service = serviceWords.count(bare) * 2 + (if (amount) 1 else 0)
        // From a private number only what reads as an advertisement to everybody: no question, no chat.
        val asks = business || ('?' !in bare && !personal.any(bare) && (links.isNotEmpty() || flags and Flag.PHONE != 0 || answer.weigh(bare).first > 0))
        val offer = asks && ad > notice && ad >= (if (business) 4 else 5)
        if (offer) return Verdict(Cat.AD, ad >= 7 && notice == 0, flags)
        if (business && service >= 2) return Verdict(Cat.SERVICE, true, flags)

        val guess = model?.predict(t)
        if (guess != null && guess.p >= 0.7f) {
            if (guess.cat == Cat.SCAM && !business && scam.first >= 2) return Verdict(Cat.SCAM, false, flags, null, scam.second)
            // The model only settles a doubt; without a sign of an offer in the words it puts nothing under Ads.
            if (guess.cat == Cat.AD && ad >= (if (business) 2 else 3) && notice == 0 && asks) return Verdict(Cat.AD, false, flags)
        }
        return Verdict(if (business) Cat.SERVICE else Cat.PERSONAL, false, flags)
    }

    private fun host(link: String) = link.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/').substringBefore('?').substringBefore(':')

    /** A message that is nothing but a number: 248450, 4821, 248-450. Not a price, a time, a percentage or a phone number. */
    private val rAlone = Regex("""^[\s\p{Cf}.:#*<>"'`-]*(\d{4,8}|\d{3}[ -]\d{3,4}|\d{4}[ -]\d{4})[\s\p{Cf}.*<>"'`-]*$""")
    private fun alone(t: String): String? = rAlone.find(t)?.groupValues?.get(1)?.filter { it in '0'..'9' }

    /** «بطاقة:1234», «مبلغ:5000»: in a bank's list these numbers have a name of their own and are not the code. */
    private val rOtherLabel = Regex("""(?:^|[^\p{L}])(?:(?:ال|لل)?(?:بطاقه|مبلغ|حساب|رصيد|مرجع|قسط|متبقي|رسوم|فاتوره|عمليه)|بطاقتك|حسابك|من|الي|لدي|في|card|amount|account|balance|from|to|at|ref|reference) ?: ?$""")
    /** «لا تشارك الرمز»: what a company says beside a one-time code. */
    private val keepSecret = Words("عدم مشاركة", "لا تشارك", "لا تشاركه", "لا تشاركها", "عدم الإفصاح", "لا تفصح", "do not share", "don't share", "never share")

    /** The code and whether the words around it leave no doubt. */
    private fun findCode(t: String): Pair<String, Boolean>? {
        val weak = codeWeak.any(t)
        val strong = codeStrong.any(t) || pickup.any(t) || (weak && keepSecret.any(t))
        if (!strong && !weak) return null
        val money = rAmount.findAll(t).map { it.range }.toList()
        val phones = rPhone.findAll(t).map { it.range }.toList()
        var best: Pair<String, Int>? = null
        for (m in rCode.findAll(t)) {
            val g = m.groups[1] ?: continue
            if (money.any { g.range.first in it } || phones.any { g.range.first in it }) continue
            val before = t.substring((g.range.first - 22).coerceAtLeast(0), g.range.first).let { b -> b.substring(b.indexOfLast { it in '0'..'9' } + 1) }
            if (notCode.any(before) && !codeStrong.any(before) && !codeWeak.any(before.takeLast(10))) continue
            if (rOtherLabel.containsMatchIn(before)) continue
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
