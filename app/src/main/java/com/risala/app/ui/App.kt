package com.risala.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.risala.app.data.CleanKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map

/** The shape of the space the app has now; it changes while the app runs (fold, unfold, rotate, split screen). */
data class Space(
    val wide: Boolean, val low: Boolean,
    /** Where a fold splits the screen into two halves, in pixels from the window's left or top edge. */
    val foldX: Pair<Int, Int>? = null, val foldY: Pair<Int, Int>? = null,
)
val LocalSpace = compositionLocalOf { Space(false, false) }

@Composable
private fun rememberFold(): FoldingFeature? {
    val a = LocalContext.current.activity() ?: return null
    val f by remember(a) { WindowInfoTracker.getOrCreate(a).windowLayoutInfo(a).map { i -> i.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull() } }.collectAsState(null)
    return f
}

@Composable
fun RisalaApp(vm: AppVm) {
    val s by vm.store.prefs.s.collectAsState()
    RisalaTheme(vm.store, s) {
        val cs = MaterialTheme.colorScheme
        Box(Modifier.fillMaxSize().background(cs.background)) {
            // Text with no colour of its own must follow the theme (without this it is black, also in dark mode).
            CompositionLocalProvider(LocalContentColor provides cs.onBackground) { when {
                !s.onboarded -> Onboarding(vm)
                s.appLock && !vm.appOpen -> LockedApp(vm)
                else -> Root(vm)
            } }
            Toast(vm)
        }
    }
}

