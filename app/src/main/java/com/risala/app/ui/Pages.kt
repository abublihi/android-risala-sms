package com.risala.app.ui

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.risala.app.data.Backup
import com.risala.app.data.St
import com.risala.app.data.Settings
import com.risala.app.data.VaultMsg
import com.risala.app.sms.CleanJob
import com.risala.app.sms.Sender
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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

/** Asks for the fingerprint, or the phone's own screen lock. */
fun unlock(a: FragmentActivity, title: String, onFail: () -> Unit = {}, onOk: () -> Unit) {
    val p = BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = onOk()
        override fun onAuthenticationError(code: Int, msg: CharSequence) = onFail()
    })
    val b = BiometricPrompt.PromptInfo.Builder().setTitle(title)
    if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
    runCatching { p.authenticate(b.build()) }.onFailure { onFail() }
}

@Composable
private fun secure(): Boolean = LocalContext.current.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

@Composable
private fun LockFace(title: String, sub: String, note: String?, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme; val low = LocalSpace.current.low
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBarInset.current), horizontalAlignment = Alignment.CenterHorizontally) {
        val s = if (low) 132.dp else 224.dp
        Spacer(Modifier.height(if (low) 8.dp else 36.dp))
        Box(Modifier.size(s).clip(CircleShape).background(cs.primaryContainer.copy(alpha = 0.35f)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = title }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(s * 0.74f).clip(CircleShape).background(cs.primaryContainer.copy(alpha = 0.7f)))
            Box(Modifier.size(s * 0.48f).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) { Icon(Ic.finger, null, Modifier.size(s * 0.24f), tint = cs.onPrimary) }
        }
        Text(title, Modifier.padding(top = 18.dp, start = 24.dp, end = 24.dp), fontSize = 21.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(sub, Modifier.padding(horizontal = 24.dp), fontSize = 14.5.sp, lineHeight = 22.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        if (note != null) Text(note, Modifier.padding(top = 22.dp).padding(horizontal = 40.dp).widthIn(max = 320.dp), fontSize = 14.sp, lineHeight = 23.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun LockedApp(vm: AppVm) {
    val l = LocalLang.current; val a = LocalContext.current.activity() as? FragmentActivity
    val title = l.t("Open Risala", "افتح رسالة")
    // Without a screen lock on the phone there is nothing to unlock with: the messages must not stay shut for ever.
    fun go() { if (a != null && a.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true) unlock(a, title) { vm.appOpen = true } else vm.appOpen = true }
    LaunchedEffect(Unit) { go() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LockFace(l.t("Unlock with your fingerprint", "افتح بالبصمة"), l.t("or your screen lock", "أو برمز قفل الهاتف"), null) { go() } }
}

// ------------------------------------------------------------------------------------------ private chats

private class Shown(val hash: String, val address: String, val text: String, val date: Long, val mine: Boolean, val unread: Int)

@Composable
fun PrivateTab(vm: AppVm) {
    val l = LocalLang.current; val st = LocalStore.current; val a = LocalContext.current.activity() as? FragmentActivity; val space = LocalSpace.current; val cs = MaterialTheme.colorScheme
    if (!vm.privateOpen) {
        val title = l.t("Private chats", "المحادثات الخاصة")
        Column(Modifier.fillMaxSize()) {
            TopBar(l.t("Private", "الخاصة"), l.t("Locked", "مقفلة"), compact = space.low)
            LockFace(l.t("Unlock with your fingerprint", "افتح بالبصمة"), l.t("or your screen lock", "أو برمز قفل الهاتف"), l.t("These chats are encrypted. They do not show in notifications or in the general search.", "محادثاتك هنا مشفّرة، ولا تظهر في الإشعارات ولا في البحث العام.")) { if (a != null) unlock(a, title) { vm.privateOpen = true } }
        }
        return
    }
    val threads by remember { st.dao.vaultThreads() }.collectAsState(emptyList()); val all by remember { st.dao.vaultAll() }.collectAsState(emptyList())
    var q by rememberSaveable { mutableStateOf("") }
    val rows by produceState<List<Shown>>(emptyList(), threads, all, q) {
        value = withContext(Dispatchers.Default) { runCatching {
            val by = all.groupBy { it.hash }
            threads.mapNotNull { t ->
                val ms = by[t.hash].orEmpty(); val address = st.vault.address(t)
                val hit = if (q.isBlank()) ms.firstOrNull() else ms.firstOrNull { m -> Norm.marks(st.vault.read(m).body, q).isNotEmpty() } ?: ms.firstOrNull()?.takeIf { Norm.marks(st.contacts.find(address)?.name ?: address, q).isNotEmpty() }
                if (hit == null && q.isNotBlank()) null else Shown(t.hash, address, hit?.let { h -> st.vault.read(h).let { o -> o.body.ifEmpty { if (o.media != null) l.t("Picture or file", "صورة أو ملف") else "" } } } ?: "", hit?.date ?: 0L, hit?.mine ?: false, ms.count { !it.read && !it.mine })
            }.sortedByDescending { it.date }
        }.getOrElse { vm.lockPrivate(); emptyList() } }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(l.t("Private", "الخاصة"), l.t("Locks as soon as you leave it", "تُقفل فور خروجك منها"), compact = space.low) { IconTileButton(Ic.lock, l.t("Lock now", "قفل الآن"), true) { vm.lockPrivate() } }
        Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainerLowest).border(1.dp, cs.outlineVariant, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Ic.search, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant); Field(q, { q = it }, l.t("Search private chats", "ابحث في المحادثات الخاصة"), Modifier.weight(1f).padding(vertical = 10.dp), 15, single = true)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarInset.current)) {
            items(rows.size, { rows[it].hash }) { i -> val r = rows[i]; PersonRow(r.address, nameOf(r.address), if (r.date > 0) l.ago(r.date) else null, marked((if (r.mine) l.t("You: ", "أنت: ") else "") + around(r.text, q), q), bold = r.unread > 0, first = i == 0, end = { if (r.unread > 0) Badge(l.num(r.unread)) }) { vm.open(Page(Page.Kind.PRIVATE_THREAD, a = r.hash), space.wide) } }
            item(key = "how") { Note(Ic.info, l.t("To add a chat, press and hold it in the list, then choose «Move to Private».", "لإضافة محادثة، اضغط عليها مطولًا في القائمة ثم اختر «نقل إلى الخاصة»."), Modifier.padding(16.dp)) }
        }
    }
}

