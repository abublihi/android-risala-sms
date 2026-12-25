package com.risala.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.SmsMessage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import com.risala.app.core.Cat
import com.risala.app.core.Lang
import com.risala.app.core.Norm
import com.risala.app.core.Why
import com.risala.app.data.IdProv
import com.risala.app.data.Msg
import com.risala.app.data.St
import com.risala.app.data.Store
import com.risala.app.sms.Mms
import com.risala.app.sms.Notifier
import com.risala.app.sms.Sender
import com.risala.app.sms.Visible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val LINK = Regex("""(?i)(?:https?://|www\.)[^\s<>"«»]+|(?<![@\w.])(?:[a-z0-9-]{1,40}\.)+(?:com|net|org|sa|ae|kw|qa|bh|om|eg|jo|io|co|me|ly|gl|xyz|top|info|click|link|site|online|shop|store|app|live|vip|icu|cc|gov|edu)(?:/[^\s<>"«»]*)?(?![\w@])""")
fun hostOf(u: String) = u.removePrefix("https://").removePrefix("http://").removePrefix("HTTP://").removePrefix("www.").substringBefore('/').substringBefore('?')
fun canReply(address: String) = address.none { it.isLetter() } && address.any { it.isDigit() } || address.contains(", ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = cs.background, contentColor = cs.onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), sheetMaxWidth = 560.dp,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(cs.outlineVariant)) },
    ) { Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(), content = content) }
}

@Composable
fun SheetTitle(text: String, color: Color = MaterialTheme.colorScheme.onSurface) = Text(text, Modifier.padding(horizontal = 6.dp), fontSize = 28.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, fontFamily = Amiri, color = color)

@Composable
fun MenuRow(icon: ImageVector, text: String, danger: Boolean = false, onClick: () -> Unit) {
    val t = tones(); val cs = MaterialTheme.colorScheme
    DRow(null, text, leading = { IconTile(icon, if (danger) t.wkC else cs.surfaceVariant, if (danger) t.wk else cs.onSurface) }, titleColor = if (danger) t.wk else null, onClick = onClick)
}

// ------------------------------------------------------------------------------------------ conversation

