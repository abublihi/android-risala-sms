package com.risala.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.risala.app.core.Cat
import com.risala.app.core.Company
import com.risala.app.core.Flag
import com.risala.app.core.Lang
import com.risala.app.data.CleanKind
import com.risala.app.data.Conv
import com.risala.app.data.Msg
import com.risala.app.data.St
import com.risala.app.data.Store
import com.risala.app.sms.Notifier
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The filters of a tab: hidden until its button is pressed, then large. */
class TabFilter(val open: Boolean, val onToggle: () -> Unit, val content: @Composable () -> Unit)

/** A tab: one line at the top with everything in it, so the list gets the screen. On very low screens it scrolls away too. */
@Composable
fun TabFrame(vm: AppVm, title: String, sub: String?, scope: String, filter: TabFilter? = null, state: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(), top: Any? = null, chosen: Any? = null, body: LazyListScope.() -> Unit) {
    val l = LocalLang.current; val space = LocalSpace.current
    var more by remember { mutableStateOf(false) }
    val head: @Composable () -> Unit = {
        Column {
            LineBar(title, sub, space.low) {
                IconTileButton(Ic.search, l.t("Search", "بحث")) { vm.open(Page(Page.Kind.SEARCH, a = scope), space.wide) }
                if (filter != null) IconTileButton(Ic.tune, l.t("Filter", "تصفية"), on = filter.open, onClick = filter.onToggle)
                IconTileButton(Ic.more, l.t("More: clean up and settings", "المزيد: التنظيف والإعدادات")) { more = true }
            }
            if (!vm.isDefault) NotDefault()
            Progress(vm)
            if (filter != null) androidx.compose.animation.AnimatedVisibility(filter.open) { Box(Modifier.padding(bottom = 8.dp)) { filter.content() } }
        }
    }
    if (more) Sheet({ more = false }) {
        DCard {
            MenuRow(Ic.broom, l.t("Clean up", "تنظيف")) { more = false; vm.open(Page(Page.Kind.CLEAN), space.wide) }
            MenuRow(Ic.gear, l.t("Settings", "الإعدادات")) { more = false; vm.open(Page(Page.Kind.SETTINGS), space.wide) }
        }
    }
    // A list left at its top stays there when something new comes above, however many come at once.
    var atTop by remember { mutableStateOf(state.firstVisibleItemIndex == 0) }
    LaunchedEffect(state) { androidx.compose.runtime.snapshotFlow { state.isScrollInProgress }.collect { moving -> if (!moving) atTop = state.firstVisibleItemIndex == 0 } }
    // Asked for, not done at once: this can run while the screen is being measured, and measuring inside measuring stops the app.
    // Another filter is another list: it starts at its top.
    val before = remember { arrayOf(chosen) }
    LaunchedEffect(chosen) { if (before[0] != chosen) { before[0] = chosen; atTop = true; state.requestScrollToItem(0) } }
    LaunchedEffect(top) { if (atTop) state.requestScrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        if (!space.low) head()
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(bottom = LocalBarInset.current)) {
            if (space.low) item(key = "head") { head() }
            body()
        }
    }
}

/** Another app receives the messages: say so, with the way back. */
@Composable
private fun NotDefault() {
    val l = LocalLang.current; val t = tones(); val cs = MaterialTheme.colorScheme; val ctx = LocalContext.current
    val role = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { }
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(t.goldC).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(l.t("Another app receives your messages", "تطبيق آخر يستقبل رسائلك"), fontSize = 15.5.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
        Text(l.t("Make Risala the main messaging app to send, receive and clean up.", "اجعل «رسالة» التطبيق الأساسي لتستقبل وترسل وتنظّف."), fontSize = 13.5.sp, lineHeight = 21.sp, color = cs.onSurfaceVariant)
        BigButton(l.t("Make it the main app", "اجعله الأساسي"), Modifier.padding(top = 10.dp).fillMaxWidth(), t.gold, if (t.dark) androidx.compose.ui.graphics.Color(0xFF2A1F05) else androidx.compose.ui.graphics.Color.White) { runCatching { role.launch(roleIntent(ctx)) } }
    }
}