@Composable
fun PrivateThreadPage(vm: AppVm, hash: String) {
    val l = LocalLang.current; val st = LocalStore.current; val cs = MaterialTheme.colorScheme; val space = LocalSpace.current
    if (!vm.privateOpen) { LaunchedEffect(Unit) { vm.lockPrivate() }; return }
    val raw by remember(hash) { st.dao.vaultMsgs(hash) }.collectAsState(emptyList())
    val threads by remember { st.dao.vaultThreads() }.collectAsState(emptyList())
    val address by produceState("", threads) { value = threads.firstOrNull { it.hash == hash }?.let { runCatching { st.vault.address(it) }.getOrNull() } ?: "" }
    val open = remember { androidx.compose.runtime.mutableStateMapOf<Long, com.risala.app.data.Vault.Opened>() }; var picture by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(raw) { raw.filter { it.id !in open }.chunked(50).forEach { part -> val got = withContext(Dispatchers.Default) { part.map { m -> m.id to (runCatching { st.vault.read(m) }.getOrNull() ?: com.risala.app.data.Vault.Opened("", "…")) } }; open.putAll(got) }; st.dao.vaultRead(hash) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackButton({ vm.back() }); Avatar(address, if (space.low) 34.dp else 42.dp)
            Column(Modifier.weight(1f)) { Text(nameOf(address), fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(l.t("Private, encrypted on this phone", "خاصة، مشفّرة في هاتفك"), fontSize = 12.5.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            IconTileButton(Ic.more, l.t("More", "المزيد")) { menu = true }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(cs.outlineVariant))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
            items(raw.size, { raw[it].id }) { i -> val v = raw[i]; val newer = raw.getOrNull(i - 1)
                Bubble(show(v, address, open[v.id]), newer == null || newer.mine != v.mine || newer.date - v.date > 300_000, "", false, {}, {}, { picture = it }) }
        }
        if (address.isNotEmpty() && canReply(address)) Composer(address) { t, pic, sub -> st.launch { if (pic != null) com.risala.app.sms.Mms.sendPrivate(st, hash, address, t, pic, sub) else Sender.sendPrivate(st, hash, address, t, sub) } }
    }
    picture?.let { PictureView(it) { picture = null } }
    if (menu) Sheet({ menu = false }) {
        DCard {
            MenuRow(Ic.chat, l.t("Move out of Private", "إعادة إلى كل الرسائل")) { menu = false; vm.back(); st.launch { val ok = runCatching { st.makePublic(hash) }.getOrDefault(false); withContext(Dispatchers.Main) { vm.toast = if (ok) l.t("Moved to All", "عادت إلى كل الرسائل") else l.t("Not moved: make Risala the main messaging app first", "لم تُنقل: اجعل «رسالة» التطبيق الأساسي أولًا") } } }
            MenuRow(Ic.trash, l.t("Delete the conversation", "حذف المحادثة"), true) { menu = false; vm.back(); st.launch { st.vault.drop(hash) } }
        }
    }
}
private fun show(v: VaultMsg, address: String, o: com.risala.app.data.Vault.Opened?) = Msg(id = v.id, provId = 0, threadId = 0, address = address, key = "", body = o?.body ?: "…", idx = "", date = v.date, mine = v.mine, status = v.status, media = o?.media)

// ------------------------------------------------------------------------------------------ settings

@Composable
fun SettingsPage(vm: AppVm) {
    val l = LocalLang.current; val s = LocalSettings.current; val st = LocalStore.current; val t = tones(); val space = LocalSpace.current; val a = LocalContext.current.activity() as? FragmentActivity; val scope = rememberCoroutineScope()
    fun set(f: (Settings) -> Settings) = st.prefs.set(f)
    var choose by remember { mutableStateOf<Triple<String, List<String>, Pair<Int, (Int) -> Unit>>?>(null) }
    var pass by remember { mutableStateOf<Pair<android.net.Uri, Boolean>?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> if (u != null) pass = u to true }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) pass = u to false }
    val secured = secure()
    PageFrame(vm, l.t("Settings", "الإعدادات")) {
        Section(l.t("Automatic deletion", "الحذف التلقائي")) {
            AutoDelete(l.t("Delete codes", "حذف الرموز"), l.t("Delete ads", "حذف الإعلانات"))
            DRow(Ic.broom, l.t("Clean old messages", "تنظيف الرسائل القديمة"), l.t("Check them and delete", "راجعها واحذفها دفعة واحدة"), chevron = true, onClick = { vm.open(Page(Page.Kind.CLEAN), space.wide) })
        }
        Section(l.t("Help and features", "المساعدة والمزايا")) {
            DRow(Ic.note, l.t("Guide", "الدليل"), l.t("What each feature does and how to use it", "شرح كل ميزة وطريقة استخدامها"), chevron = true, onClick = { vm.open(Page(Page.Kind.GUIDE), space.wide) })
            DRow(Ic.lock, l.t("Private chats", "المحادثات الخاصة"), if (s.privateOn) l.t("On", "مفعّلة") else l.t("Optional, off", "اختيارية، غير مفعّلة"), chevron = true, onClick = { vm.open(Page(Page.Kind.GUIDE_PRIVATE), space.wide) })
            DRow(Ic.shield, l.t("Privacy", "الخصوصية"), l.t("What the app protects and what it can’t", "ما يحميه التطبيق وما لا يحميه"), chevron = true, onClick = { vm.open(Page(Page.Kind.PRIVACY), space.wide) })
        }
        Section(l.t("Notifications", "الإشعارات")) {
            val o = listOf(l.t("The name only", "الاسم فقط"), l.t("The name and the message", "الاسم ونص الرسالة"), l.t("Nothing", "لا شيء")); val title = l.t("On the lock screen", "على شاشة القفل")
            DRow(Ic.bell, title, o[s.lockScreen.coerceIn(0, 2)], chevron = true, onClick = { choose = Triple(title, o, s.lockScreen to { i -> set { it.copy(lockScreen = i) } }) })
            DSwitchRow(Ic.users, l.t("Contact pictures", "صور جهات الاتصال"), l.t("In lists and notifications", "في القائمة والإشعارات"), s.photos) { v -> set { it.copy(photos = v) } }
        }
        Section(l.t("Lock", "القفل")) {
            DSwitchRow(Ic.finger, l.t("Lock the app", "قفل التطبيق بالبصمة"), if (secured) l.t("Each time it opens", "عند كل فتح") else l.t("Set a screen lock on your phone first", "فعّل قفل شاشة هاتفك أولًا"), s.appLock && secured) { v -> if (secured && a != null) unlock(a, l.t("Lock the app", "قفل التطبيق")) { vm.appOpen = true; set { it.copy(appLock = v) } } }
            DSwitchRow(Ic.shot, l.t("Block screenshots", "منع لقطات الشاشة"), l.t("And hide it in recent apps", "ويخفيه في التطبيقات الأخيرة"), s.noShots) { v -> set { it.copy(noShots = v) } }
        }
        Section(l.t("Backup", "النسخ الاحتياطي")) {
            DRow(Ic.file, l.t("One encrypted file", "ملف واحد مشفّر"), l.t("With your own password, kept where you like", "بكلمة مرور منك، تحفظه حيث تشاء"), chevron = true, onClick = { runCatching { save.launch("Risala-${LocalDate.now()}.risala") } })
            DRow(Ic.down, l.t("Restore from a file", "استعادة من ملف"), chevron = true, onClick = { runCatching { load.launch(arrayOf("*/*")) } })
        }
        Section(l.t("Display", "العرض")) {
            DRow(Ic.cal, l.t("Dates", "التاريخ"), if (s.dates == 0) l.t("Hijri with Gregorian", "الهجري مع الميلادي") else l.t("Tap a date in a chat to see the other", "يظهر الآخر عند الضغط عليه في المحادثة"))
            Seg(listOf(l.t("Both", "الاثنان معًا"), l.t("Hijri", "هجري"), l.t("Gregorian", "ميلادي")), s.dates.coerceIn(0, 2), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { i -> set { it.copy(dates = i) } }
            val g = listOf(l.t("As the phone", "مثل الهاتف"), "العربية", "English"); val gt = l.t("Language", "اللغة")
            DRow(Ic.globe, gt, g[s.language.coerceIn(0, 2)], chevron = true, onClick = { choose = Triple(gt, g, s.language to { i -> set { it.copy(language = i) } }) })
            val h = listOf(l.t("As the phone", "مثل الهاتف"), l.t("Light", "فاتح"), l.t("Dark", "داكن")); val ht = l.t("Theme", "المظهر")
            DRow(Ic.theme, ht, h[s.theme.coerceIn(0, 2)], chevron = true, onClick = { choose = Triple(ht, h, s.theme to { i -> set { it.copy(theme = i) } }) })
        }
        Section(null) { DRow(null, l.t("Blocked and suspicious", "محظورة ومشبوهة"), leading = { IconTile(Ic.block, t.wkC, t.wk) }, value = remember { st.dao.badCount() }.collectAsState(0).value.takeIf { it > 0 }?.let { l.num(it) }, chevron = true, onClick = { vm.open(Page(Page.Kind.BLOCKED), space.wide) }) }
    }
    choose?.let { (title, opts, c) -> Sheet({ choose = null }) { SheetTitle(title); Spacer(Modifier.height(10.dp)); DCard { opts.forEachIndexed { i, o -> DRow(null, o, onClick = { c.second(i); choose = null }) { if (i == c.first) Icon(Ic.check, l.t("Chosen", "المختار"), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) } } } } }
    pass?.let { (u, w) -> PasswordSheet(w, { pass = null }) { p, fail ->
        fun run() { scope.launch { val n = withContext(Dispatchers.IO) { runCatching { if (w) Backup.write(st, u, p.toCharArray()) else Backup.read(st, u, p.toCharArray()) }.getOrDefault(-2) }
            if (n >= 0) { pass = null; vm.toast = if (w) l.t("Saved ${l.messages(n)}", "حُفظت ${l.messages(n)}") else l.t("Added ${l.messages(n)}", if (n == 0) "كل الرسائل موجودة من قبل" else "أُضيفت ${l.messages(n)}") } else fail(if (n == -1) l.t("Wrong password or file", "كلمة المرور أو الملف غير صحيح") else l.t("Something went wrong with the file", "تعذر التعامل مع الملف")) } }
        if (w && s.privateOn && a != null) unlock(a, l.t("Include private chats", "تضمين المحادثات الخاصة"), { fail(l.t("Unlock to include private chats", "افتح القفل لتضمين المحادثات الخاصة")) }) { run() } else run()
    } }
}

