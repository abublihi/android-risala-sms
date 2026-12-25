package com.risala.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.risala.app.core.Cat
import com.risala.app.core.Flag
import com.risala.app.core.Lang
import com.risala.app.core.Norm
import com.risala.app.data.CleanKind
import com.risala.app.data.Msg
import com.risala.app.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

// ------------------------------------------------------------------------------------------ search

private val SCOPES = listOf(null, listOf(Cat.PERSONAL.id, Cat.SCAM.id), listOf(Cat.SERVICE.id), listOf(Cat.CODE.id), listOf(Cat.AD.id))

@Composable
fun SearchPage(vm: AppVm, start: String) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val space = LocalSpace.current; val t = tones()
    var q by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf(when (start) { Cat.SERVICE.name -> 2; Cat.CODE.name -> 3; Cat.AD.name -> 4; else -> 0 }) }
    var who by rememberSaveable { mutableStateOf("") }; var flag by rememberSaveable { mutableStateOf(0) }; var star by rememberSaveable { mutableStateOf(false) }
    var date by rememberSaveable { mutableStateOf(0) }; var day by rememberSaveable { mutableStateOf(0L) }; var pickDay by remember { mutableStateOf(false) }
    val today = LocalDate.now(); val z = ZoneId.systemDefault()
    fun ms(d: LocalDate) = d.atStartOfDay(z).toInstant().toEpochMilli()
    val monthStart = if (l.hijri) com.risala.app.core.Hijri.of(today).let { com.risala.app.core.Hijri.toGregorian(it.year, it.month, 1) } else today.withDayOfMonth(1)
    val find = com.risala.app.data.Find(
        q, SCOPES[cat], who.takeIf { it.isNotEmpty() }?.let { listOf(Norm.phoneKey(it)) }, flag, star,
        from = when (date) { 1 -> ms(today); 2 -> ms(monthStart); 3 -> ms(LocalDate.ofEpochDay(day)); else -> 0 }, to = if (date == 3) ms(LocalDate.ofEpochDay(day).plusDays(1)) else 0,
    )
    LaunchedEffect(find) { delay(120); vm.find.value = find }
    val counts by produceState(emptyMap<Int, Int>(), find) { value = if (find.empty) emptyMap() else { delay(150); withContext(Dispatchers.IO) { st.searchCounts(find) } } }
    val rows = vm.found.collectAsLazyPagingItems()
    fun total(i: Int) = SCOPES[i]?.sumOf { counts[it] ?: 0 } ?: counts.values.sum()
    val names = listOf(l.t("All", "الكل"), catName(Cat.PERSONAL), catName(Cat.SERVICE), tabName(Tab.CODES), tabName(Tab.ADS))

    Column(Modifier.fillMaxSize().imePadding()) {
        FindBar(null, q, { q = it }, l.t("Search all messages", "ابحث في كل الرسائل")) { vm.back() }
        Pills(names.mapIndexed { i, n -> if (find.empty || total(i) == 0) n else n + " " + l.num(total(i)) }, cat, Modifier.padding(bottom = 6.dp)) { cat = it }
        val active = buildList<Pair<String, () -> Unit>> {
            if (who.isNotEmpty()) add(nameOf(who) to { who = "" })
            if (flag != 0) add(flagName(l, flag) to { flag = 0 }); if (star) add(l.t("Starred", "المميزة") to { star = false })
            if (date > 0) add((when (date) { 1 -> l.t("Today", "اليوم"); 2 -> l.monthTitle(today); else -> l.short(LocalDate.ofEpochDay(day), true) }) to { date = 0 })
        }
        if (active.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            active.take(3).forEach { (n, off) -> Row(Modifier.weight(1f, false).heightIn(min = 36.dp).clip(RoundedCornerShape(12.dp)).background(cs.surfaceVariant).clickable(role = Role.Button, onClickLabel = l.t("Remove", "إزالة"), onClick = off).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text(n, Modifier.weight(1f, false), fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Icon(Ic.close, null, Modifier.size(14.dp)) } }
        }
        if (find.empty) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            val recent by remember { st.dao.recent(5) }.collectAsState(emptyList())
            if (recent.isNotEmpty()) Column {
                SectionLabel(l.t("From a person", "من شخص"))
                Row(Modifier.fillMaxWidth()) { recent.forEach { c -> Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { who = c.address }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Avatar(c.address, 52.dp); Text(shortName(nameOf(c.address)), Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp), fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) } } }
            }
            Column {
                SectionLabel(l.t("Kind of content", "نوع المحتوى"))
                val kinds = listOf(Flag.IMAGE to Ic.image, Flag.LINK to Ic.link, Flag.APPOINTMENT to Ic.cal, Flag.AMOUNT to Ic.bank, Flag.PHONE to Ic.phone, 0 to Ic.star)
                kinds.chunked(2).forEach { two -> Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { two.forEach { (f, i) ->
                    Row(Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerLowest).border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp)).clickable(role = Role.Button) { if (f == 0) star = true else flag = f }.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(i, null, Modifier.size(22.dp), tint = cs.primary); FitText(if (f == 0) l.t("Starred", "المميزة") else flagName(l, f), fontSize = 15.sp, minSize = 11.sp, fontWeight = FontWeight.SemiBold, then = listOf(FitStep(if (f == 0) l.t("Starred", "المميزة") else flagName(l, f), 2, 6.sp)))
                    }
                } } }
            }
            Column {
                SectionLabel(l.t("Date", "التاريخ"))
                Pills(listOf(l.t("Any time", "أي وقت"), l.t("Today", "اليوم"), l.t("This month", "هذا الشهر"), l.t("Choose a day", "اختر يومًا")), date, Modifier) { if (it == 3) pickDay = true else date = it }
            }
            Note(Ic.shield, l.t("The search happens on your phone and nothing you type is saved.", "البحث داخل هاتفك، ولا نحفظ ما تبحث عنه.") + if (LocalSettings.current.privateOn) " " + l.t("Private chats do not show here.", "المحادثات الخاصة لا تظهر هنا.") else "")
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp)) {
            empty(rows, Ic.search, { l.t("Nothing found", "لا نتائج") }, { l.t("Try another word, or fewer filters.", "جرّب كلمة أخرى أو خيارات أقل.") })
            items(rows.itemCount, rows.itemKey { it.id }) { i ->
                val m = rows[i] ?: return@items
                MsgCardRow(i == 0, i == rows.itemCount - 1, { SenderIcon(m) }, nameOf(m.address), marked((if (m.mine) l.t("You: ", "أنت: ") else "") + around(m.body.ifEmpty { l.t("Picture", "صورة") }, q), q), l.ago(m.date, today), lines = 2) { vm.open(Page(Page.Kind.THREAD, m.threadId, m.address, m.id.toString()), space.wide) }
            }
        }
    }
    if (pickDay) DateSheet(if (day > 0) LocalDate.ofEpochDay(day) else today, past = true, { pickDay = false }) { day = it.toEpochDay(); date = 3; pickDay = false }
}

