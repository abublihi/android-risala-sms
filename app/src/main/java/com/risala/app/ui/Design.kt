package com.risala.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Building blocks shared by the screens, the same ones as the calendar app Ahilla: line icons, cards with
 * thin borders, rows with an icon tile, section labels, the pill segmented control and chips.
 */

private fun line(name: String, d: String, mirror: Boolean = false, filled: Boolean = false): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).addPath(
        pathData = addPathNodes(d),
        fill = if (filled) SolidColor(Color.Black) else null,
        stroke = if (filled) null else SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

/** Line icons drawn like the design canvas (24 grid, 1.8 stroke). Arrows follow the layout direction. */
object Ic {
    val cal = line("cal", "M7 3v3M17 3v3M4 8.5h16M5 5h14a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z")
    val agenda = line("agenda", "M9 6h11M9 12h11M9 18h11M4.2 6h.01M4.2 12h.01M4.2 18h.01")
    val star = line("star", "M12 3l2.6 5.6 6.1.7-4.5 4.2 1.2 6L12 16.6 6.6 19.5l1.2-6L3.3 9.3l6.1-.7z")
    val starFilled = line("starF", "M12 3l2.6 5.6 6.1.7-4.5 4.2 1.2 6L12 16.6 6.6 19.5l1.2-6L3.3 9.3l6.1-.7z", filled = true)
    val gear = line("gear", "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z")
    val plus = line("plus", "M12 5v14M5 12h14")
    /** Points to the end of the line: right in English, left in Arabic. */
    val chevForward = line("chevF", "M9 5l7 7-7 7", mirror = true)
    val chevBack = line("chevB", "M15 5l-7 7 7 7", mirror = true)
    val chevDown = line("chevD", "M6 9l6 6 6-6")
    val back = line("back", "M19 12H5M11 6l-6 6 6 6", mirror = true)
    val close = line("close", "M6 6l12 12M18 6L6 18")
    val bell = line("bell", "M6 16v-5a6 6 0 1 1 12 0v5l1.5 2h-15zM10 20.5a2 2 0 0 0 4 0")
    val repeat = line("repeat", "M17 2l3 3-3 3M4 11V9a4 4 0 0 1 4-4h12M7 22l-3-3 3-3M20 13v2a4 4 0 0 1-4 4H4")
    val pin = line("pin", "M12 21s7-6.2 7-11.5A7 7 0 0 0 5 9.5C5 14.8 12 21 12 21zM12 12a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z")
    val note = line("note", "M5 4h14v16H5zM8 9h8M8 13h8M8 17h5")
    val clock = line("clock", "M12 7v5l3 2M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z")
    val edit = line("edit", "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4")
    val trash = line("trash", "M5 7h14M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3")
    val share = line("share", "M18 8a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM6 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM18 22a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM8.6 13.5l6.8 4M15.4 6.5l-6.8 4")
    val moon = line("moon", "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z")
    val globe = line("globe", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18")
    val flag = line("flag", "M5 21V4M5 4h11l-2 4 2 4H5")
    val school = line("school", "M3 9l9-5 9 5-9 5zM7 11.5V16c0 1.5 2.2 3 5 3s5-1.5 5-3v-4.5")
    val cloud = line("cloud", "M7 18a4 4 0 0 1-.5-8A6 6 0 0 1 18 9.5 4.3 4.3 0 0 1 17.5 18z")
    val theme = line("theme", "M12 3a9 9 0 1 0 0 18zM12 3v18")
    val check = line("check", "M5 12.5l5 5 9-10")
    val sun = line("sun", "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    val type = line("type", "M4 19L9 5l5 14M6 14h6M16 19l3-8 3 8M17 17h4")
    val week = line("week", "M4 6h16M4 12h16M4 18h16M8 3v6M16 9v6")
    val loc = line("loc", "M12 3v3M12 18v3M3 12h3M18 12h3M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z")
    val sparkle = line("sparkle", "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z")
    val info = line("info", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v5M12 8h.01")
    val swap = line("swap", "M17 2l3 3-3 3M4 11V9a4 4 0 0 1 4-4h12M7 22l-3-3 3-3M20 13v2a4 4 0 0 1-4 4H4")
    val layers = line("layers", "M12 3l9 5-9 5-9-5zM3 13l9 5 9-5")
    val up = line("up", "M12 19V5M6 11l6-6 6 6")
    /** The paper plane; its tip points where the writing goes: left in Arabic, right in English. */
    val send = line("send", "M3.4 20.4l17.45-7.48a1 1 0 0 0 0-1.84L3.4 3.6a1 1 0 0 0-1.39 1.11L4 10.5l9 1.5-9 1.5-1.99 5.79a1 1 0 0 0 1.39 1.11z", mirror = true, filled = true)
    val down = line("down", "M12 5v14M6 13l6 6 6-6")
    val timeline = line("timeline", "M8 4v16M8 7h9a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1H8M8 14h6a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1H8", mirror = true)
    val chat = line("chat", "M6 5h12a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3h-6l-5 4v-4H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z")
    val newMsg = line("newMsg", "M6 4.5h12a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3h-6l-5 4v-4H6a3 3 0 0 1-3-3v-7a3 3 0 0 1 3-3zM12 8v6M9 11h6")
    val services = line("services", "M5 20V5h9v15M14 10h5v10M3 20h18M8 9h3M8 13h3")
    val key = line("key", "M8 20a4.5 4.5 0 1 0 0-9 4.5 4.5 0 0 0 0 9zM11.2 12.3L20 3.5M16 7.5l3 3")
    val shield = line("shield", "M12 3l7 3v5c0 4.6-3 8-7 10-4-2-7-5.4-7-10V6zM9 12l2.2 2.2L15 10.3")
    val search = line("search", "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM20 20l-4-4")
    val more = ImageVector.Builder("more", 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes("M12 3.9a1.6 1.6 0 1 0 0 3.2 1.6 1.6 0 0 0 0-3.2zM12 10.4a1.6 1.6 0 1 0 0 3.2 1.6 1.6 0 0 0 0-3.2zM12 16.9a1.6 1.6 0 1 0 0 3.2 1.6 1.6 0 0 0 0-3.2z"), fill = SolidColor(Color.Black)).build()
    val phone = line("phone", "M6 4h3l1.5 4.5L8.5 10a12 12 0 0 0 5.5 5.5l1.5-2L20 15v3a2 2 0 0 1-2 2A14 14 0 0 1 4 6a2 2 0 0 1 2-2z")
    val finger = line("finger", "M5.5 16c1-1.5 1.2-2.7 1.2-4.5a5.3 5.3 0 0 1 9.6-3M18 11.5c0 3-.3 5.5-1.3 8M9.5 19.5c1.4-2.2 2-4.8 2-8a.9.9 0 0 1 1.8 0c0 3.5-.4 6.2-1.5 9M4 9.5A8.6 8.6 0 0 1 17.5 5M20 9c.4 1.2.5 2.4.4 4")
    val copy = line("copy", "M9 9h10v11H9zM5 15V4h10")
    val noNet = line("noNet", "M4 4l16 16M8.5 15.5a5 5 0 0 1 5.5-1M5 12a10 10 0 0 1 4-2.3M13.5 9.2A10 10 0 0 1 19 12M12 19h.01")
    val user = line("user", "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM5 20c.6-3.5 3.5-5 7-5s6.4 1.5 7 5")
    val users = line("users", "M9 12a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM3 19c.5-3 2.9-4.5 6-4.5s5.5 1.5 6 4.5M16 5.500a3.5 3.5 0 0 1 0 6.5M17.5 14.8c2 .6 3.2 2 3.5 4.2")
    val box = line("box", "M4 8l8-4 8 4v8l-8 4-8-4zM4 8l8 4 8-4M12 12v8")
    val bolt = line("bolt", "M13 3L6 13h5l-1 8 8-11h-5z")
    val bank = line("bank", "M4 10l8-5 8 5zM6 10v7M10 10v7M14 10v7M18 10v7M4 20h16")
    val tag = line("tag", "M4 4h8l8 8-8 8-8-8zM8 8h.01")
    val warn = line("warn", "M12 4l9 16H3zM12 10v4M12 17h.01")
    val tower = line("tower", "M12 10v11M8 21h8M8.5 13a5 5 0 0 1 0-7M15.5 6a5 5 0 0 1 0 7M5.5 15.5a9 9 0 0 1 0-12M18.5 3.5a9 9 0 0 1 0 12")
    val eyeOff = line("eyeOff", "M4 4l16 16M9.9 5.8A9 9 0 0 1 12 5.5c5 0 8 4.5 9 6.5a14 14 0 0 1-2.7 3.5M6 7.5A14 14 0 0 0 3 12c1 2 4 6.5 9 6.5a9 9 0 0 0 4-1")
    val eye = line("eye", "M12 5.5c-5 0-8 4.5-9 6.5 1 2 4 6.5 9 6.5s8-4.5 9-6.5c-1-2-4-6.5-9-6.5zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z")
    val block = line("block", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM5.7 5.7l12.6 12.6")
    val shot = line("shot", "M7 3h10v18H7zM11 18h2")
    val inbox = line("inbox", "M4 13l2.5-7.5A2 2 0 0 1 8.4 4h7.2a2 2 0 0 1 1.9 1.5L20 13v5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2zM4 13h4.5l1.5 3h4l1.500-3H20")
    val company = line("company", "M4 20V6a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v14M14 10h4a2 2 0 0 1 2 2v8M3 20h18M7.5 8h3M7.5 12h3M7.5 16h3")
    val gov = line("gov", "M4 20h16M5 9h14L12 4zM7 9v8M12 9v8M17 9v8")
    val tune = line("tune", "M4 7h16M7 12h10M10 17h4")
    val broom = line("broom", "M19.5 4.5L13 11M9.5 9.500l5 5M9.5 9.5C7 10.5 5 12.5 3.5 16l4.5 4.5c3.5-1.5 5.5-3.5 6.5-6M6.5 14.5l3 3")
    val horn = line("horn", "M4 10v4h3l9 4.5v-13L7 10zM19 9.5a4 4 0 0 1 0 5M8 14l1.2 5h2.3L10.5 15.2")
    val image = line("image", "M4 5h16v14H4zM8.5 10.5a1.3 1.3 0 1 0 0-2.6 1.3 1.3 0 0 0 0 2.6zM4 17l5-4 3 2.5 4-4 4 3.5")
    val link = line("link", "M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1-1")
    val lock = line("lock", "M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3")
    val sim = line("sim", "M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z")
    val file = line("file", "M6 3h8l4 4v14H6zM14 3v4h4")
}

/** The colours with one meaning each (DESIGN.md): seasons, stars, occasions, weekend. */
class Tones(
    val sea: Color, val seaC: Color,
    val st: Color, val stC: Color,
    val gold: Color, val goldC: Color,
    val wk: Color, val wkC: Color,
    val teal: Color, val tealC: Color,
    val rose: Color, val roseC: Color,
    val dark: Boolean,
)

internal val LIGHT_TONES = Tones(
    sea = Color(0xFF9A5300), seaC = Color(0xFFFBE9CF),
    st = Color(0xFF255F9E), stC = Color(0xFFDDEAF7),
    gold = Color(0xFF8F6410), goldC = Color(0xFFF6E8C7),
    wk = Color(0xFFB3261E), wkC = Color(0xFFFBE4E1),
    teal = Color(0xFF0A6B78), tealC = Color(0xFFD2EEF1),
    rose = Color(0xFFA3285A), roseC = Color(0xFFFBE0EA),
    dark = false,
)
internal val DARK_TONES = Tones(
    sea = Color(0xFFF2B661), seaC = Color(0xFF3A2A12),
    st = Color(0xFF8DBBEA), stC = Color(0xFF17304A),
    gold = Color(0xFFE9B65A), goldC = Color(0xFF3A2E12),
    wk = Color(0xFFF28B82), wkC = Color(0xFF4A2320),
    teal = Color(0xFF7FD6E1), tealC = Color(0xFF0F3E45),
    rose = Color(0xFFF2A7C3), roseC = Color(0xFF4A1F30),
    dark = true,
)

@Composable
fun tones(): Tones = if (MaterialTheme.colorScheme.background.luminance() < 0.4f) DARK_TONES else LIGHT_TONES

/** White card with a thin border and 26 dp corners; [DRow]s inside draw the lines between them. */
@Composable
fun DCard(modifier: Modifier = Modifier, color: Color? = null, radius: Dp = 26.dp, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color ?: cs.surfaceContainerLowest)
            .then(if (color == null) Modifier.border(1.dp, cs.outlineVariant, shape) else Modifier),
        content = content,
    )
}

@Composable
fun DDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

/** Rounded square holding a line icon; mint by default, grey for neutral rows. */
@Composable
fun IconTile(icon: ImageVector, bg: Color? = null, fg: Color? = null, size: Dp = 40.dp, iconSize: Dp = size / 2) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).clip(RoundedCornerShape(if (size > 48.dp) 17.dp else 14.dp)).background(bg ?: cs.primaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = fg ?: cs.onPrimaryContainer, modifier = Modifier.size(iconSize)) }
}