@Composable
private fun PasswordSheet(write: Boolean, onClose: () -> Unit, onGo: (String, (String) -> Unit) -> Unit) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; var p by remember { mutableStateOf("") }; var e by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    Sheet(onClose) {
        SheetTitle(if (write) l.t("Choose a password", "اختر كلمة مرور") else l.t("The file’s password", "كلمة مرور الملف"))
        Text(if (write) l.t("Without it nobody can open the file, not even us. Write it down somewhere safe. The file keeps texts, not pictures.", "لا يمكن فتح الملف بدونها، ولا نستطيع استرجاعها لك. احفظها في مكان آمن. الملف يحفظ النصوص، أما الصور فلا.") else l.t("The one you chose when saving.", "التي اخترتها عند الحفظ."), Modifier.padding(horizontal = 6.dp).padding(bottom = 12.dp), fontSize = 14.5.sp, lineHeight = 23.sp, color = cs.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerLowest).border(1.5.dp, cs.primary, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) { Field(p, { p = it; e = null }, l.t("At least 6 characters", "٦ أحرف على الأقل"), Modifier.fillMaxWidth(), 17, single = true) }
        e?.let { Text(it, Modifier.padding(6.dp), fontSize = 13.5.sp, lineHeight = 20.sp, color = cs.error) }
        Spacer(Modifier.height(14.dp))
        BigButton(if (busy) l.t("One moment…", "لحظة…") else if (write) l.t("Save", "حفظ") else l.t("Restore", "استعادة"), Modifier.fillMaxWidth(), enabled = p.length >= 6 && !busy) { busy = true; onGo(p) { e = it; busy = false } }
    }
}