@Composable
private fun Toast(vm: AppVm) {
    val cs = MaterialTheme.colorScheme
    LaunchedEffect(vm.toast) { if (vm.toast != null) { delay(3500); vm.toast = null } }
    Box(Modifier.fillMaxSize().padding(bottom = 104.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(vm.toast != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
            Box(Modifier.clip(RoundedCornerShape(24.dp)).background(cs.onSurface).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(vm.toast ?: "", fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = cs.background)
            }
        }
    }
}

private fun tabs(privateOn: Boolean) = if (privateOn) Tab.entries else Tab.entries.filter { it != Tab.PRIVATE }

@Composable
fun tabName(t: Tab): String { val l = LocalLang.current; return when (t) {
    Tab.CHATS -> l.t("Chats", "المحادثات"); Tab.SERVICES -> l.t("Services", "الخدمات"); Tab.CODES -> l.t("Codes", "الرموز"); Tab.ADS -> l.t("Ads", "الإعلانات"); Tab.PRIVATE -> l.t("Private", "الخاصة")
} }
private fun tabIcon(t: Tab): ImageVector = when (t) { Tab.CHATS -> Ic.chat; Tab.SERVICES -> Ic.services; Tab.CODES -> Ic.key; Tab.ADS -> Ic.horn; Tab.PRIVATE -> Ic.lock }

@Composable
private fun Root(vm: AppVm) {
    val cs = MaterialTheme.colorScheme
    val fold = rememberFold()
    val density = LocalDensity.current
    BackHandler(enabled = vm.stack.isNotEmpty() || vm.tab != Tab.CHATS) { if (vm.stack.isNotEmpty()) vm.back() else vm.pick(Tab.CHATS) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = fold != null && (fold.isSeparating || fold.state == FoldingFeature.State.HALF_OPENED)
        val foldX = if (split && fold!!.orientation == FoldingFeature.Orientation.VERTICAL) fold.bounds.left to fold.bounds.right else null
        val foldY = if (split && fold!!.orientation == FoldingFeature.Orientation.HORIZONTAL) fold.bounds.top to fold.bounds.bottom else null
        // Standing like a laptop, an open chat takes the whole width: messages above the fold, writing below it.
        val laptopChat = foldY != null && vm.stack.lastOrNull()?.kind.let { it == Page.Kind.THREAD || it == Page.Kind.PRIVATE_THREAD }
        val wide = !laptopChat && (maxWidth >= 600.dp || (foldX != null && maxWidth >= 480.dp))
        val space = Space(wide, maxHeight < 480.dp, foldX, foldY)
        val holder = rememberSaveableStateHolder()
        // A page keeps all it holds (text not sent yet, a search, its place in a list) when the phone is opened or
        // folded and the page moves between the one-column and the two-column layout.
        val moving = remember { HashMap<String, @Composable (Page) -> Unit>() }
        val page: @Composable (Page) -> Unit = { p ->
            val key = p.toString()
            moving.getOrPut(key) { androidx.compose.runtime.movableContentOf { q: Page -> holder.SaveableStateProvider(key) { PageView(vm, q) } } }(p)
        }
        val tabs = remember { Tab.entries.associateWith { t -> androidx.compose.runtime.movableContentOf { holder.SaveableStateProvider("tab$t") { TabView(vm, t) } } } }
        val tabView: @Composable (Tab) -> Unit = { t -> tabs.getValue(t)() }
        LaunchedEffect(vm.stack.size) { val open = vm.stack.map { it.toString() }.toSet(); if (moving.size > 12) moving.keys.retainAll(open) }
        val full = maxWidth; val fullPx = constraints.maxWidth
        CompositionLocalProvider(LocalSpace provides space) {
            if (!wide) {
                val top = vm.stack.lastOrNull()
                AnimatedContent(
                    top, label = "page",
                    transitionSpec = {
                        if (targetState != null && initialState == null) (fadeIn(tween(220)) + scaleIn(tween(260, easing = FastOutSlowInEasing), 0.94f)) togetherWith fadeOut(tween(120))
                        else fadeIn(tween(200)) togetherWith fadeOut(tween(140))
                    },
                ) { p ->
                    Box(Modifier.fillMaxSize().background(cs.background).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                        if (p != null) page(p)
                        else Tabs(vm, tabView)
                    }
                }
            } else Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                Rail(vm)
                // The list ends exactly at the fold, whichever side it is on.
                val listWidth: Dp = if (foldX != null) with(density) { (if (rtl) fullPx - foldX.second else foldX.first).toDp() - RAIL } else (full * 0.4f).coerceIn(272.dp, 420.dp)
                val gap: Dp = if (foldX != null) with(density) { (foldX.second - foldX.first).toDp() } else 0.dp
                val list = vm.stack.lastOrNull { it.kind.list }
                val side = vm.stack.lastOrNull()?.takeIf { !it.kind.list } ?: vm.stack.lastOrNull { !it.kind.list }?.takeIf { p -> vm.stack.indexOf(p) > vm.stack.indexOfLast { it.kind.list } }
                Box(Modifier.width(listWidth.coerceAtLeast(200.dp)).fillMaxHeight()) {
                    CompositionLocalProvider(LocalBarInset provides WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp) {
                        if (list != null) page(list) else tabView(vm.tab)
                    }
                }
                Box(Modifier.width(gap.coerceAtLeast(1.dp)).fillMaxHeight().background(if (gap > 1.dp) cs.background else cs.outlineVariant))
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    AnimatedContent(side, label = "side", transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }) { p ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            if (p == null) SidePlaceholder(vm.tab)
                            else Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) { page(p) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidePlaceholder(t: Tab) {
    val l = LocalLang.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Empty(tabIcon(t), l.t("Choose a message to read it here", "اختر رسالة لقراءتها هنا")) }
}

@Composable
private fun Tabs(vm: AppVm, tabView: @Composable (Tab) -> Unit) {
    val cs = MaterialTheme.colorScheme; val low = LocalSpace.current.low
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barHeight = 64.dp
    val inset = barHeight + 24.dp + nav.coerceAtLeast(8.dp)
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBarInset provides inset) {
            AnimatedContent(vm.tab, label = "tab", transitionSpec = { (fadeIn(tween(210, delayMillis = 60)) + slideInVertically(tween(210, delayMillis = 60)) { 24 }) togetherWith fadeOut(tween(90)) }) { t ->
                tabView(t)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(inset + 8.dp).background(Brush.verticalGradient(0f to cs.background.copy(alpha = 0f), 0.45f to cs.background.copy(alpha = 0.85f), 1f to cs.background)))
        Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp).padding(bottom = nav.coerceAtLeast(8.dp) + if (low) 2.dp else 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillNav(vm.tab, tabs(LocalSettings.current.privateOn), Modifier.weight(1f), vm::pick)
            AddButton(barHeight) { vm.open(Page(Page.Kind.NEW)) }
        }
    }
}

@Composable
private fun AddButton(size: Dp, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme; val l = LocalLang.current
    Box(Modifier.size(size).shadow(10.dp, CircleShape, ambientColor = Color(0x2917201C), spotColor = Color(0x2917201C)).clip(CircleShape).background(cs.primary).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = l.t("New message", "رسالة جديدة") }, contentAlignment = Alignment.Center) {
        Icon(Ic.newMsg, null, Modifier.size(size * 0.46f), tint = cs.onPrimary)
    }
}