@Composable
fun ThreadPage(vm: AppVm, thread: Long, address: String, jump: Long) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val space = LocalSpace.current; val ctx = LocalContext.current; val s = LocalSettings.current
    val rows = vm.thread(thread).collectAsLazyPagingItems()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Msg?>(null) }
    var link by remember { mutableStateOf<Pair<Msg, String>?>(null) }
    var picture by remember { mutableStateOf<String?>(null) }
    // Searching inside this conversation.
    var finding by rememberSaveable { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Long>>(emptyList()) }
    var at by remember { mutableStateOf(0) }
    val known = st.contacts.all.collectAsState().value[Norm.phoneKey(address)] != null

    DisposableEffect(thread) { Visible.thread = thread; Notifier.clear(ctx, thread); onDispose { if (Visible.thread == thread) Visible.thread = null } }
    LaunchedEffect(thread, rows.itemCount) { st.markRead(thread) }
    suspend fun goTo(id: Long) { val m = st.dao.get(id) ?: return; val i = st.dao.positionOf(thread, m.date, m.id); withContext(Dispatchers.Main.immediate) { list.scrollToItem(i) } }
    LaunchedEffect(jump) { if (jump > 0) goTo(jump) }
    LaunchedEffect(q, finding) {
        hits = if (finding) Norm.query(q)?.let { st.dao.findIn(thread, it) } ?: emptyList() else emptyList(); at = 0
        hits.firstOrNull()?.let { goTo(it) }
    }
    // A message just sent brings the list to its end.
    LaunchedEffect(rows.itemSnapshotList.firstOrNull()?.id) { if (jump == 0L && !finding && list.firstVisibleItemIndex < 3) list.animateScrollToItem(0) }

    val head: @Composable () -> Unit = {
        if (finding) FindBar(address, q, { q = it }) { finding = false; q = "" }
        else androidx.compose.foundation.layout.BoxWithConstraints { val tight = maxWidth < 340.dp * LocalDensity.current.fontScale.coerceAtLeast(1f) // no room: calling moves to the menu
        Row(Modifier.fillMaxWidth().padding(start = if (space.wide) 16.dp else 8.dp, end = 12.dp, top = if (space.low) 4.dp else 8.dp, bottom = if (space.low) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!space.wide || vm.stack.size > 1) BackButton({ vm.back() })
            Avatar(address, if (space.low) 34.dp else 42.dp)
            Column(Modifier.weight(1f)) {
                // A number is made smaller rather than cut: half a number says nothing.
                if (!known && address.any { it.isDigit() } && address.none { it.isLetter() }) FitText("\u2066$address\u2069", fontSize = 18.sp, minSize = 9.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
                else Text(nameOf(address), fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (known && !space.low) FitText("\u2066$address\u2069", fontSize = 12.5.sp, minSize = 6.5.sp, color = cs.onSurfaceVariant)
            }
            IconTileButton(Ic.search, l.t("Search this chat", "بحث في المحادثة")) { finding = true }
            if (canReply(address) && !space.low && !tight) IconTileButton(Ic.phone, l.t("Call", "اتصال")) { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(address.substringBefore(", "))))) } }
            IconTileButton(Ic.more, l.t("More", "المزيد")) { menu = true }
        } }
        Box(Modifier.fillMaxWidth().height(1.dp).background(cs.outlineVariant))
    }
    val messages: @Composable (Modifier) -> Unit = { mod ->
        LazyColumn(mod.fillMaxWidth(), list, reverseLayout = true, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
            items(rows.itemCount, { i -> rows.peek(i)?.id ?: ("hole$i" as Any) }) { i ->
                val m = rows[i]
                if (m == null) { Box(Modifier.padding(vertical = 6.dp).height(40.dp).fillMaxWidth(0.5f).clip(RoundedCornerShape(20.dp)).background(cs.surfaceVariant)); return@items }
                val older = if (i + 1 < rows.itemCount) rows.peek(i + 1) else null
                val newer = if (i > 0) rows.peek(i - 1) else null
                val day = Lang.at(m.date).toLocalDate()
                Column(Modifier.fillMaxWidth()) {
                    if (i == rows.itemCount - 1 && canReply(address)) Note(Ic.tower, l.t("Your carrier can read text messages. Don’t send passwords here.", "شركة الاتصالات تستطيع قراءة الرسائل النصية. لا ترسل فيها كلمات مرور."), Modifier.padding(bottom = 12.dp))
                    if (older == null || Lang.at(older.date).toLocalDate() != day) DayChip(l.dayLabel(day), l.other(day))
                    if (m.cat == Cat.SCAM.id && !m.mine) ScamCard(vm, m)
                    val end = newer == null || newer.mine != m.mine || newer.date - m.date > 5 * 60_000L
                    Bubble(m, end, if (finding) q else "", hits.getOrNull(at) == m.id, onLink = { link = m to it }, onLong = { picked = m }, onPicture = { picture = it })
                }
            }
        }
    }
    val draft = rememberDraft(address) // kept here, so that folding the phone does not lose it
    val bottom: @Composable () -> Unit = {
        if (finding) FindNav(hits.size, at) { d -> at = (at + d).coerceIn(0, (hits.size - 1).coerceAtLeast(0)); hits.getOrNull(at)?.let { scope.launch { goTo(it) } } }
        else if (canReply(address)) Composer(address, draft) { text, pic, sub ->
            st.launch { if (pic != null) Mms.send(st, address, text, pic, sub) else Sender.send(st, address, text, sub) }
        }
        else Box(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), contentAlignment = Alignment.Center) { Text(l.t("You can’t reply to this sender", "لا يمكن الرد على هذا المرسل"), fontSize = 13.5.sp, lineHeight = 20.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center) }
    }

    // Half folded like a small laptop: the messages stand on the upper half, writing lies on the lower one.
    val fold = space.foldY
    if (fold != null) {
        val density = LocalDensity.current
        var top by remember { mutableStateOf(0f) }
        Column(Modifier.fillMaxSize().onGloballyPositioned { top = it.positionInWindow().y }) {
            val upper = with(density) { (fold.first - top).coerceAtLeast(200f).toDp() }
            Column(Modifier.fillMaxWidth().height(upper)) { head(); messages(Modifier.weight(1f)) }
            Spacer(Modifier.height(with(density) { (fold.second - fold.first).toDp() }))
            Column(Modifier.weight(1f).imePadding(), verticalArrangement = Arrangement.Top) { bottom() }
        }
    } else Column(Modifier.fillMaxSize().imePadding()) { head(); messages(Modifier.weight(1f)); bottom() }

    if (menu) ThreadMenu(vm, thread, address, null) { menu = false }
    picked?.let { m -> MessageMenu(vm, m) { picked = null } }
    link?.let { (m, u) -> LinkSheet(vm, m, u) { link = null } }
    picture?.let { PictureView(it) { picture = null } }
}