// ------------------------------------------------------------------------------------------ guide, privacy

@Composable
fun GuidePage(vm: AppVm) {
    val l = LocalLang.current; val t = tones(); val s = LocalSettings.current; val space = LocalSpace.current; var open by rememberSaveable { mutableStateOf(-1) }
    @Composable fun ColumnScope.item(i: Int, icon: ImageVector, a: String, b: String, text: String, bg: Color? = null, fg: Color? = null, go: String? = null, page: Page? = null) {
        DRow(null, a, b, leading = { IconTile(icon, bg, fg) }, onClick = { open = if (open == i) -1 else i }) { Icon(Ic.chevDown, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (open == i) Column(Modifier.padding(start = 70.dp, end = 16.dp, bottom = 14.dp)) {
            Text(text, fontSize = 14.5.sp, lineHeight = 24.sp)
            if (go != null && page != null) Box(Modifier.padding(top = 8.dp).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.primaryContainer).clickable(role = Role.Button) { vm.open(page, space.wide) }.padding(horizontal = 18.dp, vertical = 9.dp), contentAlignment = Alignment.Center) { Text(go, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
    }
    PageFrame(vm, l.t("Guide", "الدليل"), l.t("Getting the most out of Risala", "كيف تستفيد من رسالة")) {
        Section(l.t("Every day", "كل يوم")) {
            item(0, Ic.search, l.t("Finding messages", "البحث في الرسائل"), l.t("By name, word, date or kind", "باسم أو كلمة أو تاريخ أو نوع"), l.t("Press the search button on any tab. You can type a word, or choose a person, a date, or a kind such as links, amounts and pictures, and combine them. Inside a chat, the search button looks in that chat only.", "اضغط زر البحث في أي تبويب. اكتب كلمة، أو اختر شخصًا أو تاريخًا أو نوعًا مثل الروابط والمبالغ والصور، ويمكنك الجمع بينها. داخل المحادثة، زر البحث يبحث فيها وحدها."), go = l.t("Search now", "ابحث الآن"), page = Page(Page.Kind.SEARCH))
            item(1, Ic.cal, l.t("Sending later", "جدولة رسالة"), l.t("Hijri or Gregorian date", "بالتاريخ الهجري أو الميلادي"), l.t("In a new message, tap «When» and choose a time. The phone sends it by itself, even if the app is closed. The phone must be on.", "في رسالة جديدة، اضغط «وقت الإرسال» واختر الوقت. يرسلها الهاتف وحده حتى لو كان التطبيق مغلقًا، بشرط أن يكون الهاتف يعمل."), go = l.t("New message", "رسالة جديدة"), page = Page(Page.Kind.NEW))
        }
        Section(l.t("Keeping order", "ترتيب الرسائل")) {
            item(2, Ic.layers, l.t("How messages are sorted", "كيف تُرتّب الرسائل"), l.t("On your phone, without internet", "داخل هاتفك وبلا إنترنت"), l.t("Everything is in All, newest first. Codes, Companies and Ads each show one kind alone, by who sent it and what it says, and companies are grouped by what they are. Contacts always count as people. If one is in the wrong place, press and hold it, choose «Move to another tab», and the app remembers that sender.", "كل رسائلك في «الكل»، الأحدث أولًا. و«الرموز» و«الشركات» و«الإعلانات» يعرض كل منها نوعًا لحاله حسب المرسل ونص الرسالة، والشركات مجمّعة حسب نوعها. أما جهات اتصالك فتُعد أشخاصًا دائمًا. إذا وجدت رسالة في غير مكانها، اضغط عليها مطولًا ثم «نقل إلى تبويب آخر»، ويتذكر التطبيق هذا المرسل."))
            item(3, Ic.clock, l.t("Automatic deletion", "الحذف التلقائي"), l.t("Codes and ads only", "للرموز والإعلانات فقط"), l.t("Off until you turn it on in Settings. Then new codes and ads are deleted after the time you set. Star a message to keep it. Messages that arrived before you turned it on are never deleted by themselves.", "مطفأ حتى تشغّله من الإعدادات. بعدها تُحذف الرموز والإعلانات الجديدة بعد المدة التي تحددها. ميّز الرسالة بنجمة لتبقى. أما الرسائل التي وصلت قبل تشغيله فلا تُحذف وحدها أبدًا."))
            item(4, Ic.broom, l.t("Cleaning old messages", "تنظيف القديم"), l.t("Choose what goes and what stays", "اختر ما يُحذف وما يبقى"), l.t("The app gathers old codes and ads, all selected. Take out what you want to keep, then delete the rest at once.", "يجمع التطبيق الرموز والإعلانات القديمة محددة كلها. ألغِ تحديد ما تريد إبقاءه، ثم احذف الباقي دفعة واحدة."), go = l.t("Open clean-up", "افتح التنظيف"), page = Page(Page.Kind.CLEAN))
        }
        Section(l.t("Safety", "الأمان")) {
            item(5, Ic.warn, l.t("Suspicious links", "الروابط المشبوهة"), l.t("How they are found and what to do", "كيف نكتشفها وماذا تفعل"), l.t("The app looks for several signs together: an unknown sender, an odd or shortened link, hurry, and asking for money or a code. It stops the link and tells you why. It can be wrong or miss one, so never give a code to anyone.", "يبحث التطبيق عن عدة علامات معًا: مرسل غير معروف، ورابط غريب أو مختصر، واستعجال، وطلب مال أو رمز. عندها يوقف الرابط ويخبرك بالسبب. قد يخطئ أو تفوته رسالة، فلا تعطِ أي رمز لأحد."), t.wkC, t.wk)
            DRow(Ic.shield, l.t("What the app protects", "ما يحميه التطبيق"), l.t("And what it can’t", "وما لا يستطيع حمايته"), chevron = true, onClick = { vm.open(Page(Page.Kind.PRIVACY), space.wide) })
        }
        Section(l.t("Extra features", "مزايا إضافية")) { DRow(Ic.lock, l.t("Private chats", "المحادثات الخاصة"), l.t("A lock and encryption, for those who need them", "قفل وتشفير لمن يحتاجهما"), onClick = { vm.open(Page(Page.Kind.GUIDE_PRIVATE), space.wide) }) { Tag(if (s.privateOn) l.t("On", "مفعّلة") else l.t("Off", "غير مفعّلة"), if (s.privateOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, if (s.privateOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) } }
    }
}

@Composable
fun GuidePrivatePage(vm: AppVm) {
    val l = LocalLang.current; val s = LocalSettings.current; val st = LocalStore.current; val cs = MaterialTheme.colorScheme; val a = LocalContext.current.activity() as? FragmentActivity; val scope = rememberCoroutineScope(); val secured = secure()
    var off by remember { mutableStateOf(false) }
    PageFrame(vm, l.t("Private chats", "المحادثات الخاصة"), if (s.privateOn) l.t("An extra feature, on", "ميزة إضافية، مفعّلة") else l.t("An extra feature, off", "ميزة إضافية، غير مفعّلة")) {
        Text(l.t("A locked place inside the app for chats you do not want seen by whoever holds your phone. They are kept encrypted: nobody can read them without your fingerprint or screen lock.", "مكان مقفل داخل التطبيق لمحادثات لا تريد أن يراها من يمسك هاتفك. تُحفظ مشفّرة، أي لا يقرؤها أحد دون بصمتك أو رمز هاتفك."), Modifier.padding(horizontal = 6.dp), fontSize = 16.sp, lineHeight = 27.sp)
        Section(l.t("How to use them", "طريقة الاستخدام")) {
            listOf(l.t("Turn the feature on", "فعّل الميزة") to l.t("A «Private» tab appears in the bar", "يظهر تبويب «الخاصة» في الشريط"), l.t("Move a chat into it", "انقل محادثة إليها") to l.t("Press and hold it, then «Move to Private»", "اضغط عليها مطولًا ثم «نقل إلى الخاصة»"), l.t("Open it with your fingerprint", "افتحها ببصمتك") to l.t("It locks as soon as you leave", "وتُقفل فور خروجك منها"))
                .forEachIndexed { i, (x, y) -> DRow(null, x, y, leading = { Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) { Text(l.num(i + 1), fontSize = 32.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, fontFamily = Amiri, color = cs.primary) } }) }
        }
        Column {
            SectionLabel(l.t("Before you turn it on", "قبل أن تفعّلها"))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(cs.surfaceVariant).padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(Ic.finger to l.t("Your phone needs a fingerprint or a screen lock. If you remove the screen lock later, these chats can no longer be opened.", "يحتاج هاتفك إلى بصمة أو رمز قفل. إذا أزلت قفل الشاشة لاحقًا فلن تُفتح هذه المحادثات."), Ic.file to l.t("Keep a backup. Without one these chats are lost if the phone is lost.", "احفظ نسخة احتياطية، فبدونها تضيع هذه المحادثات إن ضاع الهاتف."), Ic.tower to l.t("Encryption protects what is on your phone, not what passes through your carrier.", "التشفير يحمي ما في هاتفك، لا ما يمر عبر شركة الاتصالات."))
                    .forEach { (i, x) -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Icon(i, null, Modifier.padding(top = 2.dp).size(20.dp), tint = cs.onSurfaceVariant); Text(x, fontSize = 14.sp, lineHeight = 23.sp) } }
            }
        }
        if (!s.privateOn) {
            BigButton(l.t("Turn on", "تفعيل"), Modifier.fillMaxWidth(), enabled = secured) { runCatching { st.vault.create() }.onSuccess { st.prefs.set { it.copy(privateOn = true) }; vm.toast = l.t("On. The Private tab is in the bar.", "فُعّلت. تجد تبويب «الخاصة» في الشريط.") }.onFailure { vm.toast = l.t("This phone could not create the key", "تعذر إنشاء المفتاح على هذا الهاتف") } }
            Text(if (secured) l.t("You can turn it off later; the chats go back to the list.", "يمكنك إيقافها لاحقًا، وتعود المحادثات إلى القائمة.") else l.t("Set a screen lock in your phone’s settings first.", "فعّل قفل الشاشة من إعدادات هاتفك أولًا."), Modifier.fillMaxWidth(), fontSize = 13.sp, lineHeight = 20.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        } else BigButton(l.t("Turn off", "إيقاف الميزة"), Modifier.fillMaxWidth(), cs.surfaceVariant, cs.onSurface) { off = true }
    }
    if (off) Sheet({ off = false }) {
        SheetTitle(l.t("Turn private chats off?", "إيقاف المحادثات الخاصة؟")); Text(l.t("Your private chats go back to the list, without encryption.", "تعود محادثاتك الخاصة إلى القائمة بلا تشفير."), Modifier.padding(horizontal = 6.dp).padding(bottom = 14.dp), fontSize = 14.5.sp, lineHeight = 23.sp, color = cs.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton(l.t("Turn off", "إيقاف"), Modifier.weight(1f)) { off = false; if (a != null) unlock(a, l.t("Private chats", "المحادثات الخاصة")) { scope.launch { runCatching { withContext(Dispatchers.IO) { st.dao.vaultThreadList().forEach { st.makePublic(it.hash) } } }.onSuccess { st.prefs.set { it.copy(privateOn = false) }; st.vault.destroy(); if (vm.tab == Tab.PRIVATE) vm.tab = Tab.ALL } } } }
            BigButton(l.t("Cancel", "إلغاء"), Modifier.weight(1f), cs.surfaceVariant, cs.onSurface) { off = false }
        }
    }
}

@Composable
fun PrivacyPage(vm: AppVm) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val s = LocalSettings.current; val space = LocalSpace.current
    @Composable fun ok() = Icon(Ic.check, null, Modifier.size(22.dp), tint = cs.primary)
    PageFrame(vm, l.t("Privacy", "الخصوصية")) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(cs.primaryContainer).padding(horizontal = 22.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(l.t("What leaves your phone for us?", "ما الذي يخرج من هاتفك إلينا؟"), fontSize = 14.5.sp, lineHeight = 21.sp, color = cs.onPrimaryContainer); FitText(l.t("Nothing", "لا شيء"), fontSize = 48.sp, minSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Amiri, color = cs.onPrimaryContainer) }
            Icon(Ic.shield, null, Modifier.size(56.dp), tint = cs.onPrimaryContainer)
        }
        Section(l.t("What the app protects", "ما يحميه التطبيق")) {
            DRow(Ic.noNet, l.t("No internet permission", "بلا إذن إنترنت"), l.t("It can’t send your texts to any server", "لا يستطيع إرسال رسائلك إلى أي خادم")) { ok() }
            DRow(Ic.lock, l.t("Private chats are encrypted", "المحادثات الخاصة مشفّرة"), if (s.privateOn) l.t("With a key that stays on your phone", "بمفتاح لا يخرج من هاتفك") else l.t("If you turn them on in the Guide", "إذا فعّلتها من الدليل")) { if (s.privateOn) ok() }
            DRow(Ic.user, l.t("No account and no ads of ours", "بلا حساب ولا إعلانات منا"), l.t("And no usage statistics", "ولا إحصاءات استخدام")) { ok() }
        }
        Section(l.t("What it can’t protect", "ما لا يستطيع حمايته")) {
            DRow(Ic.tower, l.t("Your carrier", "شركة الاتصالات"), l.t("Texts pass through it unencrypted", "تمر عبرها الرسائل النصية دون تشفير"), neutralTile = true)
            DRow(Ic.users, l.t("The other person", "الطرف الآخر"), l.t("They keep their copy of the chat", "يحتفظ بنسخته من المحادثة"), neutralTile = true)
            DRow(Ic.layers, l.t("Apps you let read SMS", "تطبيقات سمحت لها بالرسائل"), l.t("They may read texts as they arrive", "قد تقرأ الرسائل لحظة وصولها"), neutralTile = true)
        }
        Section(null) { val t = tones(); DRow(null, l.t("Blocked and suspicious", "محظورة ومشبوهة"), leading = { IconTile(Ic.block, t.wkC, t.wk) }, chevron = true, onClick = { vm.open(Page(Page.Kind.BLOCKED), space.wide) }) }
    }
}

// ------------------------------------------------------------------------------------------ first run

@Composable
fun Onboarding(vm: AppVm) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }; var step by rememberSaveable { mutableStateOf(1) }
    /** Which permission the phone is asking about; -1 when none. */
    var asking by rememberSaveable { mutableStateOf(-1) }
    if (step == 2) { DateStep({ step = 1 }) { step = 3 }; return }
    if (step == 3) { CleanStep({ step = 2 }) { st.prefs.set { it.copy(onboarded = true) }; CleanJob.plan(ctx); vm.stack.clear(); scope.launch { st.contacts.load() }; vm.resync() }; return }
    val then = remember { mutableStateOf<(Int) -> Unit>({}) }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++; then.value(asking + 1) }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++; then.value(asking + 1) }
    val isDefault = remember(tick) { st.isDefault }; val people = remember(tick) { st.has(Manifest.permission.READ_CONTACTS) }
    val notes = remember(tick) { Build.VERSION.SDK_INT < 33 || st.has(Manifest.permission.POST_NOTIFICATIONS) }
    // «Next» asks for one permission after another. What is already allowed is passed over, and a «no» goes on just like a «yes».
    fun ask(from: Int) {
        for (i in from..3) {
            asking = i
            val sent = when (i) {
                0 -> !st.isDefault && runCatching { role.launch(roleIntent(ctx)) }.isSuccess
                1 -> st.isDefault && !st.has(Manifest.permission.READ_PHONE_STATE) && runCatching { perms.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS)) }.isSuccess
                2 -> !st.has(Manifest.permission.READ_CONTACTS) && runCatching { perms.launch(arrayOf(Manifest.permission.READ_CONTACTS)) }.isSuccess
                else -> Build.VERSION.SDK_INT >= 33 && !st.has(Manifest.permission.POST_NOTIFICATIONS) && runCatching { perms.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }.isSuccess
            }
            if (sent) return
        }
        asking = -1; vm.isDefault = st.isDefault; step = 2
    }
    then.value = ::ask
    @Composable fun Done(done: Boolean) { if (done) Icon(Ic.check, l.t("Allowed", "مسموح"), Modifier.padding(horizontal = 10.dp).size(24.dp), tint = cs.primary) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val low = maxHeight < 480.dp; val wide = maxWidth >= 600.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!low) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)).background(cs.primaryContainer), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 76.dp, bottom = 44.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) { Icon(Ic.user, null, Modifier.size(26.dp), tint = cs.onPrimary) }
                        Box(Modifier.clip(RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp)).background(cs.surfaceContainerLowest).padding(horizontal = 18.dp, vertical = 10.dp)) { Text(l.t("Hello", "السلام عليكم"), fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium) }
                    }
                    Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp)).background(cs.primary).padding(horizontal = 18.dp, vertical = 10.dp)) { Text(l.t("Hello, welcome", "وعليكم السلام، حيّاك"), fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = cs.onPrimary) }
                }
            }
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(top = if (low) 28.dp else 14.dp, bottom = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    FitText(l.t("Welcome to Risala", "مرحبًا بك في رسالة"), fontSize = 36.sp, minSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Amiri, color = cs.primary)
                    Text(l.t("Messages in order, easy to find, and everything stays on your phone.", "رسائلك مرتبة، والبحث فيها أسهل، وكل شيء يبقى في هاتفك."), fontSize = 15.sp, lineHeight = 25.sp, color = cs.onSurfaceVariant)
                }
                Section(l.t("«Next» asks you for", "عند ضغط «التالي» يسألك الهاتف عن")) {
                    DRow(Ic.chat, l.t("Main messaging app", "تطبيق الرسائل الأساسي"), l.t("To receive and send your texts", "ليستقبل رسائلك ويرسلها")) { Done(isDefault) }
                    DRow(Ic.users, l.t("Contacts", "جهات الاتصال"), l.t("To show names and pictures", "لعرض الأسماء والصور")) { Done(people) }
                    DRow(Ic.bell, l.t("Notifications", "الإشعارات"), l.t("To know when a message arrives", "لتعرف بوصول رسالة")) { Done(notes) }
                }
                Dots(1)
                BigButton(l.t("Next", "التالي"), Modifier.fillMaxWidth()) { ask(0) }
                Text(l.t("Say yes or no, you go on either way.", "وافق أو ارفض، تكمل في الحالتين."), Modifier.fillMaxWidth(), fontSize = 13.5.sp, lineHeight = 21.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Dots(at: Int) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).semantics { contentDescription = l.t("Step $at of 3", "الخطوة ${l.num(at)} من ${l.num(3)}") }, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        for (i in 1..3) Box(Modifier.size(if (i == at) 24.dp else 8.dp, 8.dp).clip(CircleShape).background(if (i == at) cs.primary else cs.outlineVariant))
    }
}

