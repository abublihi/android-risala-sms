package com.risala.app

import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import kotlin.math.max
import kotlin.math.min

/**
 * Finds text that a person would see cut or covered, on any screen of the app.
 *
 * Problems that fail a run:
 * - `cut-vertical`: the line is taller than its box, so the top or bottom of the letters is cut
 *   (the Gregorian numbers under the day numbers, band labels).
 * - `cut-horizontal`: the text is wider than its box and was cut with no «…».
 * - `text-dropped`: lines that did not fit were dropped with no «…».
 * - `word-split`: a line break inside a word (the sky card that showed «يغيب في» one letter per line).
 * - `overlap`: two texts drawn over each other.
 * - `unreadable`: letters almost the colour of what is behind them.
 *
 * `shortened` (cut with «…») is listed in the report but does not fail: some labels shorten on purpose.
 */
object LayoutCheck {
    data class Issue(val kind: String, val text: String, val rect: RectF, val detail: String = "", val sides: String = "") {
        val fails get() = kind != "shortened" && kind != "maybe-cut"
        override fun toString() = "$kind: «${text.take(60)}» ${detail.ifEmpty { "" }} at [${rect.left.toInt()},${rect.top.toInt()} ${rect.width().toInt()}×${rect.height().toInt()}]".trim()
    }

    // ---------------------------------------------------------------- Compose