@Composable
private fun DayChip(text: String, other: String) {
    // A tap shows the other calendar.
    var flip by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.heightIn(min = 28.dp).clip(RoundedCornerShape(14.dp)).background(cs.surfaceVariant).clickable { flip = !flip }.padding(horizontal = 14.dp, vertical = 4.dp)) { Text(if (flip) other else text, fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant) }
    }
}

fun whyText(l: Lang, w: Why): String = when (w) {
    Why.LINK, Why.ODD_LINK -> l.t("The link’s address is unusual", "عنوان الرابط غير مألوف"); Why.SHORT_LINK -> l.t("A shortened link hides where it goes", "الرابط مختصر ويخفي وجهته")
    Why.UNKNOWN_SENDER -> l.t("The sender is not in your contacts", "المرسل ليس في جهات اتصالك"); Why.URGENT -> l.t("It hurries you", "يستعجلك")
    Why.PAYMENT -> l.t("It asks you to pay", "يطلب منك الدفع"); Why.PRIZE -> l.t("It promises money or a prize", "يعدك بمال أو جائزة")
    Why.ASKS_SECRET -> l.t("It asks for a code, a card or a transfer", "يطلب رمزًا أو بطاقة أو تحويلًا"); Why.IMPERSONATES -> l.t("It claims to be a known company", "ينتحل اسم جهة معروفة")
    Why.ACCOUNT_THREAT -> l.t("It says an account or parcel is stopped", "يدّعي أن حسابًا أو شحنة متوقفة")
}
private fun whyIcon(w: Why) = when (w) { Why.LINK, Why.ODD_LINK, Why.SHORT_LINK -> Ic.globe; Why.UNKNOWN_SENDER, Why.IMPERSONATES -> Ic.user; Why.URGENT -> Ic.clock; Why.PAYMENT, Why.PRIZE -> Ic.bank; else -> Ic.warn }