fun roleIntent(ctx: android.content.Context): android.content.Intent =
    if (android.os.Build.VERSION.SDK_INT >= 29) ctx.getSystemService(android.app.role.RoleManager::class.java).createRequestRoleIntent(android.app.role.RoleManager.ROLE_SMS)
    else android.content.Intent(android.provider.Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(android.provider.Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, ctx.packageName)

/** A message waiting for its time: read it, send it now, or cancel it. */
@Composable
private fun ScheduledSheet(vm: AppVm, s: com.risala.app.data.Sched, onClose: () -> Unit) {
    val l = LocalLang.current; val st = LocalStore.current; val cs = MaterialTheme.colorScheme
    Sheet(onClose) {
        Text(l.t("To ", "إلى ") + nameOf(s.address), Modifier.padding(horizontal = 6.dp), fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
        Text(l.dayLabel(Lang.at(s.at).toLocalDate()) + " · " + l.time(s.at), Modifier.padding(horizontal = 6.dp), fontSize = 14.sp, lineHeight = 21.sp, color = cs.onSurfaceVariant)
        Text(s.body.ifBlank { l.t("Picture", "صورة") }, Modifier.padding(horizontal = 6.dp, vertical = 12.dp), fontSize = 16.sp, lineHeight = 26.sp)
        DCard {
            MenuRow(Ic.send, l.t("Send it now", "إرسال الآن")) { st.launch { com.risala.app.sms.Sender.sendNow(st, s) }; onClose() }
            MenuRow(Ic.trash, l.t("Cancel it", "إلغاء الرسالة"), true) { st.launch { com.risala.app.sms.Sender.cancel(st, s) }; vm.toast = l.t("Cancelled", "أُلغيت"); onClose() }
        }
    }
}

@Composable
private fun Progress(vm: AppVm) {
    val p = vm.store.progress.collectAsState().value ?: return
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp)) {
        Text(l.t("Sorting your messages: ${p.first} of ${p.second}", "أرتّب رسائلك: ${l.num(p.first)} من ${l.num(p.second)}"), fontSize = 12.5.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant)
        LinearProgressIndicator({ p.first.toFloat() / p.second.coerceAtLeast(1) }, Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)), color = cs.primary, trackColor = cs.surfaceContainerHighest)
    }
}

fun snippet(l: Lang, c: Conv): String = (if (c.mine) l.t("You: ", "أنت: ") else "") + when { c.snippet.isNotBlank() -> c.snippet; c.media -> l.t("Picture or file", "صورة أو ملف"); else -> l.t("Message", "رسالة") }

/** A face for people, a square for companies. */
@Composable
private fun ConvIcon(c: Conv, size: androidx.compose.ui.unit.Dp = 52.dp) {
    val t = tones(); val cat = Cat.of(c.cat)
    val company = !c.known && (c.address.any { it.isLetter() } || cat == Cat.SERVICE || cat == Cat.CODE || cat == Cat.AD)
    when {
        !company -> Avatar(c.address, size)
        cat == Cat.AD -> IconTile(Ic.tag, t.roseC, t.rose, size)
        else -> IconTile(companyIcon(c), t.stC, t.st, size)
    }
}

private fun companyIcon(c: Conv): ImageVector = when (c.kind) { Company.BANK -> Ic.bank; Company.DELIVERY -> Ic.box; Company.GOV -> Ic.gov; Company.BILLS -> Ic.bolt; else -> serviceIcon(c.address, c.snippet) }

/** The code itself, copied with one press. It is hidden an hour after it came, and leaves the row after a day. */
@Composable
private fun CodeChip(vm: AppVm, code: String, date: Long) {
    val l = LocalLang.current; val t = tones(); val ctx = LocalContext.current
    Row(
        Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(17.dp)).background(t.goldC).clickable(role = Role.Button) { Notifier.copy(ctx, code); vm.toast = l.t("Copied", "نُسخ الرمز") }
            .semantics { contentDescription = l.t("Copy code", "نسخ الرمز") }.padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(if (System.currentTimeMillis() - date < Store.HOUR) l.num(code) else "••••", fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, color = t.gold, maxLines = 1)
        Icon(Ic.copy, null, Modifier.size(17.dp), tint = t.gold)
    }
}