/** Section label above a card: small, bold, accent colour. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * The settings-style row: icon tile, title with an optional subtitle, then a value with a chevron,
 * or any trailing control.
 */
@Composable
fun DRow(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    neutralTile: Boolean = false,
    titleColor: Color? = null,
    leading: (@Composable () -> Unit)? = null,
    // Set for a switch row: the row is then one toggle for a screen reader. Before [trailing], which callers pass as a trailing lambda.
    toggled: Boolean? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    // Title and end (value, chevron or control) side by side when they fit. A short end keeps its place and
    // the title wraps between words; a wide end (a long value, colour dots) goes under the title. The title
    // is never squeezed to a letter per line, and a long value is not cut short.
    androidx.compose.ui.layout.Layout(
        content = {
            Box {
                when {
                    leading != null -> leading()
                    icon != null -> if (neutralTile) IconTile(icon, cs.surfaceVariant, cs.onSurface) else IconTile(icon)
                }
            }
            Column {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp, color = titleColor ?: cs.onSurface)
                if (subtitle != null) Text(subtitle, fontSize = 12.5.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (value != null) Text(value, fontSize = 14.sp, color = cs.onSurfaceVariant)
                if (chevron) Icon(Ic.chevForward, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                trailing?.invoke(this)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            // Every row draws the thin line above it; on the first row it falls on the card's border.
            .rowLine()
            .then(
                when {
                    // A switch row is one control for a screen reader: «title, on/off, switch», read once.
                    onClick != null && toggled != null -> Modifier.toggleable(value = toggled, role = Role.Switch, onValueChange = { onClick() })
                    onClick != null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier
                }
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) { ms, cons ->
        val w = cons.maxWidth
        val gap = 14.dp.roundToPx()
        val loose = androidx.compose.ui.unit.Constraints(maxWidth = w)
        val lead = ms[0].measure(loose)
        val x0 = if (lead.width > 0) lead.width + gap else 0
        val avail = (w - x0).coerceAtLeast(0)
        val end = ms[2].measure(androidx.compose.ui.unit.Constraints(maxWidth = avail))
        val minH = cons.minHeight
        val sideW = if (end.width > 0) avail - gap - end.width else avail
        val titleMax = ms[1].maxIntrinsicWidth(Int.MAX_VALUE)
        val titleMin = ms[1].minIntrinsicWidth(Int.MAX_VALUE)
        val side = end.width == 0 || titleMax <= sideW || (end.width <= avail * 0.4f && titleMin <= sideW)
        if (side) {
            val head = ms[1].measure(androidx.compose.ui.unit.Constraints(maxWidth = sideW.coerceAtLeast(0)))
            val h = maxOf(lead.height, head.height, end.height, minH)
            layout(w, h) {
                lead.placeRelative(0, (h - lead.height) / 2)
                head.placeRelative(x0, (h - head.height) / 2)
                end.placeRelative(w - end.width, (h - end.height) / 2)
            }
        } else {
            val head = ms[1].measure(androidx.compose.ui.unit.Constraints(maxWidth = avail))
            val space = 6.dp.roundToPx()
            val h = maxOf(lead.height, head.height + space + end.height, minH)
            val top = (h - (head.height + space + end.height)) / 2
            layout(w, h) {
                lead.placeRelative(0, (h - lead.height) / 2)
                head.placeRelative(x0, top)
                end.placeRelative(x0, top + head.height + space)
            }
        }
    }
}

/** One more way to show a [FitText] when the ones before it do not fit: [text] on up to [lines] lines. */
class FitStep(val text: String, val lines: Int = 1, val minSize: androidx.compose.ui.unit.TextUnit)

/**
 * One line of text that gets smaller until it fits its width (down to [minSize]), instead of being cut.
 *
 * When even [minSize] is too wide, each of [then] is tried in turn, again from [fontSize] down to its own
 * smallest size: shorter words, or the same words on more lines. On more than one line a line never breaks
 * inside a word. The last one is kept even if it does not fit (shortened with «…» when it has more lines).
 * [onFit] says, once settled, whether it fits.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit,
    minSize: androidx.compose.ui.unit.TextUnit = 8.sp,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
    then: List<FitStep> = emptyList(),
    onFit: ((Boolean) -> Unit)? = null,
) {
    val steps = listOf(FitStep(text, 1, minSize)) + then
    val key = steps.joinToString("|") { it.text + it.lines + it.minSize }
    var size by androidx.compose.runtime.remember(key, fontSize) { androidx.compose.runtime.mutableStateOf(fontSize.value) }
    var at by androidx.compose.runtime.remember(key, fontSize) { androidx.compose.runtime.mutableStateOf(0) }
    var ready by androidx.compose.runtime.remember(key, fontSize) { androidx.compose.runtime.mutableStateOf(false) }
    val step = steps[at.coerceIn(0, steps.lastIndex)]
    val wrap = step.lines > 1
    Text(
        step.text, modifier.drawWithContent { if (ready) drawContent() },
        fontSize = size.sp, fontWeight = fontWeight, color = color, maxLines = step.lines, softWrap = wrap,
        overflow = if (wrap) androidx.compose.ui.text.style.TextOverflow.Ellipsis else androidx.compose.ui.text.style.TextOverflow.Clip,
        fontFamily = fontFamily, textAlign = textAlign,
        onTextLayout = { r ->
            val over = if (wrap) r.hasVisualOverflow || r.breaksInsideWord() else r.didOverflowWidth
            when {
                over && size > step.minSize.value -> size -= 0.5f
                over && at < steps.lastIndex -> { at++; size = fontSize.value }
                else -> { ready = true; onFit?.invoke(!over) }
            }
        },
    )
}

/** True when a line ends in the middle of a word (a word too long for the width); «Murabba'aniya» is one word. */
private fun androidx.compose.ui.text.TextLayoutResult.breaksInsideWord(): Boolean {
    val t = layoutInput.text.text
    fun inWord(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’'
    return (0 until lineCount - 1).any { i ->
        val e = getLineEnd(i)
        e in 1 until t.length && inWord(t[e - 1]) && inWord(t[e])
    }
}

/** The thin inset line a card row draws above itself (see [DRow]). */
@Composable
fun Modifier.rowLine(): Modifier {
    val c = MaterialTheme.colorScheme.outlineVariant
    return this.drawBehind {
        val inset = 16.dp.toPx()
        drawLine(c, Offset(inset, 0f), Offset(size.width - inset, 0f), 1.dp.toPx())
    }
}

/** Switch in the design's colours: accent track when on, outlined grey when off. */
@Composable
fun DSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedTrackColor = cs.primary, checkedThumbColor = cs.onPrimary, checkedBorderColor = cs.primary,
            uncheckedTrackColor = cs.surfaceContainerHighest, uncheckedThumbColor = cs.onSurfaceVariant, uncheckedBorderColor = cs.onSurfaceVariant,
        ),
    )
}

@Composable
fun DSwitchRow(icon: ImageVector?, title: String, subtitle: String?, value: Boolean, leading: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) {
    // The row does the toggling; the switch only shows the state, so it is not a second stop for a screen reader.
    DRow(icon, title, subtitle, onClick = { onChange(!value) }, leading = leading, toggled = value) { DSwitch(value, null) }
}

/** Pill segmented control: the chosen part is a white capsule on a grey track. */
@Composable
fun Seg(items: List<String>, selected: Int, modifier: Modifier = Modifier, height: Dp = 44.dp, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(height / 2)).background(cs.surfaceContainerHighest).padding(4.dp),
    ) {
        items.forEachIndexed { i, t ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(height - 8.dp)
                    .then(if (sel) Modifier.shadow(2.dp, RoundedCornerShape((height - 8.dp) / 2)) else Modifier)
                    .clip(RoundedCornerShape((height - 8.dp) / 2))
                    .background(if (sel) cs.surfaceContainerLowest else Color.Transparent)
                    .selectable(selected = sel, role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                // Smaller rather than cut («بعد المغرب» in a narrow card with large text).
                FitText(
                    t, Modifier.padding(horizontal = 4.dp), fontSize = 14.sp, minSize = 9.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (sel) cs.onSurface else cs.onSurfaceVariant,
                )
            }
        }
    }
}