@Composable
private fun ScamCard(vm: AppVm, m: Msg) {
    val l = LocalLang.current; val t = tones(); var block by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(t.wkC).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Ic.warn, null, Modifier.size(22.dp), tint = t.wk); Text(l.t("This looks like fraud", "تشبه رسائل الاحتيال"), fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, color = t.wk) }
        Store.whyOf(m.why).take(3).forEach { Text("• " + whyText(l, it), Modifier.padding(top = 4.dp), fontSize = 13.5.sp, lineHeight = 20.sp, color = t.wk) }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(l.t("Block and delete", "حظر وحذف"), Modifier.weight(1f), t.wk, if (t.dark) Color(0xFF3B0B08) else Color.White) { block = true }
            BigButton(l.t("It is safe", "الرسالة سليمة"), Modifier.weight(1f), MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onSurface) { vm.store.launch { vm.store.move(m.address, Cat.PERSONAL) } }
        }
    }
    if (block) BlockSheet(vm, m.address) { block = false }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Bubble(m: Msg, last: Boolean, q: String, on: Boolean, onLink: (String) -> Unit, onLong: () -> Unit, onPicture: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme; val l = LocalLang.current; val t = tones()
    val fg = if (m.mine) cs.onPrimaryContainer else cs.onSurface
    val shape = RoundedCornerShape(22.dp, 22.dp, if (m.mine && last) 6.dp else 22.dp, if (!m.mine && last) 6.dp else 22.dp)
    Box(Modifier.fillMaxWidth().padding(vertical = 3.dp), contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier.padding(start = if (m.mine) 44.dp else 0.dp, end = if (m.mine) 0.dp else 44.dp).widthIn(max = 460.dp).clip(shape).background(if (m.mine) cs.primaryContainer else cs.surfaceContainerLowest)
                .then(if (m.mine) Modifier else Modifier.border(1.dp, cs.outlineVariant, shape)).combinedClickable(onLongClick = onLong, onLongClickLabel = l.t("Options", "خيارات"), onClick = {}).padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            com.risala.app.data.Att.read(m.media).forEach { a ->
                if (a.image) Picture(a.uri, Modifier.padding(top = 4.dp, bottom = 6.dp).fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = l.t("Open the picture", "فتح الصورة")) { onPicture(a.uri) })
                else FileCard(a, fg)
            }
            if (m.body.isNotEmpty()) Text(linkedText(m, q, on, onLink), fontSize = 15.5.sp, lineHeight = 24.sp, color = fg, style = TextStyle(textDirection = TextDirection.Content))
            if (last || m.status == St.FAILED || m.star) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (m.star) Icon(Ic.starFilled, l.t("Kept", "مميزة"), Modifier.size(12.dp), tint = t.gold)
                val state = if (!m.mine) "" else when (m.status) { St.SENDING -> l.t(" · Sending", " · جارٍ الإرسال"); St.FAILED -> l.t(" · Not sent", " · لم تُرسل"); St.DELIVERED -> l.t(" · Delivered", " · وصلت"); else -> l.t(" · Sent", " · أُرسلت") }
                Text(l.time(m.date) + state, fontSize = 12.sp, lineHeight = 18.sp, color = if (m.status == St.FAILED) t.wk else if (m.mine) fg.copy(alpha = 0.8f) else cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun linkedText(m: Msg, q: String, on: Boolean, onLink: (String) -> Unit): AnnotatedString {
    val cs = MaterialTheme.colorScheme; val t = tones(); val s = m.body
    return AnnotatedString.Builder().apply {
        append(s)
        LINK.findAll(s).forEach { r ->
            val bad = m.cat == Cat.SCAM.id
            addLink(LinkAnnotation.Clickable("link", TextLinkStyles(SpanStyle(color = if (bad) t.wk else if (m.mine) cs.onPrimaryContainer else cs.primary, textDecoration = if (bad) TextDecoration.LineThrough else TextDecoration.Underline))) { onLink(r.value) }, r.range.first, r.range.last + 1)
        }
        if (q.isNotBlank()) Norm.marks(s, q).forEach { addStyle(SpanStyle(background = if (on) cs.primary else t.goldC, color = if (on) cs.onPrimary else cs.onSurface), it.first, it.last + 1) }
    }.toAnnotatedString()
}

/** A video, a voice note, a contact or another file: the phone's own apps open it. */
@Composable
private fun FileCard(a: com.risala.app.data.Att, fg: Color) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val name = when { a.type.startsWith("video/") -> l.t("Video", "فيديو"); a.type.startsWith("audio/") -> l.t("Sound", "مقطع صوتي"); "vcard" in a.type -> l.t("Contact", "جهة اتصال"); else -> l.t("File", "ملف") }
    val locked = a.uri.startsWith("vault:"); var note by remember { mutableStateOf<String?>(null) }
    Row(Modifier.padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(cs.surfaceVariant).clickable(role = Role.Button, onClickLabel = l.t("Open", "فتح")) {
        // Opening hands the file to another app, so a private one has to leave the private chats first.
        if (locked) note = l.t("Move the chat out of Private to open it", "أعد المحادثة إلى القائمة لفتحه")
        else scope.launch { if (!com.risala.app.sms.Mms.open(ctx, st.bytes(a.uri), a.type)) note = l.t("No app on this phone opens it", "لا يوجد في هاتفك تطبيق يفتحه") }
    }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Ic.file, null, Modifier.size(24.dp), tint = cs.primary)
        Column { Text(name, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface); Text(note ?: l.t("Tap to open", "اضغط لفتحه"), fontSize = 12.5.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant) }
    }
}