    /** Checks every text in every window of the Compose UI that is on screen now. */
    fun compose(rule: ComposeTestRule, ctx: android.content.Context, screenW: Float, screenH: Float, shot: android.graphics.Bitmap?): List<Issue> {
        val roots = runCatching { rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes() }.getOrDefault(emptyList())
        val resolver = androidx.compose.ui.text.font.createFontFamilyResolver(ctx)
        val issues = ArrayList<Issue>()
        for (root in roots) {
            val texts = ArrayList<Pair<SemanticsNode, Int>>()
            collectTexts(root, texts, scroller = 0)
            val visible = texts.filter { (n, _) ->
                val b = n.boundsInWindow
                placed(n) && b.width >= 1f && b.height >= 1f && b.right > 0f && b.bottom > 0f && b.left < screenW && b.top < screenH
            }
            // Text layouts and fonts are read on the UI thread.
            val found = ArrayList<Issue>()
            val placedTexts = ArrayList<Triple<String, RectF, Int>>(); val whole = HashSet<RectF>()
            rule.runOnIdle {
                for ((n, scroller) in visible) {
                    val out = ArrayList<TextLayoutResult>()
                    runCatching { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out) }
                    val r = out.firstOrNull() ?: continue
                    val text = r.layoutInput.text.text
                    if (text.isBlank()) continue
                    val b = n.boundsInWindow
                    val rect = RectF(b.left, b.top, b.right, b.bottom)
                    found += textIssues(r, text, rect, resolver)
                    placedTexts += Triple(text, rect, scroller)
                    if (rect.height() >= r.size.height * 0.9f) whole += rect // not half scrolled away
                }
            }
            // A cut found from the layout is kept only when the picture shows letters running into the box's
            // edge. Windows that are not full screen (dialogs) have no known place on the picture: listed only.
            val rb = root.boundsInWindow
            val fullScreen = rb.left <= 1f && rb.top <= 1f && rb.width >= screenW - 2f && rb.height >= screenH * 0.9f
            for (i in found) {
                if (i.kind != "cut-vertical" && i.kind != "cut-horizontal") { issues += i; continue }
                issues += when {
                    shot == null || !fullScreen -> i.copy(kind = "maybe-cut", detail = i.kind + ", " + i.detail + " (not checked on the picture)")
                    i.sides.any { inkAtEdge(shot, i.rect, it) } -> i
                    else -> null
                } ?: continue
            }
            issues += overlaps(placedTexts)
            // Black on black: the letters can hardly be told from what is behind them.
            val floor = screenH - 120f * ctx.resources.displayMetrics.density // the tab pill fades the text under it
            if (shot != null && fullScreen && roots.size == 1) for ((text, rect) in placedTexts) if (rect in whole && (rect.bottom < floor || screenW / ctx.resources.displayMetrics.density >= 600)) {
                val c = contrast(shot, rect)
                if (c < 2f) issues.add(Issue("unreadable", text, rect, "contrast $c"))
            }
        }
        return issues
    }

    /** How far the letters stand out: the contrast between the box's most common colour and the colour furthest from it. */
    private fun contrast(bmp: android.graphics.Bitmap, rect: RectF): Float {
        val l = rect.left.toInt().coerceIn(0, bmp.width - 1); val r = (rect.right.toInt() - 1).coerceIn(0, bmp.width - 1)
        val t = rect.top.toInt().coerceIn(0, bmp.height - 1); val b = (rect.bottom.toInt() - 1).coerceIn(0, bmp.height - 1)
        if (r - l < 4 || b - t < 8) return 21f
        val counts = HashMap<Int, Int>()
        for (y in t..b step 2) for (x in l..r) { val p = bmp.getPixel(x, y); counts[p] = (counts[p] ?: 0) + 1 }
        fun part(v: Int): Double { val x = v / 255.0; return if (x < 0.04) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        fun lum(p: Int): Float = (0.2126 * part((p shr 16) and 255) + 0.7152 * part((p shr 8) and 255) + 0.0722 * part(p and 255)).toFloat()
        val bg = lum(counts.maxByOrNull { it.value }!!.key)
        return counts.keys.maxOf { val o = lum(it); (max(bg, o) + 0.05f) / (min(bg, o) + 0.05f) }
    }

    /**
     * True when the picture has letter pixels on the [side] edge (T, B, L or R) of [rect]: the letters run into
     * the edge and go on past it. Letters are pixels far from the box's most common colour (its background).
     */
    fun inkAtEdge(bmp: android.graphics.Bitmap, rect: RectF, side: Char): Boolean {
        val l = rect.left.toInt().coerceIn(0, bmp.width - 1)
        val r = (rect.right.toInt() - 1).coerceIn(0, bmp.width - 1)
        val t = rect.top.toInt().coerceIn(0, bmp.height - 1)
        val b = (rect.bottom.toInt() - 1).coerceIn(0, bmp.height - 1)
        if (r - l < 2 || b - t < 2) return false
        val counts = HashMap<Int, Int>()
        val sx = max(1, (r - l) / 30); val sy = max(1, (b - t) / 15)
        var y = t
        while (y <= b) { var x = l; while (x <= r) { val p = bmp.getPixel(x, y); counts[p] = (counts[p] ?: 0) + 1; x += sx }; y += sy }
        val bg = counts.maxByOrNull { it.value }?.key ?: return false
        fun ink(p: Int) = Math.abs(((p shr 16) and 255) - ((bg shr 16) and 255)) + Math.abs(((p shr 8) and 255) - ((bg shr 8) and 255)) + Math.abs((p and 255) - (bg and 255)) > 120
        // Ink on the edge inside the box, and none just outside it: the letters were cut there. Letters
        // that are drawn past a box that does not clip have ink on both sides and are fine.
        fun count(line: Int, horizontal: Boolean): Int {
            var n = 0
            if (horizontal) { if (line !in 0 until bmp.height) return 0; for (x in l..r) if (ink(bmp.getPixel(x, line))) n++ }
            else { if (line !in 0 until bmp.width) return 0; for (yy in t..b) if (ink(bmp.getPixel(line, yy))) n++ }
            return n
        }
        val (inside, outside) = when (side) {
            'T' -> count(t, true) to count(t - 1, true)
            'B' -> count(b, true) to count(b + 1, true)
            'L' -> count(l, false) to count(l - 1, false)
            else -> count(r, false) to count(r + 1, false)
        }
        return inside >= 2 && outside * 3 < inside
    }

    /** False when the node or any parent is not placed (lazy lists keep prefetched items that are not on screen). */
    private fun placed(n: SemanticsNode): Boolean {
        var info: androidx.compose.ui.layout.LayoutInfo? = n.layoutInfo
        while (info != null) {
            if (!info.isPlaced || !info.isAttached) return false
            info = info.parentInfo
        }
        return true
    }

    /**
     * Collects text nodes with the scroll container they are in (0 = none). Text in a list that scrolls under
     * a fixed bar is not an overlap, so overlaps are only checked between texts in the same container.
     */
    private fun collectTexts(n: SemanticsNode, out: MutableList<Pair<SemanticsNode, Int>>, scroller: Int) {
        val scrolls = n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null ||
            n.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null
        val here = if (scrolls) n.id else scroller
        if (n.config.getOrNull(SemanticsProperties.Text) != null && n.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null) out += n to here
        n.children.forEach { collectTexts(it, out, here) }
    }

    /**
     * The letters' ink, measured with the text's real font, against the part of the text box that is drawn.
     * The font's line box is often taller than the letters, so only ink that falls outside counts.
     */
    internal fun textIssues(
        r: TextLayoutResult, text: String, rect: RectF,
        resolver: androidx.compose.ui.text.font.FontFamily.Resolver,
    ): List<Issue> {
        val out = ArrayList<Issue>()
        val style = r.layoutInput.style
        val fs = style.fontSize
        val fontPx = with(r.layoutInput.density) { (if (fs == TextUnit.Unspecified) androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp) else fs).toPx() }
        val lines = r.lineCount
        val ellipsized = (0 until lines).any { r.isLineEllipsized(it) }
        if (ellipsized) out += Issue("shortened", text, rect)

        val typeface = runCatching {
            resolver.resolve(
                style.fontFamily ?: androidx.compose.ui.text.font.FontFamily.Default,
                style.fontWeight ?: androidx.compose.ui.text.font.FontWeight.Normal,
                style.fontStyle ?: androidx.compose.ui.text.font.FontStyle.Normal,
            ).value as? android.graphics.Typeface
        }.getOrNull()
        val paint = android.text.TextPaint().apply { textSize = fontPx; this.typeface = typeface }
        val bounds = Rect()
        var inkTop = Float.MAX_VALUE
        var inkBottom = -Float.MAX_VALUE
        for (i in 0 until lines) {
            val s = r.getLineStart(i)
            val e = r.getLineEnd(i, visibleEnd = true)
            if (e <= s) continue
            paint.getTextBounds(text, s, e, bounds)
            if (bounds.isEmpty) continue
            val base = r.getLineBaseline(i)
            inkTop = min(inkTop, base + bounds.top)
            inkBottom = max(inkBottom, base + bounds.bottom)
        }
        // A Text clips its drawing to its own box only when its layout is bigger than the box (a fixed-height
        // row, a chip, a cell). Then letters whose ink falls outside the box are really cut. Ink that only
        // spills out of a box that does not clip (a tall Arabic letter in a roomy bar) is drawn and is fine.
        // The width the semantics layout reports can be the parent's, so widths are compared line by line.
        val clipsV = r.multiParagraph.height > r.size.height + 0.5f
        val tol = max(1.5f, fontPx * 0.06f)
        if (clipsV && inkTop != Float.MAX_VALUE && (inkTop < -tol || inkBottom > r.size.height + tol)) {
            val by = max(-inkTop, inkBottom - r.size.height).toInt()
            out += Issue("cut-vertical", text, rect, "letters reach ${by}px outside", sides = (if (inkTop < -tol) "T" else "") + (if (inkBottom > r.size.height + tol) "B" else ""))
        }

        // One-line text wider than its box, measured with the real font (the width the semantics layout
        // reports can be the parent's, so it is not used).
        if (!ellipsized && lines == 1) {
            val natural = paint.measureText(text)
            // Against the text's own width, not the part on screen: text in a sideways list that runs off
            // the edge is scrolled, not cut.
            val over = natural - r.size.width
            if (over > max(2f, natural * 0.04f)) out += Issue("cut-horizontal", text, rect, "needs ${over.toInt()}px more width", sides = "LR")
        }

        // Lines left out: the last line laid out ends before the text does (a line that is only taller than
        // its box is a vertical cut, checked above).
        if (!ellipsized && lines > 0 && r.getLineEnd(lines - 1) < text.trimEnd().length) out += Issue("text-dropped", text, rect, "more lines than allowed")

        out += splitWords(text, (0 until lines - 1).map { r.getLineEnd(it) }, rect)
        return out
    }

    private fun splitWords(text: String, lineEnds: List<Int>, rect: RectF): List<Issue> {
        // «Murabba'aniya» is one word: an apostrophe does not end it.
        fun inWord(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’'
        // A web address has no spaces, so it may break anywhere.
        fun inLink(i: Int) = text.substring(0, i).takeLastWhile { !it.isWhitespace() }.let { "://" in it || "." in it } || "://" in text.substring(i).takeWhile { !it.isWhitespace() }
        val e = lineEnds.firstOrNull { it in 1 until text.length && inWord(text[it - 1]) && inWord(text[it]) && !inLink(it) }
            ?: return emptyList()
        return listOf(Issue("word-split", text, rect, "line breaks inside «${text.substring(max(0, e - 6), min(text.length, e + 6))}»"))
    }

    /** Two texts overlap when they share more than a third of the smaller one's area. */
    private fun overlaps(placed: List<Triple<String, RectF, Int>>): List<Issue> {
        val out = ArrayList<Issue>()
        for (i in placed.indices) for (j in i + 1 until placed.size) {
            val (ta, a, ga) = placed[i]
            val (tb, b, gb) = placed[j]
            if (ga != gb) continue
            val x = RectF()
            if (!x.setIntersect(a, b)) continue
            val smaller = min(a.width() * a.height(), b.width() * b.height())
            if (smaller > 0f && x.width() * x.height() > smaller / 3f) {
                out += Issue("overlap", "$ta ⟷ $tb", x)
            }
        }
        return out
    }
}