/** How dates look in the lists and in chats, shown at once on the picture above. */
@Composable
private fun DateStep(onBack: () -> Unit, onDone: () -> Unit) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val s = LocalSettings.current; val today = LocalDate.now()
    androidx.activity.compose.BackHandler { onBack() }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val low = maxHeight < 480.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)).background(cs.primaryContainer).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(start = 8.dp, end = 24.dp, bottom = if (low) 14.dp else 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BackButton(onBack)
                    Box(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(16.dp)).background(cs.background).padding(horizontal = 14.dp, vertical = 5.dp)) { Text(l.dayLabel(today), fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center) }
                    if (!low) {
                        Box(Modifier.padding(start = 16.dp).clip(RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp)).background(cs.surfaceContainerLowest).padding(horizontal = 18.dp, vertical = 10.dp)) { Text(l.t("Dinner is ready", "ننتظرك على العشاء"), fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium) }
                        Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp)).background(cs.primary).padding(horizontal = 18.dp, vertical = 10.dp)) { Text(l.t("On my way", "أبشري، دقائق وأكون عندك"), fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = cs.onPrimary) }
                    }
                }
            }
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    FitText(l.t("How do you like dates?", "كيف تحب التاريخ؟"), fontSize = 36.sp, minSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Amiri, color = cs.primary)
                    Text(l.t("In the list and inside chats. You can change it later in Settings.", "يظهر هكذا في القائمة وداخل المحادثات. يمكنك تغييره لاحقًا من الإعدادات."), fontSize = 15.sp, lineHeight = 25.sp, color = cs.onSurfaceVariant)
                }
                Section(null) {
                    listOf(
                        l.t("Hijri with Gregorian", "الهجري مع الميلادي") to l.copy(both = true).day(today), l.t("Hijri only", "الهجري فقط") to l.hijriFull(today), l.t("Gregorian only", "الميلادي فقط") to l.gregFull(today),
                    ).forEachIndexed { i, (a, b) ->
                        val on = s.dates == i
                        DRow(null, a, b, leading = {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) cs.primary else Color.Transparent).then(if (on) Modifier else Modifier.border(2.dp, cs.onSurfaceVariant, CircleShape)), contentAlignment = Alignment.Center) { if (on) Icon(Ic.check, l.t("Chosen", "محدد"), Modifier.size(17.dp), tint = cs.onPrimary) }
                        }, onClick = { st.prefs.set { it.copy(dates = i) } })
                    }
                }
                Dots(2)
                BigButton(l.t("Next", "التالي"), Modifier.fillMaxWidth()) { onDone() }
            }
        }
    }
}