@Composable
fun Picture(uri: String, modifier: Modifier) {
    val l = LocalLang.current; val st = LocalStore.current
    val bmp by produceState<android.graphics.Bitmap?>(null, uri) {
        value = st.bytes(uri)?.let { withContext(Dispatchers.Default) { com.risala.app.data.Pictures.decode(it, 1200) } }
    }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), l.t("Picture", "صورة"), modifier, contentScale = ContentScale.Crop)
    else Box(modifier.height(120.dp).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) { Icon(Ic.image, l.t("Picture", "صورة"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
fun PictureView(uri: String, onClose: () -> Unit) {
    val l = LocalLang.current
    androidx.compose.ui.window.Dialog(onClose, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = l.t("Close", "إغلاق"), onClick = onClose), contentAlignment = Alignment.Center) {
            val ctx = LocalContext.current; val st = LocalStore.current; val scope = rememberCoroutineScope(); var saved by remember { mutableStateOf(false) }
            val b by produceState<android.graphics.Bitmap?>(null, uri) { value = st.bytes(uri)?.let { withContext(Dispatchers.Default) { com.risala.app.data.Pictures.decode(it, 2400) } } }
            b?.let { Image(it.asImageBitmap(), l.t("Picture", "صورة"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            // Android 10 and later let an app add to the gallery without asking for anything.
            if (Build.VERSION.SDK_INT >= 29 && b != null) Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xCC1E2622)).clickable(enabled = !saved, role = Role.Button) { scope.launch { st.bytes(uri)?.let { saved = com.risala.app.sms.Mms.toGallery(ctx, it) } } }.heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 12.dp)) {
                Text(if (saved) l.t("Saved to the gallery", "حُفظت في الاستوديو") else l.t("Save to the gallery", "حفظ في الاستوديو"), fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ search inside

@Composable
fun FindBar(address: String?, q: String, onChange: (String) -> Unit, hint: String? = null, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme; val l = LocalLang.current
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BackButton(onClose)
        Row(Modifier.weight(1f).heightIn(min = if (address == null) 56.dp else 50.dp).clip(RoundedCornerShape(28.dp)).background(cs.surfaceContainerLowest).border(2.dp, cs.primary, RoundedCornerShape(28.dp)).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (address != null) Avatar(address, 28.dp)
            Field(q, onChange, hint ?: l.t("Search this chat", "ابحث في المحادثة"), Modifier.weight(1f).padding(vertical = 8.dp).focusRequester(focus), if (address == null) 18 else 16, single = true)
            if (q.isNotEmpty()) BackButton({ onChange("") }, Ic.close, l.t("Clear", "مسح"))
        }
    }
}
@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, size: Int = 16, single: Boolean = false, max: Int = 6, style: TextStyle = TextStyle(), number: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val st = TextStyle(fontFamily = PlexArabic, fontSize = size.sp, lineHeight = (size * 1.55f).sp, color = cs.onSurface, textDirection = TextDirection.Content).merge(style)
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = hint }, textStyle = st, singleLine = single, maxLines = if (single) 1 else max, cursorBrush = SolidColor(cs.primary),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, imeAction = if (single) androidx.compose.ui.text.input.ImeAction.Search else androidx.compose.ui.text.input.ImeAction.Default),
        decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (value.isEmpty()) Text(hint, style = st.copy(color = cs.onSurfaceVariant), maxLines = 1, overflow = TextOverflow.Ellipsis); inner() } },
    )
}

@Composable
private fun FindNav(n: Int, at: Int, onMove: (Int) -> Unit) {
    val l = LocalLang.current
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (n == 0) l.t("No results", "لا نتائج") else l.t("Result ${at + 1} of $n", "النتيجة ${l.num(at + 1)} من ${l.num(n)}"), Modifier.weight(1f), fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
        SmallTile(Ic.up, l.t("Older result", "النتيجة الأقدم")) { onMove(1) }
        SmallTile(Ic.down, l.t("Newer result", "النتيجة الأحدث")) { onMove(-1) }
    }
}

// ------------------------------------------------------------------------------------------ writing

/** What is written and not sent yet. */
class Draft(val text: androidx.compose.runtime.MutableState<String>, val pic: androidx.compose.runtime.MutableState<String?>)

@Composable
fun rememberDraft(address: String): Draft {
    val t = rememberSaveable(address) { mutableStateOf("") }; val p = rememberSaveable(address) { mutableStateOf<String?>(null) }
    return remember(t, p) { Draft(t, p) }
}

