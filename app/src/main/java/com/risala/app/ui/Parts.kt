package com.risala.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.risala.app.core.Norm

/** The page header: big title with a small line under it, an optional back arrow, and square buttons at the end. */
@Composable
fun TopBar(title: String, sub: String? = null, onBack: (() -> Unit)? = null, compact: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 8.dp else 16.dp, end = 16.dp, top = if (compact) 6.dp else 12.dp, bottom = if (compact) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onBack != null) BackButton(onBack)
        Column(Modifier.weight(1f)) {
            FitText(title, Modifier.semantics { heading() }, fontSize = if (compact) 24.sp else 30.sp, minSize = 18.sp, fontWeight = FontWeight.Bold, color = cs.primary, fontFamily = Amiri)
            // Two dates that do not fit beside each other go one under the other.
            if (sub != null && !compact) FitText(sub, fontSize = 13.sp, minSize = 11.5.sp, color = cs.onSurfaceVariant, then = listOf(FitStep(sub.replace(" · ", "\n"), 2, 10.sp), FitStep(sub, 3, 9.sp)))
        }
        actions()
    }
}

@Composable
fun BackButton(onBack: () -> Unit, icon: ImageVector = Ic.back, label: String? = null) {
    val l = LocalLang.current
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = label ?: l.t("Back", "رجوع") }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun IconTileButton(icon: ImageVector, label: String, outlined: Boolean = false, on: Boolean = false, onClick: () -> Unit) = BarTile(label, outlined, on, onClick) { Icon(icon, null, Modifier.size(22.dp)) }

/** The top of a tab in one line: the title with a small line under it, and the buttons beside them. */
@Composable
fun LineBar(title: String, sub: String?, low: Boolean, actions: @Composable RowScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = if (low) 4.dp else 8.dp, bottom = if (low) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            FitText(title, Modifier.semantics { heading() }, fontSize = 24.sp, minSize = 13.sp, fontWeight = FontWeight.Bold, color = cs.primary, fontFamily = Amiri)
            // Two dates that do not fit beside each other go one under the other.
            if (sub != null && !low) FitText(sub, fontSize = 12.5.sp, minSize = 10.5.sp, color = cs.onSurfaceVariant, then = listOf(FitStep(sub.replace(" · ", "\n"), 2, 10.sp), FitStep(sub, 3, 8.sp)))
        }
        actions()
    }
}

@Composable
fun Pills(items: List<String>, chosen: Int, modifier: Modifier = Modifier, big: Boolean = false, onPick: (Int) -> Unit) {
    val r = RoundedCornerShape(if (big) 24.dp else 18.dp)
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(if (big) 8.dp else 6.dp)) {
        items.forEachIndexed { i, x ->
            val on = i == chosen
            Box(
                Modifier.heightIn(min = if (big) 48.dp else 36.dp).clip(r).background(if (on) cs.primaryContainer else Color.Transparent)
                    .border(1.dp, if (on) cs.primaryContainer else cs.outlineVariant, r).clickable(role = Role.Tab) { onPick(i) }
                    .semantics { selected = on }.padding(horizontal = if (big) 18.dp else 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) { Text(x, fontSize = if (big) 15.sp else 13.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) cs.onPrimaryContainer else cs.onSurfaceVariant, maxLines = 1) }
        }
    }
}

private val FACES = listOf(Color(0xFF8E5BD0), Color(0xFFA85312), Color(0xFF0B7380), Color(0xFF2F66C0), Color(0xFFB0325F), Color(0xFF2B7D4B))

/** The contact's own picture; the first letter of the name without one; a plain figure for a number nobody saved. */
@Composable
fun Avatar(address: String, size: Dp = 52.dp) {
    val st = LocalStore.current; val cs = MaterialTheme.colorScheme
    val people by st.contacts.all.collectAsState()
    val p = people[Norm.phoneKey(address)]
    val url = p?.photo?.takeIf { LocalSettings.current.photos }
    val bmp by produceState(url?.let { st.contacts.cached(it) }, url) { value = url?.let { st.contacts.picture(it) } }
    val b = bmp
    val named = p != null || address.any { it.isLetter() }
    val letter = (p?.name ?: address).trim().firstOrNull { it.isLetter() }
    Box(Modifier.size(size).clip(CircleShape).background(if (named && letter != null) FACES[Math.floorMod((p?.name ?: address).hashCode(), FACES.size)] else cs.surfaceVariant), contentAlignment = Alignment.Center) {
        if (b != null && url != null) Image(b.asImageBitmap(), null, Modifier.size(size), contentScale = ContentScale.Crop)
        else if (named && letter != null) Text(letter.uppercase(), fontSize = (size.value * 0.42f).let { (it / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp }, fontWeight = FontWeight.SemiBold, color = Color.White, lineHeight = (size.value * 0.6f / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp)
        else Icon(Ic.user, null, Modifier.size(size * 0.5f), tint = cs.onSurfaceVariant)
    }
}

/** A name for an address: the contact's, or the address itself, kept left to right. */
/** «أبو سعد» for «أبو سعد السباك», «نورة» for «نورة العتيبي»: a first word that means nothing alone keeps the next one. */
fun shortName(n: String): String {
    val w = n.trim().split(' ').filter { it.isNotEmpty() }
    return if (w.size > 1 && Norm.text(w[0]) in PREFIX) w[0] + " " + w[1] else w.firstOrNull() ?: n
}
private val PREFIX = listOf("أبو", "أبا", "أم", "عبد", "بن", "ابن", "بنت", "آل", "abu", "um", "umm", "abd", "al", "bin", "ibn", "dr", "dr.", "د", "د.", "م", "م.", "mr", "mrs").map { Norm.text(it) }.toSet()

@Composable
fun nameOf(address: String): String {
    val people by LocalStore.current.contacts.all.collectAsState()
    val sep = if (LocalLang.current.arabic) "، " else ", "
    return address.split(", ").joinToString(sep) { a -> people[Norm.phoneKey(a)]?.name ?: if (a.any { it.isLetter() }) a else "\u2066$a\u2069" }
}

@Composable
fun Badge(text: String) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.heightIn(min = 22.dp).widthIn(min = 22.dp).clip(RoundedCornerShape(11.dp)).background(cs.primary).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = cs.onPrimary, maxLines = 1)
    }
}