/** Automatic deletion is off, and only this choice (or the same one in Settings) turns it on. */
@Composable
private fun CleanStep(onBack: () -> Unit, onDone: () -> Unit) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme
    androidx.activity.compose.BackHandler { onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.offset(x = (-8).dp)) { BackButton(onBack) }
            Column(Modifier.padding(horizontal = 4.dp)) {
                FitText(l.t("Delete old ones for you?", "نحذف القديم بدلًا عنك؟"), fontSize = 36.sp, minSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Amiri, color = cs.primary)
                Text(l.t("Off now. Nothing is deleted unless you turn it on, and you can change it any time in Settings.", "مطفأ الآن، ولن يُحذف شيء إلا إذا شغّلته. تغيّره متى شئت من الإعدادات."), fontSize = 15.sp, lineHeight = 25.sp, color = cs.onSurfaceVariant)
            }
            Section(null) { AutoDelete(l.t("Codes", "رموز التحقق"), l.t("Ads", "الإعلانات")) }
            Note(Ic.info, l.t("Only messages that arrive from now on. The ones you have, and starred ones, are not touched.", "يشمل الرسائل الجديدة فقط. رسائلك الحالية والمميزة بنجمة لا تتأثر."))
            Dots(3)
            BigButton(l.t("Start", "ابدأ"), Modifier.fillMaxWidth()) { onDone() }
        }
    }
}