@Composable
fun Composer(address: String, draft: Draft = rememberDraft(address), onSend: (String, Uri?, Int) -> Unit) {
    val cs = MaterialTheme.colorScheme; val l = LocalLang.current; val ctx = LocalContext.current; val s = LocalSettings.current; val st = LocalStore.current; val space = LocalSpace.current
    var text by draft.text; var pic by draft.pic
    val sims = remember { Sender.sims(ctx) }
    var sub by rememberSaveable { mutableStateOf(s.sub.takeIf { x -> sims.any { it.id == x } } ?: -1) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) pic = u.toString() }
    val ready = text.isNotBlank() || pic != null
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = if (space.low) 4.dp else 10.dp)) {
        pic?.let { p ->
            Box(Modifier.padding(bottom = 8.dp)) {
                Picture(p, Modifier.size(96.dp).clip(RoundedCornerShape(18.dp)))
                Box(Modifier.align(Alignment.TopEnd).size(32.dp).clip(CircleShape).background(cs.onSurface).clickable { pic = null }.semantics { contentDescription = l.t("Remove the picture", "إزالة الصورة") }, contentAlignment = Alignment.Center) { Icon(Ic.close, null, Modifier.size(16.dp), tint = cs.background) }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(27.dp)).background(cs.surfaceContainerLowest).border(1.dp, cs.outlineVariant, RoundedCornerShape(27.dp)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.semantics { contentDescription = l.t("Add a picture", "إضافة صورة") }, contentAlignment = Alignment.Center) { Icon(Ic.plus, null, Modifier.size(22.dp), tint = cs.onSurfaceVariant) }
                Field(text, { text = it }, l.t("Message", "اكتب رسالة"), Modifier.weight(1f).padding(vertical = 12.dp), 16, max = if (space.low) 2 else 6)
                val count = remember(text) { counter(l, text) }
                if (count != null && pic == null) Text(count, Modifier.padding(horizontal = 6.dp), fontSize = 12.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant, maxLines = 1)
                if (sims.size > 1) Box(Modifier.padding(end = 4.dp).size(36.dp).clip(RoundedCornerShape(12.dp)).background(cs.primaryContainer).clickable { val i = sims.indexOfFirst { it.id == sub }; sub = sims[(i + 1).mod(sims.size)].id; st.prefs.set { it.copy(sub = sub) } }.semantics { contentDescription = l.t("SIM: ", "الشريحة: ") + simName(l, sims.firstOrNull { it.id == sub } ?: sims.first()) }, contentAlignment = Alignment.Center) {
                    SimIcon(sims.firstOrNull { it.id == sub } ?: sims.first(), cs.onPrimaryContainer)
                }
            }
            Box(Modifier.size(54.dp).clip(CircleShape).background(if (ready) cs.primary else cs.surfaceContainerHighest).clickable(enabled = ready, role = Role.Button) { onSend(text.trim(), pic?.let(Uri::parse), sub); text = ""; pic = null }.semantics { contentDescription = l.t("Send", "إرسال") }, contentAlignment = Alignment.Center) {
                Icon(Ic.send, null, Modifier.padding(start = 3.dp).size(25.dp), tint = if (ready) cs.onPrimary else cs.onSurfaceVariant)
            }
        }
    }
}

/** «٢٣ من ٧٠», shown when a message gets near its end or needs more than one part. */
fun counter(l: Lang, text: String): String? {
    if (text.isEmpty()) return null
    val c = runCatching { SmsMessage.calculateLength(text, false) }.getOrNull() ?: return null
    val size = c[1] + c[2]
    return if (c[0] == 1) l.t("${c[1]} of $size", "${l.num(c[1])} من ${l.num(size)}") else l.t("${c[0]} parts", l.count(c[0], "جزء", "جزآن", "أجزاء", "جزءًا"))
}

// ------------------------------------------------------------------------------------------ sheets

@Composable
fun BlockSheet(vm: AppVm, address: String, onClose: () -> Unit) {
    val l = LocalLang.current; val t = tones(); val cs = MaterialTheme.colorScheme
    Sheet(onClose) {
        SheetTitle(l.t("Block this sender?", "حظر هذا المرسل؟"))
        Text(nameOf(address), Modifier.padding(horizontal = 6.dp), fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(l.t("Its messages will arrive silently in Blocked, and stay there until you delete them.", "تصل رسائله بلا تنبيه إلى «المحظورة»، وتبقى فيها حتى تحذفها."), Modifier.padding(horizontal = 6.dp, vertical = 6.dp), fontSize = 14.5.sp, lineHeight = 23.sp, color = cs.onSurfaceVariant)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton(l.t("Block", "حظر"), Modifier.weight(1f), t.wk, if (t.dark) Color(0xFF3B0B08) else Color.White, Ic.block) {
                vm.store.launch { vm.store.block(address) }; vm.toast = l.t("Blocked", "حُظر المرسل"); onClose()
                vm.stack.removeAll { it.kind == Page.Kind.THREAD && Norm.phoneKey(it.a) == Norm.phoneKey(address) }
            }
            BigButton(l.t("Cancel", "إلغاء"), Modifier.weight(1f), cs.surfaceVariant, cs.onSurface, onClick = onClose)
        }
    }
}