fun flagName(l: Lang, f: Int) = when (f) { Flag.IMAGE -> l.t("Pictures", "صور"); Flag.LINK -> l.t("Links", "روابط"); Flag.APPOINTMENT -> l.t("Appointments", "مواعيد"); Flag.AMOUNT -> l.t("Amounts", "مبالغ"); else -> l.t("Phone numbers", "أرقام هواتف") }

@Composable
fun SenderIcon(m: Msg) { val t = tones(); when (Cat.of(m.cat)) {
    Cat.SERVICE -> IconTile(serviceIcon(m.address, m.body.take(80)), t.stC, t.st); Cat.CODE -> IconTile(Ic.key, t.goldC, t.gold); Cat.AD -> IconTile(Ic.tag, t.roseC, t.rose)
    Cat.SCAM -> IconTile(Ic.warn, t.wkC, t.wk); Cat.BLOCKED -> IconTile(Ic.block, t.wkC, t.wk); Cat.PERSONAL -> Avatar(m.address, 40.dp)
} }

// ------------------------------------------------------------------------------------------ clean-up

/** A page with a header and content that scrolls; the header scrolls too on very low screens. */
@Composable
fun PageFrame(vm: AppVm, title: String, sub: String? = null, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val low = LocalSpace.current.low
    Column(Modifier.fillMaxSize()) {
        if (!low) TopBar(title, sub, { vm.back() }, actions = actions)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (low) TopBar(title, sub, { vm.back() }, compact = true, actions = actions)
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(18.dp), content = content)
        }
    }
}

