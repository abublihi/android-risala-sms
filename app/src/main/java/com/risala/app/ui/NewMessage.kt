package com.risala.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.risala.app.core.Lang
import com.risala.app.core.Norm
import com.risala.app.data.Sched
import com.risala.app.sms.Mms
import com.risala.app.sms.Sender
import kotlinx.coroutines.launch

/** Written like the calendar app's event editor: close, title and the main button on top, the name large, then cards. */
@Composable
fun NewPage(vm: AppVm, to: String, body: String) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme; val st = LocalStore.current; val s = LocalSettings.current; val ctx = LocalContext.current; val space = LocalSpace.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(to) }
    var number by rememberSaveable { mutableStateOf(to) }
    var text by rememberSaveable { mutableStateOf(body) }
    var pic by rememberSaveable { mutableStateOf<String?>(null) }
    var at by rememberSaveable { mutableStateOf(0L) }
    var all by remember { mutableStateOf(false) }; var time by remember { mutableStateOf(false) }
    val sims = remember { Sender.sims(ctx) }
    var sub by rememberSaveable { mutableStateOf(s.sub.takeIf { x -> sims.any { it.id == x } } ?: sims.firstOrNull()?.id ?: -1) }
    val people by st.contacts.all.collectAsState()
    val recent by remember { st.dao.recent(12) }.collectAsState(emptyList())
    val found = remember(name, people, number) { if (number.isNotEmpty() && (people[Norm.phoneKey(number)]?.name == name || number == name)) emptyList() else st.contacts.search(name, 6) }
    val typed = Norm.text(name).filter { it.isDigit() || it == '+' }
    val target = number.ifEmpty { if (typed.length >= 3 && name.none { it.isLetter() }) typed else "" }
    val ready = target.isNotEmpty() && (text.isNotBlank() || pic != null)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) { runCatching { ctx.contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }; pic = u.toString() } }
    fun choose(n: String, num: String) { name = n; number = num }
    fun send() {
        if (!ready) return
        val a = target; val t = text.trim(); val p = pic; val w = at; val sim = sub
        scope.launch {
            if (w > System.currentTimeMillis()) { Sender.schedule(st, Sched(address = a, body = t, at = w, sub = sim, media = p)); vm.toast = l.t("It will be sent ", "ستُرسل ") + l.dayLabel(Lang.at(w).toLocalDate()) + " " + l.time(w); vm.back() }
            else {
                val thread = if (p != null) Mms.send(st, a, t, Uri.parse(p), sim) else Sender.send(st, a, t, sim)
                vm.back(); vm.open(Page(Page.Kind.THREAD, thread, a), space.wide)
            }
        }
    }

    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = if (space.low) 4.dp else 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackButton({ vm.back() }, Ic.close, l.t("Close", "إغلاق"))
            Text(l.t("New message", "رسالة جديدة"), Modifier.weight(1f), fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(if (ready) cs.primary else cs.surfaceContainerHighest).clickable(enabled = ready, role = Role.Button) { send() }.padding(horizontal = 24.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text(if (at > 0) l.t("Schedule", "جدولة") else l.t("Send", "إرسال"), fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = if (ready) cs.onPrimary else cs.onSurfaceVariant, maxLines = 1)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp).navigationBarsPadding()) {
            if (sims.size > 1) SimRow(sims, sub) { sub = it; st.prefs.set { p -> p.copy(sub = it) } }
            Column(Modifier.padding(horizontal = 22.dp)) {
                Field(name, { name = it; number = "" }, l.t("Name or number", "اسم أو رقم"), Modifier.fillMaxWidth().padding(vertical = 4.dp), 32, single = true, style = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Bold))
                Box(Modifier.fillMaxWidth().height(2.dp).background(cs.primary))
            }
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (found.isNotEmpty()) DCard { found.forEachIndexed { i, p -> PersonRow(p.number, p.name, null, AnnotatedString("\u2066${p.number}\u2069"), first = i == 0, size = 44.dp) { choose(p.name, p.number) } } }
                else {
                    val top = recent.filter { canReply(it.address) && ", " !in it.address }.distinctBy { it.key }.take(4)
                    if (top.isNotEmpty() || people.isNotEmpty()) DCard {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
                            Label(l.t("Recent", "الأكثر مراسلة"))
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                top.forEach { c ->
                                    val on = Norm.phoneKey(number) == c.key; val n = nameOf(c.address); val first = shortName(n)
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { choose(n, c.address) }.semantics { selected = on }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                                            Box(Modifier.size(58.dp).then(if (on) Modifier.border(2.dp, cs.primary, CircleShape) else Modifier), contentAlignment = Alignment.Center) { Avatar(c.address, 48.dp) }
                                            if (on) Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) { Icon(Ic.check, null, Modifier.size(14.dp), tint = cs.onPrimary) }
                                        }
                                        Text(first, Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp), fontSize = 13.sp, lineHeight = 19.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (people.isNotEmpty()) Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { all = true }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(48.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) { Icon(Ic.users, null, Modifier.size(22.dp), tint = cs.onPrimaryContainer) } }
                                    Text(l.t("All", "الكل"), Modifier.padding(top = 4.dp), fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = cs.primary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                DCard {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Label(l.t("Message", "الرسالة"))
                        Field(text, { text = it }, l.t("Write your message", "اكتب رسالتك"), Modifier.fillMaxWidth().heightIn(min = if (space.low) 48.dp else 84.dp).padding(top = 6.dp), 16, max = 12)
                        val c = remember(text) { counter(l, text) }
                        if (c != null) Text(c, Modifier.align(Alignment.End), fontSize = 12.5.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant)
                    }
                }
                DCard {
                    DRow(Ic.clock, l.t("When", "وقت الإرسال"), if (at == 0L) l.t("Now", "الآن") else l.dayLabel(Lang.at(at).toLocalDate()) + " · " + l.time(at), neutralTile = true, onClick = { focus.clearFocus(); time = true }) { Icon(Ic.chevDown, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant) }
                    if (pic != null) DRow(null, l.t("Picture", "صورة"), leading = { Picture(pic!!, Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))) }) { SmallTile(Ic.close, l.t("Remove the picture", "إزالة الصورة")) { pic = null } }
                    else DRow(Ic.plus, l.t("Add a picture", "إضافة صورة"), titleColor = cs.primary, onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                }
            }
        }
    }
    if (time) WhenSheet(at, { time = false }) { at = it; time = false }
    if (all) PeopleSheet({ all = false }) { choose(it.name, it.number); all = false }
}