/** The floating bar of the calendar app: the chosen tab shows its name in a mint capsule. */
@Composable
private fun PillNav(current: Tab, items: List<Tab>, modifier: Modifier, onPick: (Tab) -> Unit) = BoxWithConstraints(modifier) {
    val cs = MaterialTheme.colorScheme
    // The other icons keep their size and their touch room; the name takes what is left, and goes when that is too little.
    val room = maxWidth - 16.dp - 40.dp * (items.size - 1)
    Row(
        Modifier.fillMaxWidth().height(64.dp).shadow(10.dp, RoundedCornerShape(32.dp), ambientColor = Color(0x2917201C), spotColor = Color(0x2917201C)).clip(RoundedCornerShape(32.dp))
            .background(if (tones().dark) cs.surfaceVariant else cs.surfaceContainerLowest).border(1.dp, cs.outlineVariant, RoundedCornerShape(32.dp)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEach { t ->
            val sel = t == current; val name = tabName(t)
            val tint by animateColorAsState(if (sel) cs.onPrimaryContainer else cs.onSurfaceVariant, tween(250), label = "tint")
            val bg by animateColorAsState(if (sel) cs.primaryContainer else cs.primaryContainer.copy(alpha = 0f), tween(250), label = "bg")
            Row(
                Modifier.then(if (sel) Modifier.widthIn(max = room.coerceIn(44.dp, 170.dp)) else Modifier.weight(1f)).height(48.dp).clip(RoundedCornerShape(24.dp)).background(bg).clickable { onPick(t) }
                    .semantics(mergeDescendants = true) { contentDescription = name; role = Role.Tab; selected = sel }.padding(horizontal = if (sel) (if (items.size > 4 || room < 120.dp) 10.dp else 15.dp) else 0.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                CompositionLocalProvider(LocalContentColor provides tint) {
                    TabIcon(t)
                    if (sel && room > 96.dp) FitText(name, fontSize = 14.sp, minSize = 9.sp, fontWeight = FontWeight.SemiBold, color = tint)
                }
            }
        }
    }
}

/** The tab's icon, with a dot when something unread waits there. */
@Composable
private fun TabIcon(t: Tab) {
    val st = LocalStore.current
    val n by remember(t) { when (t) { Tab.CHATS -> st.dao.unreadConvs(0); Tab.SERVICES -> st.dao.unreadConvs(1); Tab.CODES -> st.dao.unreadIn(2); Tab.PRIVATE -> st.dao.vaultUnread(); Tab.ADS -> kotlinx.coroutines.flow.flowOf(0) } }.collectAsState(0)
    Box {
        Icon(tabIcon(t), null, Modifier.size(24.dp))
        if (n > 0) Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

private val RAIL = 84.dp

/** On wide screens the tabs stand at the side. */
@Composable
private fun Rail(vm: AppVm) {
    val cs = MaterialTheme.colorScheme; val low = LocalSpace.current.low
    Column(
        Modifier.width(RAIL).fillMaxHeight().background(cs.surfaceVariant.copy(alpha = 0.6f)).verticalScroll(rememberScrollState()).padding(vertical = if (low) 8.dp else 16.dp)
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 4.dp else 10.dp),
    ) {
        AddButton(if (low) 48.dp else 56.dp) { vm.open(Page(Page.Kind.NEW), true) }
        Box(Modifier.height(if (low) 0.dp else 6.dp))
        tabs(LocalSettings.current.privateOn).forEach { t ->
            val sel = t == vm.tab; val name = tabName(t)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(18.dp)).clickable { vm.pick(t) }.semantics(mergeDescendants = true) { contentDescription = name; role = Role.Tab; selected = sel }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.width(56.dp).heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp)).background(if (sel) cs.primaryContainer else Color.Transparent), contentAlignment = Alignment.Center) {
                    CompositionLocalProvider(LocalContentColor provides if (sel) cs.onPrimaryContainer else cs.onSurfaceVariant) { TabIcon(t) }
                }
                if (!low || sel) FitText(name, fontSize = 12.sp, minSize = 8.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, color = if (sel) cs.onSurface else cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TabView(vm: AppVm, t: Tab) = when (t) {
    Tab.CHATS -> ChatsTab(vm); Tab.SERVICES -> ServicesTab(vm); Tab.CODES -> CodesTab(vm); Tab.ADS -> AdsTab(vm); Tab.PRIVATE -> PrivateTab(vm)
}

@Composable
private fun PageView(vm: AppVm, p: Page) = when (p.kind) {
    Page.Kind.THREAD -> ThreadPage(vm, p.id, p.a, p.b.toLongOrNull() ?: 0L)
    Page.Kind.NEW -> NewPage(vm, p.a, p.b)
    Page.Kind.SEARCH -> SearchPage(vm, p.a)
    Page.Kind.CLEAN -> CleanPage(vm)
    Page.Kind.CLEAN_LIST -> CleanListPage(vm, CleanKind.valueOf(p.a))
    Page.Kind.SETTINGS -> SettingsPage(vm)
    Page.Kind.GUIDE -> GuidePage(vm)
    Page.Kind.GUIDE_PRIVATE -> GuidePrivatePage(vm)
    Page.Kind.PRIVACY -> PrivacyPage(vm)
    Page.Kind.BLOCKED -> BlockedPage(vm)
    Page.Kind.PRIVATE_THREAD -> PrivateThreadPage(vm, p.a)
}