/** A link is opened only after its real address is shown, unless a contact sent it. */
@Composable
fun LinkSheet(vm: AppVm, m: Msg, url: String, onClose: () -> Unit) {
    val l = LocalLang.current; val t = tones(); val cs = MaterialTheme.colorScheme; val ctx = LocalContext.current
    val bad = m.cat == Cat.SCAM.id
    var sure by remember { mutableStateOf(false) }; var block by remember { mutableStateOf(false) }
    fun go() { val u = if (url.contains("://")) url else "https://$url"; runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; onClose() }
    val friend = vm.store.contacts.find(m.address) != null || m.mine
    if (friend && !bad) { LaunchedEffect(url) { go() }; return }
    Sheet(onClose) {
        SheetTitle(if (bad) l.t("We did not open the link", "لم نفتح الرابط") else l.t("Open this link?", "فتح هذا الرابط؟"), if (bad) t.wk else cs.onSurface)
        Text(if (bad) l.t("The message looks like fraud. It was checked on your phone.", "الرسالة تشبه رسائل الاحتيال. الفحص تم داخل هاتفك.") else l.t("Check that the address belongs to the sender.", "تأكد أن العنوان يخص المرسل."), Modifier.padding(horizontal = 6.dp).padding(bottom = 14.dp), fontSize = 14.5.sp, lineHeight = 23.sp, color = cs.onSurfaceVariant)
        DCard {
            DRow(null, l.t("It goes to", "الرابط يذهب إلى"), "\u2066${hostOf(url)}\u2069", leading = { IconTile(Ic.globe, if (bad) t.wkC else null, if (bad) t.wk else null) })
            if (bad) Store.whyOf(m.why).filter { it != Why.LINK && it != Why.ODD_LINK }.take(3).forEach { w -> DRow(null, whyText(l, w), leading = { IconTile(whyIcon(w), t.wkC, t.wk) }) }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (bad) BigButton(l.t("Block and delete", "حظر وحذف"), Modifier.weight(1f), t.wk, if (t.dark) Color(0xFF3B0B08) else Color.White, Ic.block) { block = true }
            else BigButton(l.t("Open", "فتح"), Modifier.weight(1f)) { go() }
            BigButton(l.t("Close", "إغلاق"), Modifier.weight(1f), cs.surfaceVariant, cs.onSurface, onClick = onClose)
        }
        if (bad) Box(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { if (sure) go() else sure = true }.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
            Text(if (sure) l.t("Yes, open it", "نعم، افتح الرابط") else l.t("I know this sender, open it", "أعرف المرسل، افتح الرابط"), fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = if (sure) t.wk else cs.onSurfaceVariant)
        }
    }
    if (block) BlockSheet(vm, m.address) { block = false; onClose() }
}