/** Every message on the phone, one row for each sender, the newest first. */
@Composable
fun AllTab(vm: AppVm) {
    val l = LocalLang.current; val st = LocalStore.current; val space = LocalSpace.current
    val rows = vm.all.collectAsLazyPagingItems()
    val f by vm.filter.collectAsState()
    val unread by remember { st.dao.unreadConvs(2) }.collectAsState(0)
    val unknown by remember { st.dao.unknownConvs(0) }.collectAsState(0)
    var menu by remember { mutableStateOf<Conv?>(null) }
    val waiting by remember { st.dao.scheduled() }.collectAsState(emptyList()); var later by remember { mutableStateOf<com.risala.app.data.Sched?>(null) }
    val open = vm.stack.lastOrNull()?.takeIf { it.kind == Page.Kind.THREAD }?.id
    TabFrame(
        vm, l.t("All messages", "كل الرسائل"), l.headShort(LocalDate.now()), "", chosen = f,
        top = if (rows.itemCount > 0) rows.peek(0)?.let { it.threadId to it.date } else null,
        filter = TabFilter(vm.filterOpen, { vm.filterOpen = !vm.filterOpen; if (!vm.filterOpen) vm.filter.value = 0 }) {
            Pills(listOf(l.t("All", "الكل"), l.t("People", "الأشخاص"), l.t("Unread", "غير المقروءة") + if (unread > 0) " " + l.num(unread) else "", l.t("Unknown", "غير المحفوظين") + if (unknown > 0) " " + l.num(unknown) else ""), f, big = true) { vm.filter.value = it }
        },
    ) {
        if (f == 0) items(waiting.size, { "s" + waiting[it].id }) { i ->
            val w = waiting[i]; val t = tones()
            MsgCardRow(i == 0, i == waiting.lastIndex, { IconTile(Ic.clock, t.goldC, t.gold) }, l.t("To ", "إلى ") + nameOf(w.address), AnnotatedString(l.dayLabel(Lang.at(w.at).toLocalDate()) + " · " + l.time(w.at) + "\n" + w.body.replace('\n', ' ')), lines = 3) { later = w }
        }
        empty(rows, Ic.inbox, { if (f == 0) l.t("No messages yet", "لا رسائل بعد") else l.t("Nothing here", "لا شيء هنا") }, { if (f == 0) l.t("All your messages will show here.", "تظهر هنا كل رسائلك.") else null })
        items(rows.itemCount, rows.itemKey { it.threadId }) { i ->
            val c = rows[i] ?: return@items
            val t = tones(); val code = c.cat == Cat.CODE.id && !c.mine; val ad = c.cat == Cat.AD.id && !c.mine
            PersonRow(
                c.address, nameOf(c.address), l.ago(c.date), AnnotatedString(if (code) l.t("Verification code", "رمز تحقق") else snippet(l, c)), bold = c.unread > 0, first = i == 0, chosen = space.wide && open == c.threadId,
                lead = { ConvIcon(c) }, quiet = ad,
                end = {
                    if (c.scam) Tag(l.t("Suspicious", "مشبوهة"), t.wkC, t.wk)
                    else if (c.status == St.FAILED && c.mine) Tag(l.t("Not sent", "لم تُرسل"), t.wkC, t.wk)
                    else if (code && c.code != null && System.currentTimeMillis() - c.date < Store.DAY) CodeChip(vm, c.code, c.date)
                    else if (ad) Tag(l.t("Ad", "إعلان"), t.roseC, t.rose)
                    else if (c.unread > 0) Badge(l.num(c.unread))
                },
                onLong = { menu = c },
            ) { vm.open(Page(Page.Kind.THREAD, c.threadId, c.address), space.wide) }
        }
    }
    menu?.let { c -> ThreadMenu(vm, c.threadId, c.address, Cat.of(c.cat)) { menu = null } }
    later?.let { s -> ScheduledSheet(vm, s) { later = null } }
}

/** «Today», «This week», then months. */
private fun bucket(l: Lang, ms: Long, today: LocalDate): String {
    val d = Lang.at(ms).toLocalDate()
    return when { d == today -> l.t("Today", "اليوم"); d.isAfter(today.minusDays(7)) -> l.t("This week", "هذا الأسبوع"); else -> l.monthTitle(d) }
}

@Composable
private fun GroupHead(text: String, first: Boolean) = SectionLabel(text, Modifier.padding(start = 16.dp, end = 16.dp, top = if (first) 4.dp else 16.dp))

fun serviceIcon(name: String, text: String): ImageVector { val t = com.risala.app.core.Norm.text("$name $text"); return when {
    Regex("بنك|مصرف|bank|رصيد|شرا(?!\\p{L})|حواله|بطاقه|ايداع|sar|purchase|balance").containsMatchIn(t) -> Ic.bank
    Regex("شحن|طلبك|المندوب|توصيل|تسليم|ship|deliver|order|courier").containsMatchIn(t) -> Ic.box
    Regex("موعد|عياده|مستشفي|حجز|appointment|clinic|booking|flight").containsMatchIn(t) -> Ic.cal
    Regex("كهرب|فاتور|electric|bill|مياه").containsMatchIn(t) -> Ic.bolt
    Regex("مدرس|جامع|الطالب|school|university").containsMatchIn(t) -> Ic.school
    else -> Ic.services
} }