@Composable
fun Section(title: String?, content: @Composable ColumnScope.() -> Unit) = Column { if (title != null) SectionLabel(title, Modifier.semantics { heading() }); DCard(content = content) }

@Composable
fun CleanPage(vm: AppVm) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val t = tones(); val s = LocalSettings.current; val space = LocalSpace.current
    val n = CleanKind.entries.associateWith { k -> remember(k) { st.cleanCount(k) }.collectAsState(0).value }
    val total = n.values.sum()
    PageFrame(vm, l.t("Clean up", "التنظيف"), l.t("Nothing is deleted before you check it", "لا يُحذف شيء قبل أن تراجعه")) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(cs.primaryContainer).padding(horizontal = 22.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (total > 0) FitText(l.num(total), fontSize = 60.sp, minSize = 30.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer, fontFamily = Amiri)
                Text(if (total == 0) l.t("Nothing to clean", "لا شيء للتنظيف") else l.t("old messages you can delete", if (total % 100 in 3..10) "رسائل قديمة يمكنك حذفها" else "رسالة قديمة يمكنك حذفها"), fontSize = if (total == 0) 22.sp else 15.sp, lineHeight = if (total == 0) 32.sp else 22.sp, fontWeight = FontWeight.Medium, color = cs.onPrimaryContainer)
            }
            Icon(Ic.broom, null, Modifier.size(56.dp), tint = cs.onPrimaryContainer)
        }
        Section(l.t("Choose what to check", "اختر ما تراجعه")) {
            @Composable fun r(k: CleanKind, i: ImageVector, a: String, b: String, bg: Color, fg: Color) = DRow(null, a, b, value = (n[k] ?: 0).takeIf { it > 0 }?.let { l.num(it) }, chevron = true, leading = { IconTile(i, bg, fg) }, onClick = { vm.open(Page(Page.Kind.CLEAN_LIST, a = k.name), space.wide) })
            r(CleanKind.CODES, Ic.key, l.t("Codes", "رموز التحقق"), l.t("No longer valid", "انتهت صلاحيتها"), t.goldC, t.gold)
            r(CleanKind.ADS, Ic.horn, l.t("Ads", "الإعلانات"), l.t("Older than ${s.adsDays.coerceAtMost(7)} days", if (s.adsDays == 1) "أقدم من يوم" else "أقدم من ٧ أيام"), t.roseC, t.rose)
            r(CleanKind.DELIVERED, Ic.box, l.t("Finished deliveries", "توصيل منتهٍ"), l.t("Parcels that arrived", "شحنات وصلت"), t.stC, t.st)
            r(CleanKind.BAD, Ic.warn, l.t("Suspicious and blocked", "المشبوهة والمحظورة"), l.t("Links we stopped", "روابط أوقفناها"), t.wkC, t.wk)
        }
        Section(l.t("Automatic deletion", "الحذف التلقائي")) {
            DSwitchRow(Ic.key, l.t("New codes", "الرموز الجديدة"), l.t("After ", "بعد ") + hoursName(l, s.codesHours) + l.t(" from arrival", " من وصولها"), s.codesAuto) { v -> st.prefs.set { it.copy(codesAuto = v) } }
            DSwitchRow(Ic.horn, l.t("New ads", "الإعلانات الجديدة"), l.t("After ", "بعد ") + daysName(l, s.adsDays) + l.t(" from arrival", " من وصولها"), s.adsAuto) { v -> st.prefs.set { it.copy(adsAuto = v) } }
        }
        Note(Ic.info, l.t("Only messages a clear rule recognised are deleted automatically. Anything doubtful stays.", "لا يُحذف تلقائيًا إلا ما عُرف نوعه بوضوح، وما فيه شك يبقى."))
    }
}

fun hoursName(l: Lang, h: Int) = when (h) { 1 -> l.t("an hour", "ساعة"); 168 -> l.t("a week", "أسبوع"); else -> l.t("$h hours", "${l.num(h)} ساعة") }
fun daysName(l: Lang, d: Int) = l.t(if (d == 1) "a day" else "$d days", l.count(d, "يوم", "يومين", "أيام", "يومًا"))

