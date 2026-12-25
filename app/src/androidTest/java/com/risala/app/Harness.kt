package com.risala.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.risala.app.data.Store
import com.risala.app.ui.AppVm
import java.io.File

/** Shared by the tests: pictures, text checks, taps and the report. */
class Harness(val rule: ComposeTestRule, folder: String) {
    val inst = InstrumentationRegistry.getInstrumentation()
    val ctx: Context get() = inst.targetContext
    val st: Store get() = Store.get(ctx)
    val label = InstrumentationRegistry.getArguments().getString("label") ?: "local"
    val out = File(ctx.getExternalFilesDir(null), "e2e/$label/$folder").apply { deleteRecursively(); mkdirs() }
    val problems = ArrayList<String>(); private val shortened = ArrayList<String>(); val broken = ArrayList<String>(); val notes = ArrayList<String>()
    val dm get() = ctx.resources.displayMetrics
    val screen: android.graphics.Rect get() = ctx.getSystemService(android.view.WindowManager::class.java).let { w ->
        if (android.os.Build.VERSION.SDK_INT >= 30) w.maximumWindowMetrics.bounds else android.graphics.Point().let { p -> @Suppress("DEPRECATION") w.defaultDisplay.getRealSize(p); android.graphics.Rect(0, 0, p.x, p.y) }
    }
    lateinit var scenario: ActivityScenario<MainActivity>

    fun <T> vm(f: (AppVm) -> T): T { var r: T? = null; scenario.onActivity { r = f(ViewModelProvider(it)[AppVm::class.java]) }; rule.waitForIdle(); @Suppress("UNCHECKED_CAST") return r as T }

    /** Lets waits inside the app (the short pause before a search) pass: they follow the test's own clock. */
    fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }

    fun shot(name: String, check: Boolean = true) {
        settle(); Thread.sleep(350); settle()
        fun picture() = runCatching { inst.uiAutomation.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        var pic = picture()
        var issues = if (check) LayoutCheck.compose(rule, ctx, screen.width().toFloat(), screen.height().toFloat(), pic) else emptyList()
        // A picture taken in the middle of a change shows nothing yet, or a short notice lies over a text: look once more.
        if (issues.any { it.kind == "unreadable" }) { runCatching { scenario.onActivity { ViewModelProvider(it)[AppVm::class.java].toast = null } }; Thread.sleep(1200); settle(); pic = picture(); issues = LayoutCheck.compose(rule, ctx, screen.width().toFloat(), screen.height().toFloat(), pic) }
        issues.distinctBy { it.kind + it.text }.forEach { if (it.fails) problems += "$name · $it" else shortened += "$name · $it" }
        if (pic != null) {
            val copy = pic.copy(Bitmap.Config.ARGB_8888, true); val c = Canvas(copy)
            val red = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = 0xFFE53935.toInt() }
            issues.filter { it.fails }.forEach { c.drawRect(it.rect, red) }
            // Smaller pictures: a third of the memory, still easy to read.
            val k = (900f / maxOf(copy.width, copy.height)).coerceAtMost(1f)
            val small = Bitmap.createScaledBitmap(copy, (copy.width * k).toInt(), (copy.height * k).toInt(), true)
            File(out, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        }
    }

    /** A picture without waiting for the app, for when another screen covers it. */
    fun raw(name: String) { Thread.sleep(500); runCatching { inst.uiAutomation.takeScreenshot()?.let { b -> File(out, "$name.jpg").outputStream().use { b.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.JPEG, 70, it) } } } }

    fun step(name: String, picture: Boolean = true, block: () -> Unit) {
        runCatching {
            try { block() } catch (e: Exception) { if (generateSequence<Throwable>(e) { it.cause }.none { it.message?.contains("multithreaded access") == true }) throw e; notes += "tried again: $name"; Thread.sleep(500); rule.waitForIdle(); block() }
            if (picture) shot(name)
        }.onFailure { broken += "$name: ${it::class.simpleName}: ${it.message?.lineSequence()?.take(3)?.joinToString(" ")?.take(600)}"; runCatching { shot("$name-failed", false) } }
    }

    fun ok(what: String, cond: Boolean, detail: Any? = null) { if (cond) notes += "ok: $what" + (detail?.let { " ($it)" } ?: "") else broken += "$what: failed" + (detail?.let { " ($it)" } ?: "") }
    fun until(what: String, ms: Long = 15_000, cond: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (runCatching(cond).getOrDefault(false)) { rule.waitForIdle(); return }; Thread.sleep(150); runCatching { settle() } }; error("waited ${ms}ms for: $what") }

    private fun find(q: () -> SemanticsNodeInteractionCollection, long: Boolean) {
        val w = screen.width() + 1f; val phone = screen.width() / dm.density < 600f
        repeat(9) { n ->
            val all = q(); val nodes = all.fetchSemanticsNodes()
            // On phones the tab pill floats over the end of a list: a tap there would hit a tab.
            val h = screen.height() + 1f
            val i = nodes.indexOfLast { val b = it.boundsInWindow; b.width > 0f && b.height >= 1f && b.left >= -1f && b.right <= w && b.top >= 0f && b.bottom <= h }
            if (i >= 0) { if (long) all[i].performTouchInput { longClick() } else all[i].performClick(); rule.waitForIdle(); return }
            if (n in 2..7) runCatching { val roots = rule.onAllNodes(isRoot()); roots[roots.fetchSemanticsNodes().size - 1].performTouchInput { val x = if (phone) width * 0.5f else if (n % 2 == 0) width * 0.25f else width * 0.72f; swipe(Offset(x, height * 0.75f), Offset(x, height * 0.4f), 900) } }
            Thread.sleep(250); rule.waitForIdle()
        }
        val texts = runCatching { rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Text)).fetchSemanticsNodes().mapNotNull { x -> x.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("") { it.text } }.take(25).joinToString("|") }.getOrDefault("?")
        error("nothing on screen to tap; texts: $texts")
    }
    fun desc(d: String) = find({ rule.onAllNodesWithContentDescription(d) }, false)
    fun text(t: String, sub: Boolean = false) = find({ rule.onAllNodesWithText(t, substring = sub) }, false)
    fun hold(t: String, sub: Boolean = false) = find({ rule.onAllNodesWithText(t, substring = sub) }, true)
    fun has(d: String) = rule.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty()
    fun shows(t: String, sub: Boolean = true) = rule.onAllNodesWithText(t, substring = sub).fetchSemanticsNodes().isNotEmpty()

    fun finish() {
        val s = StringBuilder("$label\nProblems: ${problems.size}\nSteps that could not run: ${broken.size}\nListed (shortened, not a failure): ${shortened.size}\n\n")
        listOf("PROBLEMS" to problems, "DID NOT RUN" to broken, "CHECKED" to notes, "SHORTENED" to shortened).forEach { (t, l) -> if (l.isNotEmpty()) { s.append("== $t\n"); l.forEach { s.append(it).append('\n') }; s.append('\n') } }
        File(out, "report.txt").writeText(s.toString())
        if (problems.isNotEmpty() || broken.isNotEmpty()) throw AssertionError("${problems.size} problems, ${broken.size} steps failed\n" + (problems + broken).take(12).joinToString("\n"))
    }
}

fun Harness.typeInto(hint: String, value: String) {
    val n = rule.onAllNodesWithContentDescription(hint); val i = n.fetchSemanticsNodes().size - 1
    n[i].performClick(); n[i].performTextReplacement(value); rule.waitForIdle()
}