@Composable
private fun groupName(kind: Int): String { val l = LocalLang.current; return when (kind) {
    Company.BANK -> l.t("Banks", "البنوك"); Company.DELIVERY -> l.t("Deliveries", "التوصيل"); Company.GOV -> l.t("Government", "الجهات الحكومية"); Company.BILLS -> l.t("Bills and telecom", "الفواتير والاتصالات"); else -> l.t("Others", "جهات أخرى")
} }

/** Companies in groups: banks, deliveries, government, bills, and the rest. */
@Composable
fun CompaniesTab(vm: AppVm) {
    val l = LocalLang.current; val space = LocalSpace.current; val st = LocalStore.current; val cs = MaterialTheme.colorScheme
    val rows = vm.companies.collectAsLazyPagingItems(); val today = LocalDate.now(); val k by vm.kind.collectAsState()
    val kinds by remember { st.dao.companyKinds() }.collectAsState(emptyList())
    var menu by remember { mutableStateOf<Conv?>(null) }
    TabFrame(vm, l.t("Companies", "الشركات"), l.t("Grouped by kind", "مجمّعة حسب النوع"), Cat.SERVICE.name, chosen = k,
        filter = TabFilter(vm.kindOpen, { vm.kindOpen = !vm.kindOpen; if (!vm.kindOpen) vm.kind.value = 0 }) {
            Pills(listOf(l.t("All", "الكل")) + kinds.map { groupName(it.cat) + " " + l.num(it.n) }, kinds.indexOfFirst { it.cat == k } + 1, big = true) { vm.kind.value = if (it == 0) 0 else kinds[it - 1].cat }
        }) {
        empty(rows, Ic.company, { l.t("No messages from companies", "لا رسائل من الشركات") }, { null })
        items(rows.itemCount, rows.itemKey { it.threadId }) { i ->
            val c = rows[i] ?: return@items
            val first = i == 0 || rows.peek(i - 1)?.kind != c.kind
            val last = i == rows.itemCount - 1 || rows.peek(i + 1)?.kind != c.kind
            Column {
                if (first) Row(Modifier.padding(end = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { GroupHead(groupName(c.kind), i == 0) }
                    Text(l.num(kinds.firstOrNull { it.cat == c.kind }?.n ?: ""), Modifier.padding(top = if (i == 0) 0.dp else 10.dp), fontSize = 13.sp, lineHeight = 19.sp, color = cs.onSurfaceVariant)
                }
                MsgCardRow(first, last, { ConvIcon(c, 44.dp) }, nameOf(c.address), AnnotatedString(snippet(l, c)), l.ago(c.date, today), c.unread > 0, trailing = if (c.unread > 0) ({ Badge(l.num(c.unread)) }) else null, onLong = { menu = c }) { vm.open(Page(Page.Kind.THREAD, c.threadId, c.address), space.wide) }
            }
        }
    }
    menu?.let { c -> ThreadMenu(vm, c.threadId, c.address, Cat.SERVICE) { menu = null } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MsgCardRow(first: Boolean, last: Boolean, lead: @Composable () -> Unit, title: String, text: AnnotatedString, time: String? = null, bold: Boolean = false, lines: Int = 1, trailing: (@Composable () -> Unit)? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().cardPiece(first, last, cs.surfaceContainerLowest, cs.outlineVariant).combinedClickable(onLongClick = onLong, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        lead()
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (time != null && '\n' !in time) Text(time, fontSize = 12.sp, lineHeight = 18.sp, color = if (bold) cs.primary else cs.onSurfaceVariant, maxLines = 1)
            }
            Text(text, fontSize = 13.5.sp, lineHeight = 20.sp, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal, color = if (bold) cs.onSurface else cs.onSurfaceVariant, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
        if (time != null && '\n' in time) TwoDates(time, bold)
        trailing?.invoke()
    }
}

@Composable
fun SmallTile(icon: ImageVector, label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(cs.surfaceVariant).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = cs.onSurface) }
}

@Composable
private fun CleanCard(vm: AppVm, kind: CleanKind, title: String, sub: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    val space = LocalSpace.current
    DCard(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp)) { DRow(null, title, sub, chevron = true, leading = { IconTile(Ic.broom, bg, fg) }, onClick = { vm.open(Page(Page.Kind.CLEAN_LIST, a = kind.name), space.wide) }) }
}