/** The two switches of automatic deletion, each with its time when it is on. */
@Composable
private fun AutoDelete(codes: String, ads: String) {
    val l = LocalLang.current; val t = tones(); val st = LocalStore.current; val s = LocalSettings.current
    val after = l.t("Some time after they arrive", "بعد مدة من وصولها")
    DSwitchRow(null, codes, after, s.codesAuto, leading = { IconTile(Ic.key, t.goldC, t.gold) }) { v -> st.prefs.set { it.copy(codesAuto = v) } }
    if (s.codesAuto) Seg(listOf(l.t("An hour", "ساعة"), l.t("24 hours", "٢٤ ساعة"), l.t("A week", "أسبوع")), when (s.codesHours) { 1 -> 0; 24 -> 1; else -> 2 }, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { i -> st.prefs.set { it.copy(codesHours = listOf(1, 24, 168)[i]) } }
    DSwitchRow(null, ads, after, s.adsAuto, leading = { IconTile(Ic.horn, t.roseC, t.rose) }) { v -> st.prefs.set { it.copy(adsAuto = v) } }
    if (s.adsAuto) Seg(listOf(l.t("A day", "يوم"), l.t("7 days", "٧ أيام"), l.t("30 days", "٣٠ يومًا")), when (s.adsDays) { 1 -> 0; 7 -> 1; else -> 2 }, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { i -> st.prefs.set { it.copy(adsDays = listOf(1, 7, 30)[i]) } }
}
