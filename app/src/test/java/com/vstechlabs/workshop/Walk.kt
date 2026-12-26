package com.vstechlabs.workshop

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.AppNotIdleException
import androidx.test.espresso.IdlingPolicies
import java.time.Duration
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf

/**
 * Presses everything that can be pressed, screen by screen, and types into every field. Nothing may crash and no screen may be
 * empty. New screens are covered without a new test; what the numbers should be is up to the other tests.
 *
 * A dialog with a text field never comes to rest in Compose on the computer (a known limit of Robolectric). Such forms are
 * noted in [forms] and closed again; the release check on the emulator uses them.
 */
class Walk<A : ComponentActivity>(private val rule: ComposeTestRule, private val open: () -> ActivityScenario<A>) : AutoCloseable {
    private val done = HashSet<String>()
    /** What was pressed, newest last: the way to a crash. */
    val path = ArrayList<String>()
    val forms = LinkedHashSet<String>()
    private var scenario = open()

    // Both clocks are moved by hand: a blinking cursor keeps Compose busy for ever, and a dialog with a text field waits for Android's next frame.
    init { IdlingPolicies.setMasterPolicyTimeout(4, TimeUnit.SECONDS); rule.mainClock.autoAdvance = false; settle() }

    fun settle() { repeat(3) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); rule.mainClock.advanceTimeBy(250); Thread.sleep(2) } }

    private fun SemanticsNode.words(): String = (config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }).joinToString(" ").ifEmpty { children.joinToString(" ") { it.words() }.trim() }
    private fun name(n: SemanticsNode) = n.words().replace(Regex("[0-9][0-9.,]*"), "#").take(60)

    /** Only the top window: what lies under a dialog can't be reached. */
    private fun nodes(): List<SemanticsNode> {
        val top = rule.onAllNodes(isRoot(), useUnmergedTree = false).fetchSemanticsNodes(atLeastOneRootRequired = false).lastOrNull() ?: return emptyList()
        return rule.onAllNodes(SemanticsMatcher("anything") { true }).fetchSemanticsNodes(atLeastOneRootRequired = false).filter { it.root === top.root }
    }

    private class Step(val key: String, val act: () -> Unit)

    private fun steps(all: List<SemanticsNode>): List<Step> {
        val screen = all.firstOrNull { it.config.getOrNull(SemanticsProperties.Text) != null }?.let(::name).orEmpty()
        return all.filter { SemanticsProperties.Disabled !in it.config }.flatMap { n ->
            val what = "$screen > ${name(n)}"
            listOfNotNull(
                n.config.getOrNull(SemanticsActions.SetText)?.action?.let { a -> Step("type $what") { a(AnnotatedString("12")) } },
                n.config.getOrNull(SemanticsActions.OnClick)?.action?.let { a -> Step("tap $what") { a() } },
                n.config.getOrNull(SemanticsActions.OnLongClick)?.action?.let { a -> Step("hold $what") { a() } },
                n.config.getOrNull(SemanticsActions.SetProgress)?.action?.let { a -> Step("slide $what") { val r = n.config[SemanticsProperties.ProgressBarRangeInfo].range; a((r.start + r.endInclusive) / 2) } },
                n.config.getOrNull(SemanticsActions.ScrollBy)?.action?.let { a -> Step("scroll $what") { a(0f, 2000f) } },
            )
        }
    }

    fun paint() = scenario.onActivity { a ->
        val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        assertTrue("an empty screen after ${path.takeLast(8)}", (0 until 900).map { b.getPixel(it % 30 * (b.width - 1) / 29, it / 30 * (b.height - 1) / 29) }.toSet().size > 2); b.recycle()
    }

    /** @return how many different things were pressed. */
    fun run(steps: Int): Int {
        var idle = 0
        repeat(steps) { n ->
            try {
                if (scenario.state == Lifecycle.State.DESTROYED) reopen()
                val next = steps(nodes()).firstOrNull { it.key !in done }
                if (next != null) { idle = 0; done += next.key; path += next.key; next.act() }
                else { if (++idle > 3) return done.size; path += "back"; scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
                settle(); if (n % 5 == 0 && scenario.state != Lifecycle.State.DESTROYED) paint()
            } catch (e: AppNotIdleException) {
                forms += path.last(); assertTrue("Compose rests nowhere: $forms", forms.size < 15); reopen()
            } catch (e: Throwable) { throw AssertionError("After: ${path.takeLast(12).joinToString(" → ")}", e) }
        }
        return done.size
    }

    private fun reopen() { scenario.close(); scenario = open(); path += "opened"; settle() }

    override fun close() = scenario.close()
}