@Composable
fun ThreadMenu(vm: AppVm, thread: Long, address: String, here: Cat?, onClose: () -> Unit) {
    val l = LocalLang.current; val st = LocalStore.current; val s = LocalSettings.current; val cs = MaterialTheme.colorScheme; val t = tones(); val ctx = LocalContext.current
    var step by remember { mutableStateOf(0) }
    if (step == 3) { BlockSheet(vm, address, onClose); return }
    Sheet(onClose) {
        when (step) {
            0 -> {
                Text(nameOf(address), Modifier.padding(horizontal = 6.dp).padding(bottom = 10.dp), fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                DCard {
                    if (canReply(address)) MenuRow(Ic.phone, l.t("Call", "اتصال")) { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(address.substringBefore(", "))))) }; onClose() }
                    MenuRow(Ic.layers, l.t("Move to another tab", "نقل إلى تبويب آخر")) { step = 1 }
                    if (st.contacts.find(address) == null && canReply(address)) MenuRow(Ic.user, l.t("Add to contacts", "إضافة إلى جهات الاتصال")) { runCatching { ctx.startActivity(Intent(Intent.ACTION_INSERT_OR_EDIT).setType("vnd.android.cursor.item/contact").putExtra("phone", address)) }; onClose() }
                    if (s.privateOn) MenuRow(Ic.lock, l.t("Move to Private", "نقل إلى الخاصة")) { st.launch { st.makePrivate(thread) }; vm.toast = l.t("Moved to Private", "نُقلت إلى الخاصة"); vm.stack.removeAll { it.id == thread }; onClose() }
                    MenuRow(Ic.block, l.t("Block", "حظر"), true) { step = 3 }
                    MenuRow(Ic.trash, l.t("Delete the conversation", "حذف المحادثة"), true) { step = 2 }
                }
            }
            1 -> {
                SheetTitle(l.t("Move to", "نقل إلى"))
                Text(l.t("The next messages from this sender go there too.", "تذهب إليه الرسائل القادمة من هذا المرسل أيضًا."), Modifier.padding(horizontal = 6.dp).padding(bottom = 12.dp), fontSize = 14.sp, lineHeight = 22.sp, color = cs.onSurfaceVariant)
                DCard { listOf(Cat.PERSONAL, Cat.SERVICE, Cat.AD).filter { it != here }.forEach { c ->
                    val name = catName(c)
                    MenuRow(when (c) { Cat.PERSONAL -> Ic.chat; Cat.SERVICE -> Ic.company; else -> Ic.horn }, name) { st.launch { st.move(address, c) }; vm.toast = l.t("Moved to $name", "نُقلت إلى $name"); onClose() }
                } }
            }
            2 -> {
                val n by remember { st.dao.threadCount(thread) }.collectAsState(0)
                SheetTitle(l.t("Delete the conversation?", "حذف المحادثة؟"))
                Text(l.t("${l.messages(n)} will be deleted from your phone. This can’t be undone.", "تُحذف من هاتفك ${l.messages(n)}، ولا يمكن استرجاعها."), Modifier.padding(horizontal = 6.dp).padding(bottom = 14.dp), fontSize = 14.5.sp, lineHeight = 23.sp, color = cs.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(l.t("Delete", "حذف"), Modifier.weight(1f), t.wk, if (t.dark) Color(0xFF3B0B08) else Color.White, Ic.trash) { st.launch { st.deleteThread(thread) }; vm.stack.removeAll { it.kind == Page.Kind.THREAD && it.id == thread }; onClose() }
                    BigButton(l.t("Cancel", "إلغاء"), Modifier.weight(1f), cs.surfaceVariant, cs.onSurface, onClick = onClose)
                }
            }
        }
    }
}

@Composable
private fun MessageMenu(vm: AppVm, m: Msg, onClose: () -> Unit) {
    val l = LocalLang.current; val st = LocalStore.current; val ctx = LocalContext.current; val space = LocalSpace.current
    Sheet(onClose) {
        Text(l.dow(Lang.at(m.date).toLocalDate()) + " " + l.full(Lang.at(m.date).toLocalDate()) + " · " + l.time(m.date), Modifier.padding(horizontal = 6.dp), fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
        Text(l.other(Lang.at(m.date).toLocalDate()), Modifier.padding(horizontal = 6.dp).padding(bottom = 10.dp), fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        DCard {
            if (m.status == St.FAILED && m.mine) MenuRow(Ic.repeat, l.t("Send again", "إعادة الإرسال")) { st.launch { val pic = com.risala.app.data.Att.read(m.media).firstOrNull { it.image }; if (pic != null) Mms.send(st, m.address, m.body, Uri.parse(pic.uri), m.sub) else Sender.send(st, m.address, m.body, m.sub); st.delete(listOf(IdProv(m.id, m.provId, m.mms, m.threadId))) }; onClose() }
            m.code?.let { c -> MenuRow(Ic.key, l.t("Copy the code", "نسخ الرمز")) { Notifier.copy(ctx, c); vm.toast = l.t("Copied", "نُسخ الرمز"); onClose() } }
            if (m.body.isNotEmpty()) MenuRow(Ic.copy, l.t("Copy the text", "نسخ النص")) { ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("message", m.body)); vm.toast = l.t("Copied", "نُسخ النص"); onClose() }
            if (m.body.isNotEmpty()) MenuRow(Ic.share, l.t("Forward", "إعادة توجيه")) { onClose(); vm.open(Page(Page.Kind.NEW, b = m.body), space.wide) }
            MenuRow(if (m.star) Ic.starFilled else Ic.star, if (m.star) l.t("Remove the star", "إلغاء التمييز") else l.t("Star: never deleted by itself", "تمييز: لا تُحذف تلقائيًا")) { st.launch { st.dao.star(m.id, !m.star) }; onClose() }
            MenuRow(Ic.trash, l.t("Delete", "حذف"), true) { st.launch { st.delete(listOf(IdProv(m.id, m.provId, m.mms, m.threadId))) }; onClose() }
        }
    }
}