/** Small rounded label: season (amber), star (blue), occasion (gold), accent or neutral. */
@Composable
fun DChip(text: String, bg: Color, fg: Color, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = 26.dp).clip(RoundedCornerShape(13.dp)).background(bg).padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
        // Smaller rather than cut (a narrow pane, large text, English names); then on two lines.
        FitText(
            text, fontSize = 12.sp, minSize = 10.sp, fontWeight = FontWeight.SemiBold, color = fg,
            then = listOf(FitStep(text, 2, 10.sp), FitStep(text, 3, 8.sp)),
        )
    }
}

/** Square 44 dp action button of the app bar: grey tile, or outlined in the accent. */
@Composable
fun BarTile(description: String, outlined: Boolean = false, on: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(15.dp)
    Box(
        Modifier
            .size(44.dp)
            .clip(shape)
            .then(if (outlined) Modifier.border(1.5.dp, cs.primary, shape) else Modifier.background(if (on) cs.primaryContainer else cs.surfaceVariant))
            .clickable(onClickLabel = description, onClick = onClick)
            .androidxSemantics(description),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides (if (outlined) cs.primary else if (on) cs.onPrimaryContainer else cs.onSurface),
        ) { content() }
    }
}

private fun Modifier.androidxSemantics(desc: String) = this.semantics { contentDescription = desc }


/**
 * Height of the floating bottom bar (pill navigation and +) that the content scrolls under, including the
 * system navigation area. Scrolling screens add it at their end so the last item can rise above the bar.
 */
val LocalBarInset = androidx.compose.runtime.compositionLocalOf { 0.dp }