@Composable
fun Label(t: String) = Text(t, fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun PeopleSheet(onClose: () -> Unit, onPick: (com.risala.app.data.Person) -> Unit) {
    val l = LocalLang.current; val st = LocalStore.current; val people by st.contacts.all.collectAsState(); var q by remember { mutableStateOf("") }
    val list = remember(q, people) { if (q.isBlank()) people.values.toList() else st.contacts.search(q, 200) }
    PlainSheet(onClose) {
        FindBar(null, q, { q = it }, l.t("Search contacts", "ابحث في جهات الاتصال"), onClose)
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            items(list.size, { list[it].key }) { i -> val p = list[i]; PersonRow(p.number, p.name, null, AnnotatedString("\u2066${p.number}\u2069"), first = i == 0, size = 44.dp) { onPick(p) } }
        }
    }
}

/** A sheet whose content scrolls by itself. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlainSheet(onClose: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = cs.background, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), sheetMaxWidth = 560.dp, content = content)
}

/** The carrier's name, or the number of the slot when the carrier gives none. */
fun simName(l: Lang, s: com.risala.app.sms.Sim) = s.name.ifBlank { l.t("SIM ", "شريحة ") + l.num(s.slot) }

/** A SIM card with the number of its slot. */
@Composable
fun SimIcon(s: com.risala.app.sms.Sim, tint: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Icon(Ic.sim, null, Modifier.size(24.dp), tint = tint)
        // The number is part of the picture, so it does not grow with the font size.
        val px = with(androidx.compose.ui.platform.LocalDensity.current) { 11.dp.toSp() }
        Text(LocalLang.current.num(s.slot), Modifier.padding(top = 3.dp), fontSize = px, lineHeight = px * 1.2f, fontWeight = FontWeight.Bold, color = tint)
    }
}

/** Which SIM sends: at the top, so it is seen before writing. */
@Composable
private fun SimRow(sims: List<com.risala.app.sms.Sim>, chosen: Int, onPick: (Int) -> Unit) {
    val l = LocalLang.current; val cs = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.BoxWithConstraints { val tight = maxWidth < 340.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    Row(Modifier.fillMaxWidth().padding(start = if (tight) 16.dp else 22.dp, end = 16.dp, top = 6.dp, bottom = 4.dp).semantics { contentDescription = l.t("Send from", "أرسل من") }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!tight) Label(l.t("Send from", "أرسل من"))
        Row(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainerHighest).padding(4.dp)) {
            sims.forEach { s ->
                val on = s.id == chosen; val c = if (on) cs.onSurface else cs.onSurfaceVariant
                Row(
                    Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) cs.surfaceContainerLowest else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable(role = Role.RadioButton) { onPick(s.id) }.semantics { selected = on }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    SimIcon(s, if (on) cs.primary else c)
                    FitText(simName(l, s), Modifier.weight(1f, fill = false), fontSize = 14.sp, minSize = 8.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = c)
                }
            }
        }
    } }
}