/** Everything of one kind, all chosen; the user takes out what should stay. Rows are read as they scroll in. */
@Composable
fun CleanListPage(vm: AppVm, kind: CleanKind) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val t = tones(); val space = LocalSpace.current; val scope = rememberCoroutineScope()
    val c = remember(kind) { vm.cleaning(kind) }
    val rows = c.rows.collectAsLazyPagingItems()
    val total by remember(kind) { st.cleanCount(kind) }.collectAsState(0)
    val chosen = (if (c.all) total - c.except.size else c.except.size).coerceAtLeast(0)
    var ask by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var done by rememberSaveable { mutableStateOf(-1) }; var kept by rememberSaveable { mutableStateOf(0) }
    val fg = when (kind) { CleanKind.CODES -> t.gold; CleanKind.ADS -> t.rose; CleanKind.DELIVERED -> t.st; CleanKind.BAD -> t.wk }
    fun name(n: Int) = when (kind) { CleanKind.CODES -> l.codes(n); CleanKind.ADS -> l.ads(n); else -> l.messages(n).replace("رسالتان", "رسالتين") }
    val title = when (kind) { CleanKind.CODES -> l.t("Old codes", "الرموز القديمة"); CleanKind.ADS -> l.t("Old ads", "الإعلانات القديمة"); CleanKind.DELIVERED -> l.t("Finished deliveries", "توصيل منتهٍ"); CleanKind.BAD -> l.t("Suspicious", "المشبوهة") }
    DisposableEffect(kind) { onDispose { } }
    if (done >= 0) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(if (space.low) 8.dp else 110.dp))
            Box(Modifier.size(104.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) { Icon(Ic.check, null, Modifier.size(52.dp), tint = cs.primary) }
            Text(l.t("Deleted ${name(done)}", "حُذف ${name(done)}"), Modifier.padding(top = 20.dp), fontSize = 30.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, fontFamily = Amiri, color = cs.primary, textAlign = TextAlign.Center)
            Text(if (kept > 0) l.t("Kept ${name(kept)}, as you chose.", "أبقينا ما اخترت بقاءه: ${name(kept)}.") else l.t("Nothing old is left here.", "لم يبقَ شيء قديم هنا."), fontSize = 15.sp, lineHeight = 26.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))
            BigButton(l.t("Done", "تم"), Modifier.fillMaxWidth()) { vm.endCleaning(); vm.back() }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(title, null, { vm.endCleaning(); vm.back() }, compact = space.low)
        Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cs.surfaceVariant).clickable(role = Role.Checkbox) { val on = chosen == total; c.all = !on; c.except.clear() }.heightIn(min = if (space.low) 46.dp else 58.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Check(if (chosen == 0) 0 else if (chosen == total) 2 else 1)
            val big = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
            @Composable fun count() = Text(l.t("${name(chosen)} chosen", "المحدد: ${name(chosen)}"), fontSize = 14.sp, lineHeight = 20.sp, color = cs.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(l.t("Select all", "تحديد الكل"), fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
                if (big) count() // large text: under it, not squeezed beside it
            }
            if (!big) count()
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), rememberLazyListState(), contentPadding = PaddingValues(bottom = 8.dp)) {
            empty(rows, Ic.check, { l.t("Nothing to clean here", "لا شيء للتنظيف هنا") }, { null })
            items(rows.itemCount, rows.itemKey { it.id }) { i ->
                val m = rows[i] ?: return@items
                val d = Lang.at(m.date).toLocalDate(); val key = l.monthKey(d)
                val newMonth = i == 0 || rows.peek(i - 1)?.let { l.monthKey(Lang.at(it.date).toLocalDate()) } != key
                val on = c.all != (m.id in c.except)
                Column {
                    if (newMonth) Text(l.monthTitle(d), Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 4.dp), fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = fg)
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox, onClickLabel = if (on) l.t("Keep", "إبقاء") else l.t("Choose", "تحديد")) { if (m.id in c.except) c.except.remove(m.id) else c.except.add(m.id) }.heightIn(min = 60.dp).padding(horizontal = 32.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Check(if (on) 2 else 0)
                        Column(Modifier.weight(1f)) {
                            Text(nameOf(m.address), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(m.body.replace('\n', ' '), fontSize = 13.5.sp, lineHeight = 20.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(l.listDate(d), fontSize = 12.5.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 2)
                    }
                }
            }
            if (rows.itemCount in 1 until total) item(key = "more") {
                Column { GhostRow(); GhostRow(); Text(l.t("${rows.itemCount} of $total shown", "ظهر ${l.num(rows.itemCount)} من ${l.num(total)}"), Modifier.fillMaxWidth().padding(8.dp), fontSize = 13.sp, lineHeight = 19.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center) }
            }
        }
        if (total > 0) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(cs.outlineVariant))
            BigButton(if (busy) l.t("Deleting…", "جارٍ الحذف…") else l.t("Delete ${name(chosen)}", "حذف ${name(chosen)}"), Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = if (space.low) 6.dp else 12.dp), t.wk, if (t.dark) Color(0xFF3B0B08) else Color.White, Ic.trash, enabled = chosen > 0 && !busy) { ask = true }
        }
    }
    if (ask) Sheet({ ask = false }) {
        SheetTitle(l.t("Delete ${name(chosen)}?", "حذف ${name(chosen)}؟"))
        Text(l.t("They are removed from your phone for good.", "تُحذف من هاتفك نهائيًا، ولا يمكن استرجاعها."), Modifier.padding(horizontal = 6.dp).padding(bottom = 16.dp), fontSize = 15.sp, lineHeight = 24.sp, color = cs.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton(l.t("Delete", "حذف"), Modifier.weight(1f), t.wk, if (t.dark) Color(0xFF3B0B08) else Color.White) { ask = false; busy = true; val keep = total - chosen; scope.launch { val n = withContext(Dispatchers.IO) { st.clean(kind, c.before, c.all, c.except.toSet()) }; kept = keep; done = n; busy = false } }
            BigButton(l.t("Cancel", "إلغاء"), Modifier.weight(1f), cs.surfaceVariant, cs.onSurface) { ask = false }
        }
    }
}

