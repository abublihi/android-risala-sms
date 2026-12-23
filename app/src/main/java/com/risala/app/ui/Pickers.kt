package com.risala.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.risala.app.core.Hijri
import com.risala.app.core.weekOffset
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** A month to choose a day from, Hijri or Gregorian, like the calendar app's date sheet. */
@Composable
fun DateSheet(start: LocalDate, past: Boolean, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    val l0 = LocalLang.current; val cs = MaterialTheme.colorScheme
    var hijri by remember { mutableStateOf(l0.hijri) }
    var day by remember { mutableStateOf(start) }
    var anchor by remember { mutableStateOf(start) }
    val l = l0.copy(hijri = hijri); val today = LocalDate.now()
    val h = Hijri.of(anchor)
    val first = if (hijri) Hijri.toGregorian(h.year, h.month, 1) else anchor.withDayOfMonth(1)
    val len = if (hijri) Hijri.monthLength(h.year, h.month) else anchor.lengthOfMonth()
    Sheet(onClose) {
        Seg(listOf(l.t("Hijri", "هجري"), l.t("Gregorian", "ميلادي")), if (hijri) 0 else 1) { hijri = it == 0 }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallTile(Ic.chevBack, l.t("Previous month", "الشهر السابق")) { anchor = first.minusDays(1) }
            Text(l.monthTitle(first), Modifier.weight(1f), fontSize = 20.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, fontFamily = Amiri, color = cs.primary, textAlign = TextAlign.Center)
            SmallTile(Ic.chevForward, l.t("Next month", "الشهر التالي")) { anchor = first.plusDays(len.toLong()) }
        }
        Row(Modifier.fillMaxWidth()) { (if (l.arabic) "سحنثرخج" else "SSMTWTF").forEach { Text(it.toString(), Modifier.weight(1f), fontSize = 12.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center) } }
        val off = weekOffset(first)
        for (r in 0 until (off + len + 6) / 7) Row(Modifier.fillMaxWidth()) {
            for (c in 0..6) {
                val n = r * 7 + c - off + 1
                if (n !in 1..len) { Box(Modifier.weight(1f).height(44.dp)); continue }
                val d = first.plusDays((n - 1).toLong()); val ok = if (past) !d.isAfter(today) else !d.isBefore(today); val sel = d == day
                Box(Modifier.weight(1f).height(44.dp).alpha(if (ok) 1f else 0.35f), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(if (sel) cs.primary else if (d == today) cs.primaryContainer else androidx.compose.ui.graphics.Color.Transparent).clickable(enabled = ok) { day = d }.semantics { contentDescription = l.dow(d) + " " + l.full(d) }, contentAlignment = Alignment.Center) {
                        Text(l.num(n), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = if (sel || d == today) FontWeight.Bold else FontWeight.Normal, color = if (sel) cs.onPrimary else cs.onSurface)
                    }
                }
            }
        }
        Text(l.dow(day) + " " + l.full(day) + "\n" + l.other(day), Modifier.fillMaxWidth().padding(vertical = 12.dp), fontSize = 14.sp, lineHeight = 22.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        BigButton(l.t("Done", "تم"), Modifier.fillMaxWidth()) { onPick(day) }
    }
}

private val ROW = 44.dp

@Composable
private fun Wheel(labels: List<String>, start: Int, name: String, modifier: Modifier, onChange: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val list = rememberLazyListState(start)
    val center by remember { derivedStateOf { val i = list.layoutInfo; val mid = (i.viewportStartOffset + i.viewportEndOffset) / 2; i.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - mid) }?.index ?: start } }
    val say by rememberUpdatedState(onChange)
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress to center }.collect { (moving, c) -> if (!moving) say(c.coerceIn(0, labels.lastIndex)) } }
    LazyColumn(modifier.height(ROW * 5).semantics { contentDescription = name }, list, flingBehavior = rememberSnapFlingBehavior(list), contentPadding = PaddingValues(vertical = ROW * 2), horizontalAlignment = Alignment.CenterHorizontally) {
        items(labels.size) { i ->
            val on = i == center
            Box(Modifier.height(ROW).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(labels[i], fontSize = if (on) 24.sp else 19.sp, lineHeight = 30.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) cs.onPrimaryContainer else cs.onSurfaceVariant.copy(alpha = 0.7f), maxLines = 1) }
        }
    }
}