@Composable
fun CodesTab(vm: AppVm) {
    val l = LocalLang.current; val t = tones(); val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val s = LocalSettings.current; val space = LocalSpace.current; val ctx = LocalContext.current
    val rows = vm.codes.collectAsLazyPagingItems()
    val old by remember { st.cleanCount(CleanKind.CODES) }.collectAsState(0)
    val shown = remember { androidx.compose.runtime.mutableStateListOf<Long>() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(rows.itemCount) { st.markCatRead(Cat.CODE) }
    val hours = if (s.codesHours == 1) l.t("an hour", "ساعة") else if (s.codesHours == 168) l.t("a week", "أسبوع") else l.t("${s.codesHours} hours", "${l.num(s.codesHours)} ساعة")
    TabFrame(vm, l.t("Codes", "الرموز"), if (s.codesAuto) l.t("Deleted by themselves after $hours", "تُحذف وحدها بعد $hours") else l.t("Press a code to copy it", "اضغط الرمز لنسخه"), Cat.CODE.name, top = if (rows.itemCount > 0) rows.peek(0)?.id else null) {
        val head = rows.itemCount > 0 && (rows.peek(0)?.let { System.currentTimeMillis() - it.date < 15 * 60_000L } == true)
        empty(rows, Ic.key, { l.t("No codes now", "لا رموز الآن") }, { l.t("A new code shows here, large and ready to copy.", "يظهر هنا الرمز الجديد كبيرًا وجاهزًا للنسخ.") })
        if (head) item(key = "new") {
            val m = rows[0] ?: return@item
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(t.goldC).padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(nameOf(m.address), Modifier.weight(1f), fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = t.gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(l.ago(m.date).replace('\n', ' '), fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = t.gold)
                }
                FitText(spaced(l.num(m.code ?: "")), Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = l.t("Copy code", "نسخ الرمز")) { m.code?.let { Notifier.copy(ctx, it) }; vm.toast = l.t("Copied", "نُسخ الرمز") }.padding(vertical = 4.dp), fontSize = 56.sp, minSize = 28.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, fontFamily = Amiri, textAlign = TextAlign.Center)
                BigButton(l.t("Copy code", "نسخ الرمز"), Modifier.fillMaxWidth(), t.gold, if (t.dark) androidx.compose.ui.graphics.Color(0xFF2A1F05) else androidx.compose.ui.graphics.Color.White, Ic.copy) { m.code?.let { Notifier.copy(ctx, it) }; vm.toast = l.t("Copied", "نُسخ الرمز") }
                Text(l.t("Never give this code to anyone, even if they say they are the bank.", "لا تعطِ هذا الرمز لأحد، حتى لو قال إنه من البنك."), Modifier.padding(top = 10.dp), fontSize = 13.sp, lineHeight = 20.sp, color = t.gold)
            }
        }
        val from = if (head) 1 else 0
        if (rows.itemCount > from) item(key = "label") { GroupHead(l.t("Recent", "الأخيرة"), !head) }
        items((rows.itemCount - from).coerceAtLeast(0), { i -> rows.peek(i + from)?.id ?: ("c$i" as Any) }) { k ->
            val i = k + from; val m = rows[i] ?: return@items
            val open = m.id in shown
            val left = if (s.codesAuto && m.fresh && m.sure && !m.star && m.date >= s.codesSince) ((m.date + s.codesHours * Store.HOUR - System.currentTimeMillis()) / Store.HOUR).toInt() else -1
            val note = when {
                open -> m.body
                m.star -> l.t("Kept", "محفوظ")
                left < 0 -> l.ago(m.date).replace("\n", " · ")
                left == 0 -> l.t("Deleted within an hour", "يُحذف خلال ساعة")
                else -> l.t("Deleted in $left h", "يُحذف بعد " + l.count(left, "ساعة", "ساعتين", "ساعات", "ساعة"))
            }
            MsgCardRow(i == from, i == rows.itemCount - 1, { IconTile(Ic.key, t.goldC, t.gold) }, if (open) l.num(m.code ?: "") + " · " + nameOf(m.address) else nameOf(m.address), AnnotatedString(note), lines = if (open) 4 else 1,
                trailing = {
                    if (open) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallTile(Ic.copy, l.t("Copy code", "نسخ الرمز")) { m.code?.let { Notifier.copy(ctx, it) }; vm.toast = l.t("Copied", "نُسخ الرمز") }
                        SmallTile(if (m.star) Ic.starFilled else Ic.star, if (m.star) l.t("Stop keeping", "إلغاء الحفظ") else l.t("Keep", "احتفظ به")) { scope.launch { st.dao.star(m.id, !m.star) } }
                    } else SmallTile(Ic.eyeOff, l.t("Show the code", "إظهار الرمز")) { shown.add(m.id) }
                },
            ) { if (open) shown.remove(m.id) else shown.add(m.id) }
        }
        if (old > 0) item(key = "clean") { CleanCard(vm, CleanKind.CODES, l.t(l.codes(old) + " to review", if (old in 3..10) "${l.codes(old)} قديمة" else "${l.codes(old)} قديم".replace("رمزًا قديم", "رمزًا قديمًا")), l.t("From before. Check them and delete.", "من قبل، راجعها واحذفها"), t.goldC, t.gold) }
    }
}