/** 0 empty, 1 some, 2 chosen. */
@Composable
private fun Check(state: Int) {
    val cs = MaterialTheme.colorScheme; val shape = RoundedCornerShape(9.dp)
    Box(Modifier.size(26.dp).clip(shape).then(if (state == 0) Modifier.border(2.dp, cs.onSurfaceVariant, shape) else Modifier.background(cs.primary)), contentAlignment = Alignment.Center) {
        if (state == 2) Icon(Ic.check, null, Modifier.size(18.dp), tint = cs.onPrimary) else if (state == 1) Box(Modifier.size(12.dp, 3.dp).clip(RoundedCornerShape(2.dp)).background(cs.onPrimary))
    }
}

@Composable
fun BlockedPage(vm: AppVm) {
    val l = LocalLang.current; val st = LocalStore.current; val space = LocalSpace.current; val t = tones()
    val rows = vm.bad.collectAsLazyPagingItems(); val rules by remember { st.dao.blocked() }.collectAsState(emptyList())
    Column(Modifier.fillMaxSize()) {
        TopBar(l.t("Blocked and suspicious", "محظورة ومشبوهة"), l.t("They arrive silently and stay until you delete them", "تصل بلا تنبيه وتبقى حتى تحذفها"), { vm.back() }, space.low)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            if (rules.isNotEmpty()) item(key = "rules") { Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 18.dp)) { Section(l.t("Blocked senders", "مرسلون محظورون")) { rules.forEach { r -> DRow(null, nameOf(r.address), leading = { IconTile(Ic.block, t.wkC, t.wk) }) { Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(role = Role.Button) { st.launch { st.unblock(r) } }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(l.t("Unblock", "إلغاء الحظر"), fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } } } } } }
            empty(rows, Ic.shield, { l.t("Nothing here", "لا شيء هنا") }, { l.t("Messages that look like fraud are kept here.", "تُجمع هنا الرسائل التي تشبه الاحتيال.") })
            items(rows.itemCount, rows.itemKey { it.id }) { i -> val m = rows[i] ?: return@items; MsgCardRow(i == 0, i == rows.itemCount - 1, { SenderIcon(m) }, nameOf(m.address), AnnotatedString(m.body.replace('\n', ' ')), l.ago(m.date), lines = 2) { if (m.cat == Cat.SCAM.id) vm.open(Page(Page.Kind.THREAD, m.threadId, m.address, m.id.toString()), space.wide) } }
        }
    }
}