/** Turning wheels for the time; hours always stand left of minutes. */
@Composable
fun TimeSheet(start: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val dir = LocalLayoutDirection.current
    var h by remember { mutableStateOf((start / 60 + 11) % 12) }; var m by remember { mutableStateOf(start % 60) }; var pm by remember { mutableStateOf(start >= 720) }
    fun minutes() = ((h + 1) % 12 + if (pm) 12 else 0) * 60 + m
    Sheet(onClose) {
        SheetTitle(l.t("Time", "الوقت"))
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(ROW).clip(RoundedCornerShape(16.dp)).background(cs.primaryContainer))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Wheel((1..12).map { l.num(it) }, h, l.t("Hour", "الساعة"), Modifier.weight(1f)) { h = it }
                    Text(":", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
                    Wheel((0..59).map { l.num(it.toString().padStart(2, '0')) }, m, l.t("Minute", "الدقيقة"), Modifier.weight(1f)) { m = it }
                }
            }
        }
        Seg(listOf(l.t("AM", "صباحًا"), l.t("PM", "مساءً")), if (pm) 1 else 0) { pm = it == 1 }
        Spacer(Modifier.height(14.dp))
        BigButton(l.t("Done", "تم") + " · " + l.clock(minutes()), Modifier.fillMaxWidth()) { onPick(minutes()) }
    }
}

/** When a message goes out: now, a ready choice, or a chosen day and time. */
@Composable
fun WhenSheet(at: Long, onClose: () -> Unit, onPick: (Long) -> Unit) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme
    var step by remember { mutableStateOf(0) }; var day by remember { mutableStateOf(LocalDate.now()) }
    val now = java.time.LocalDateTime.now(); val z = ZoneId.systemDefault()
    fun ms(d: LocalDate, min: Int) = d.atTime(LocalTime.of(min / 60, min % 60)).atZone(z).toInstant().toEpochMilli()
    when (step) {
        1 -> DateSheet(day, past = false, onClose) { day = it; step = 2 }
        2 -> TimeSheet((now.hour * 60 + now.minute + 60).coerceAtMost(1439), onClose) { onPick(ms(day, it)) }
        else -> Sheet(onClose) {
            SheetTitle(l.t("Send", "وقت الإرسال"))
            Spacer(Modifier.height(10.dp))
            DCard {
                DRow(Ic.up, l.t("Now", "الآن"), onClick = { onPick(0) })
                if (now.hour < 20) DRow(Ic.moon, l.t("This evening", "هذا المساء"), l.clock(21 * 60), onClick = { onPick(ms(LocalDate.now(), 21 * 60)) })
                DRow(Ic.sun, l.t("Tomorrow morning", "صباح الغد"), l.dow(LocalDate.now().plusDays(1)) + " · " + l.clock(8 * 60), onClick = { onPick(ms(LocalDate.now().plusDays(1), 8 * 60)) })
                DRow(Ic.cal, l.t("Choose a day and time", "اختر يومًا ووقتًا"), l.t("Hijri or Gregorian", "هجري أو ميلادي"), chevron = true, onClick = { step = 1 })
            }
            // Android 12 and later may hold an alarm back for some minutes unless the user allows exact ones.
            val ctx = androidx.compose.ui.platform.LocalContext.current
            if (!com.risala.app.sms.Sender.exact(ctx)) {
                Spacer(Modifier.height(10.dp))
                DCard { DRow(Ic.info, l.t("Send on the exact minute", "الإرسال في الدقيقة نفسها"), l.t("Allow alarms, or it may go some minutes late", "اسمح بالمنبهات، وإلا فقد يتأخر بضع دقائق"), neutralTile = true, chevron = true, onClick = {
                    runCatching { ctx.startActivity(android.content.Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) }
            }
        }
    }
}