private fun spaced(c: String) = if (c.length == 6) c.take(3) + " " + c.drop(3) else c

@Composable
fun AdsTab(vm: AppVm) {
    val l = LocalLang.current; val t = tones(); val st = LocalStore.current; val s = LocalSettings.current; val space = LocalSpace.current
    val rows = vm.ads.collectAsLazyPagingItems(); val today = LocalDate.now()
    val old by remember { st.cleanCount(CleanKind.ADS) }.collectAsState(0)
    var block by remember { mutableStateOf<Msg?>(null) }; var menu by remember { mutableStateOf<Msg?>(null) }
    LaunchedEffect(rows.itemCount) { st.markCatRead(Cat.AD) }
    TabFrame(vm, l.t("Ads", "الإعلانات"), if (s.adsAuto) l.t("Silent, deleted after ${s.adsDays} days", "بلا تنبيه، وتُحذف وحدها بعد " + l.count(s.adsDays, "يوم", "يومين", "أيام", "يومًا")) else l.t("They arrive silently", "تصل بلا تنبيه"), Cat.AD.name, top = if (rows.itemCount > 0) rows.peek(0)?.id else null) {
        empty(rows, Ic.horn, { l.t("No ads", "لا إعلانات") }, { l.t("Offers come here without a sound.", "تصل العروض إلى هنا بلا تنبيه.") })
        items(rows.itemCount, rows.itemKey { it.id }) { i ->
            val m = rows[i] ?: return@items
            val g = bucket(l, m.date, today)
            val first = i == 0 || rows.peek(i - 1)?.let { bucket(l, it.date, today) } != g
            val last = i == rows.itemCount - 1 || rows.peek(i + 1)?.let { bucket(l, it.date, today) } != g
            Column {
                if (first) GroupHead(g, i == 0)
                MsgCardRow(first, last, { IconTile(Ic.tag, t.roseC, t.rose) }, nameOf(m.address), AnnotatedString(m.body.replace('\n', ' ')), trailing = { SmallTile(Ic.block, l.t("Block ", "حظر ") + m.address) { block = m } }, onLong = { menu = m }) { vm.open(Page(Page.Kind.THREAD, m.threadId, m.address, m.id.toString()), space.wide) }
            }
        }
        if (old > 0) item(key = "clean") { CleanCard(vm, CleanKind.ADS, l.t(l.ads(old) + " to review", if (old in 3..10) "${l.ads(old)} قديمة" else "${l.ads(old)} قديم".replace("إعلانًا قديم", "إعلانًا قديمًا")), l.t("Delete them all at once", "راجعها واحذفها دفعة واحدة"), t.roseC, t.rose) }
    }
    block?.let { m -> BlockSheet(vm, m.address) { block = null } }
    menu?.let { m -> ThreadMenu(vm, m.threadId, m.address, Cat.AD) { menu = null } }
}

/** Shown instead of a list with nothing in it, but not while it is still loading. */
fun <T : Any> LazyListScope.empty(rows: LazyPagingItems<T>, icon: ImageVector, title: () -> String, text: () -> String?) {
    if (rows.itemCount == 0 && rows.loadState.refresh is LoadState.NotLoading) item(key = "empty") { Empty(icon, title(), text(), Modifier.padding(top = 40.dp)) }
}