@Composable
fun Tag(text: String, bg: Color, fg: Color) {
    Box(Modifier.heightIn(min = 22.dp).clip(RoundedCornerShape(11.dp)).background(bg).padding(horizontal = 9.dp, vertical = 1.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}

/** One person or conversation in a list. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PersonRow(
    address: String, title: String, time: String?, text: AnnotatedString, bold: Boolean = false, first: Boolean = false, size: Dp = 52.dp, chosen: Boolean = false,
    lead: (@Composable () -> Unit)? = null, quiet: Boolean = false, end: (@Composable () -> Unit)? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().then(if (chosen) Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(20.dp)).background(cs.surfaceVariant) else Modifier)) {
        val px = if (chosen) 10.dp else 16.dp
        if (!first && !chosen) Box(Modifier.align(Alignment.TopStart).padding(start = px + size + 14.dp, end = px).fillMaxWidth().height(1.dp).background(cs.outlineVariant))
        Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = onLong, onClick = onClick).padding(horizontal = px, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (lead != null) lead() else Avatar(address, size)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, Modifier.weight(1f), fontSize = 16.5.sp, lineHeight = 23.sp, fontWeight = if (bold) FontWeight.Bold else if (quiet) FontWeight.Medium else FontWeight.SemiBold, color = if (quiet) cs.onSurfaceVariant else cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (time != null && '\n' !in time) Text(time, fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, color = if (bold) cs.primary else cs.onSurfaceVariant, maxLines = 1)
                }
                Row(Modifier.heightIn(min = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 21.sp, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal, color = if (bold) cs.onSurface else cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    end?.invoke()
                }
            }
            if (time != null && '\n' in time) TwoDates(time, bold)
        }
    }
}

/** The Hijri date above the Gregorian one, at the end of a row. */
@Composable
fun TwoDates(s: String, bold: Boolean) {
    val cs = MaterialTheme.colorScheme
    Text(s, fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, color = if (bold) cs.primary else cs.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 2)
}

/** Marks the searched words. */
@Composable
fun marked(s: String, q: String, bg: Color = tones().goldC, fg: Color = MaterialTheme.colorScheme.onSurface): AnnotatedString = AnnotatedString.Builder(s).apply {
    if (q.isNotBlank()) Norm.marks(s, q).forEach { addStyle(SpanStyle(background = bg, color = fg, fontWeight = FontWeight.SemiBold), it.first, it.last + 1) }
}.toAnnotatedString()

/** Long texts are shown from a little before the first match. */
fun around(s: String, q: String): String {
    val one = s.replace('\n', ' ')
    val at = Norm.marks(one, q).firstOrNull()?.first ?: return one
    if (at < 28) return one
    val from = one.lastIndexOf(' ', at - 16).coerceAtLeast(0)
    return "…" + one.substring(from).trimStart()
}

/** A row that draws its own piece of a card, so a long list can be one card without being built at once. */
fun Modifier.cardPiece(first: Boolean, last: Boolean, fill: Color, line: Color): Modifier = this.drawBehind {
    val r = 26.dp.toPx(); val w = 1.dp.toPx()
    val top = if (first) 0f else -r * 2; val bottom = if (last) size.height else size.height + r * 2
    clipRect {
        drawRoundRect(fill, Offset(0f, top), Size(size.width, bottom - top), CornerRadius(r))
        drawRoundRect(line, Offset(w / 2, top + w / 2), Size(size.width - w, bottom - top - w), CornerRadius(r), style = Stroke(w))
        if (!first) drawLine(line, Offset(16.dp.toPx(), 0f), Offset(size.width - 16.dp.toPx(), 0f), w)
    }
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, bg: Color = MaterialTheme.colorScheme.primary, fg: Color = MaterialTheme.colorScheme.onPrimary, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val a = if (enabled) 1f else 0.45f
    Row(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(bg.copy(alpha = bg.alpha * a)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(21.dp), tint = fg)
        FitText(text, fontSize = 16.sp, minSize = 11.sp, fontWeight = FontWeight.Bold, color = fg, textAlign = androidx.compose.ui.text.style.TextAlign.Center, then = listOf(FitStep(text, 2, 9.sp)))
    }
}

/** A quiet line of explanation in a grey box. */
@Composable
fun Note(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cs.surfaceVariant).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.padding(top = 1.dp).size(20.dp), tint = cs.onSurfaceVariant)
        Text(text, fontSize = 13.5.sp, lineHeight = 21.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
fun Empty(icon: ImageVector, title: String, text: String? = null, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(36.dp), tint = cs.onPrimaryContainer) }
        Spacer(Modifier.height(16.dp))
        Text(title, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (text != null) Text(text, Modifier.padding(top = 4.dp), fontSize = 14.sp, lineHeight = 22.sp, color = cs.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Grey shapes where a row is still loading. */
@Composable
fun GhostRow(avatar: Dp = 26.dp) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(avatar).clip(RoundedCornerShape(9.dp)).background(cs.surfaceContainerHighest))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(110.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(cs.surfaceContainerHighest))
            Box(Modifier.width(170.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(cs.surfaceVariant))
        }
    }
}
