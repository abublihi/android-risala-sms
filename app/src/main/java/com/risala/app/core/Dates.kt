package com.risala.app.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit

/** The app's language, digits and calendar. Every text and number on screen goes through it. */
/** [both]: every date is shown in the two calendars; [hijri] is then the first one. */
data class Lang(val arabic: Boolean, val hijri: Boolean = true, val both: Boolean = false) {
    fun t(en: String, ar: String) = if (arabic) ar else en

    fun num(n: Any): String = if (!arabic) n.toString() else buildString { for (c in n.toString()) append(if (c in '0'..'9') '٠' + (c - '0') else c) }

    /** «رسالة واحدة», «رسالتين», «٥ رسائل», «١٢ رسالة». */
    fun count(n: Int, one: String, two: String, few: String, many: String, hundred: String = many): String = when {
        n == 1 -> one
        n == 2 -> two
        n % 100 in 3..10 -> "${num(n)} $few"
        n % 100 >= 11 -> "${num(n)} $many"
        else -> "${num(n)} $hundred"
    }
    fun messages(n: Int) = if (arabic) count(n, "رسالة واحدة", "رسالتان", "رسائل", "رسالة") else "$n ${if (n == 1) "message" else "messages"}"
    fun codes(n: Int) = if (arabic) count(n, "رمز واحد", "رمزين", "رموز", "رمزًا", "رمز") else "$n ${if (n == 1) "code" else "codes"}"
    fun ads(n: Int) = if (arabic) count(n, "إعلان واحد", "إعلانين", "إعلانات", "إعلانًا", "إعلان") else "$n ${if (n == 1) "ad" else "ads"}"

    fun time(ms: Long): String { val d = at(ms); return clock(d.hour * 60 + d.minute) }
    fun clock(min: Int): String {
        val h = min / 60; val m = min % 60; val h12 = if (h % 12 == 0) 12 else h % 12
        return num("$h12:${m.toString().padStart(2, '0')}") + " " + (if (h < 12) t("AM", "ص") else t("PM", "م"))
    }

    fun dow(d: LocalDate) = (if (arabic) DOW_AR else DOW_EN)[d.dayOfWeek.value - 1]
    fun hMonth(m: Int) = (if (arabic) H_AR else H_EN)[(m - 1).coerceIn(0, 11)]
    fun gMonth(m: Int) = (if (arabic) G_AR else G_EN)[(m - 1).coerceIn(0, 11)]

    /** «١٤ رجب (٧) ١٤٤٨»: day, month, its number in brackets, year; the same shape everywhere. */
    fun hijriFull(d: LocalDate): String { val h = Hijri.of(d); return "${num(h.day)} ${hMonth(h.month)} (${num(h.month)}) ${num(h.year)}" }
    fun gregFull(d: LocalDate) = "${num(d.dayOfMonth)} ${gMonth(d.monthValue)} (${num(d.monthValue)}) ${num(d.year)}"
    fun full(d: LocalDate) = if (hijri) hijriFull(d) else gregFull(d)
    /** Day and month with its number, in both calendars if the user chose so. */
    fun day(d: LocalDate): String = if (both) dayOne(d, true) + " · " + dayOne(d, false) else dayOne(d, hijri)
    private fun dayOne(d: LocalDate, h: Boolean) = if (h) Hijri.of(d).let { "${num(it.day)} ${hMonth(it.month)} (${num(it.month)})" } else "${num(d.dayOfMonth)} ${gMonth(d.monthValue)} (${num(d.monthValue)})"
    /** Under the title of the first tab. */
    fun head(d: LocalDate) = dow(d) + " " + if (both) day(d) else full(d)
    /** The same in few words, beside the buttons at the top. */
    fun headShort(d: LocalDate) = dow(d) + " " + if (both) copy(hijri = true).short(d) + " · " + copy(hijri = false).short(d) else short(d)
    fun other(d: LocalDate) = if (hijri) gregFull(d) else hijriFull(d)
    fun short(d: LocalDate, year: Boolean = false): String =
        if (hijri) Hijri.of(d).let { "${num(it.day)} ${hMonth(it.month)}" + if (year) " ${num(it.year)}" else "" }
        else "${num(d.dayOfMonth)} ${gMonth(d.monthValue)}" + if (year) " ${num(d.year)}" else ""
    fun monthTitle(d: LocalDate): String =
        if (hijri) Hijri.of(d).let { "${hMonth(it.month)} (${num(it.month)}) ${num(it.year)}" } else "${gMonth(d.monthValue)} (${num(d.monthValue)}) ${num(d.year)}"
    fun monthKey(d: LocalDate): Int = if (hijri) Hijri.of(d).let { it.year * 12 + it.month } else d.year * 12 + d.monthValue

    /** For lists: the date, or the two dates one above the other. */
    fun listDate(d: LocalDate, year: Boolean = false) = if (both) copy(hijri = true).short(d, year) + "\n" + copy(hijri = false).short(d, year) else short(d, year)

    /** For lists: the time today, «أمس», the weekday this week, then the date. */
    fun ago(ms: Long, today: LocalDate = LocalDate.now()): String {
        val d = at(ms).toLocalDate()
        return when (ChronoUnit.DAYS.between(d, today)) {
            0L -> time(ms)
            1L -> t("Yesterday", "أمس")
            in 2L..6L -> dow(d)
            else -> listDate(d, year = if (hijri) Hijri.of(d).year != Hijri.of(today).year else d.year != today.year)
        }
    }
    /** The label between days in a conversation. */
    fun dayLabel(d: LocalDate, today: LocalDate = LocalDate.now()): String {
        val old = if (hijri) Hijri.of(d).year != Hijri.of(today).year else d.year != today.year
        val date = if (!old) day(d) else if (both) hijriFull(d) + " · " + gregFull(d) else full(d)
        return when (ChronoUnit.DAYS.between(d, today)) { 0L -> t("Today, ", "اليوم ") + date; 1L -> t("Yesterday, ", "أمس ") + date; else -> dow(d) + t(", ", " ") + date }
    }

    companion object {
        fun at(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
        private val DOW_AR = arrayOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")
        private val DOW_EN = arrayOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        private val H_AR = arrayOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
        private val H_EN = arrayOf("Muharram", "Safar", "Rabi' I", "Rabi' II", "Jumada I", "Jumada II", "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah")
        private val G_AR = arrayOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
        private val G_EN = arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    }
}

/** Umm al-Qura dates from the phone's own Java library. */
object Hijri {
    data class H(val year: Int, val month: Int, val day: Int)
    fun of(d: LocalDate): H = runCatching {
        val h = HijrahDate.from(d)
        H(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH))
    }.getOrElse { H(1356, 1, 1) } // before 1937, where the table starts
    fun toGregorian(y: Int, m: Int, d: Int): LocalDate = LocalDate.from(HijrahDate.of(y, m, d))
    fun monthLength(y: Int, m: Int): Int = HijrahDate.of(y, m, 1).lengthOfMonth()
}

/** Weeks start on Saturday in the pickers, as in the calendar app. */
fun weekOffset(d: LocalDate): Int = when (d.dayOfWeek) { DayOfWeek.SATURDAY -> 0; else -> d.dayOfWeek.value % 7 + 1 }.let { if (d.dayOfWeek == DayOfWeek.SUNDAY) 1 else it }
