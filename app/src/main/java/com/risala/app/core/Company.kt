package com.risala.app.core

/**
 * What a company is, to put the companies in groups: first by the sender's name, then by what its messages talk
 * about. The numbers are kept in the index and set the order of the groups.
 */
object Company {
    const val BANK = 1; const val DELIVERY = 2; const val GOV = 3; const val BILLS = 4; const val OTHER = 9

    // Written the way Norm.text leaves a word: no hamza on alef, «ه» for «ة», «ي» for «ى».
    private val NAMES = listOf(
        BANK to Regex("""bank|بنك|مصرف|rajhi|راجحي|ahli\b|الاهلي|\bsnb|alinma|الانما|\bsab\b|\bbsf\b|\banb\b|albilad|البلاد|jazira|الجزيره|d360|\bbarq\b|urpay|stc ?pay|tamara|تمارا|tabby|تابي|\bnbd\b|hsbc|wallet|محفظ"""),
        DELIVERY to Regex("""aramex|ارامكس|\bsmsa|سمسا|\bdhl\b|\bspl\b|naqel|ناقل|fedex|\bups\b|shipping|courier|\bnoon\b|amazon|امازون|hunger ?station|هنقر|jahez|keeta|mrsool|مرسول|toyou|\bninja\b|deliver|شحن|توصيل|البريد"""),
        GOV to Regex("""absher|ابشر|nafath|نفاذ|tawakk|توكلنا|\bmoi\b|\bmoh\b|\bmoe\b|\bmoj\b|hrsd|qiwa|قوي|musaned|مساند|balad[iy]\b|بلدي|najiz|ناجز|zatca|sehh?at[iy]|صحتي|ministry|وزار|\bgov|muroor|المرور|jawazat|جوازات|gosi|امانه|nusuk|نسك|\bejar|ايجار"""),
        BILLS to Regex("""\bstc\b|mobily|موبايلي|\bzain\b|زين السعوديه|virgin|lebara|ليبارا|\bsalam\b|electric|كهرب|\bwater\b|المياه|\bnwc\b|اتصالات|telecom"""),
    )
    private val TEXTS = listOf(
        BANK to Regex("""شرا(?!\p{L})|رصيد حساب|حواله|بطاق|ايداع|سحب نقدي|\bmada\b|مدي|purchase|\bbalance\b|\btransfer|\biban\b|ايبان"""),
        DELIVERY to Regex("""شحنت|المندوب|توصيل|طلبك|تسليم|shipment|courier|deliver|your order"""),
        GOV to Regex("""رخصت|رخصه|هويتك|الهويه الوطنيه|جواز السفر|مخالف|الوزار|معاملتك|الاقامه|violation|\biqama\b"""),
        BILLS to Regex("""فاتور|باقت|باقه|استهلاك|\bbill\b|invoice|data plan"""),
    )

    fun byName(address: String): Int? { val n = Norm.text(address); return NAMES.firstOrNull { it.second.containsMatchIn(n) }?.first }

    /** The kind most of these messages are about. */
    fun byTexts(bodies: List<String>): Int {
        val votes = IntArray(10)
        for (b in bodies) { val n = Norm.text(b); TEXTS.firstOrNull { it.second.containsMatchIn(n) }?.let { votes[it.first]++ } }
        val best = votes.indices.maxByOrNull { votes[it] } ?: 0
        return if (votes[best] == 0) OTHER else best
    }
}
