package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.EndingRules
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.max

/**
 * BH-1204c-3: an ending panel must fade out as it was when it left. The frame that starts the
 * cross-fade (the next panel at alpha 0) is the old panel alone, so it must be the picture the
 * player saw on the frame before.
 */
@RunWith(AndroidJUnit4::class)
class EndingFadeRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val w = 1280
    private val h = 720
    private val u = h / 100f
    private val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bmp)

    /** A first clear of the last boss, CONTINUE pressed on its results: the first panel is up. */
    private fun onTheFirstPanel(): Menu {
        val content = Content.default
        val boss = requireNotNull(Progress.finalStageOf(content.stages))
        val menu = Menu(content, Progress())
        menu.finished(StageResult(boss, 1000, 40, 0, 3, 1, 0, 0))
        menu.press("continue")
        menu.progress.goals.toasts.clear()
        assertEquals(Screen.Ending(0, EndingRules.Then.CREDITS), menu.screen)
        return menu
    }

    /** One game-loop tick as GameView.tickGame counts it, then the frame drawn, read into [into]. */
    private fun tickAndDraw(menu: Menu, into: IntArray, tap: Boolean = false) {
        renderer.onMenuTick()
        menu.tick()
        if (tap) menu.tap(w / 2f, h / 2f, w.toFloat(), h.toFloat())
        renderer.drawMenu(canvas, menu)
        bmp.getPixels(into, 0, w, 0, 0, w, h)
    }

    private fun step(menu: Menu) = (menu.screen as Screen.Ending).step

    /** Pixels that differ between two frames, leaving out the corner of the tap cue (the cue goes with its panel, by design). */
    private fun differing(a: IntArray, b: IntArray): Int {
        val cueLeft = (w - 20 * u).toInt()
        val cueTop = (h - 24 * u).toInt()
        var n = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (x >= cueLeft && y >= cueTop) continue
            if (a[y * w + x] != b[y * w + x]) n++
        }
        return n
    }

    /** One pixel in a hundred may differ: a tick moves a panel a hundredth of a unit, so a held or carried-on panel changes far less. */
    private val allowed = w * h / 100

    @Test
    fun aPanelLeftAloneFadesOutAsItWasWhenItLeft() {
        renderer.reducedMotion = false
        val menu = onTheFirstPanel()
        var before = IntArray(w * h)
        var last = IntArray(w * h)
        var now = IntArray(w * h)
        val snaps = ArrayList<String>()
        // Every story panel, left alone until it goes on by itself (8 s).
        for (panel in 0 until EndingRules.PANELS.size - 1) {
            var frames = 0
            while (true) {
                check(frames++ < 2 * EndingRules.AUTO_TICKS) { "panel $panel never went on" }
                tickAndDraw(menu, now)
                if (step(menu) != panel) break
                val t = before; before = last; last = now; now = t
            }
            assertEquals("the next panel is up", panel + 1, step(menu))
            assertEquals("this frame starts the cross-fade from panel $panel", panel, renderer.ending.lastFrom)
            val ordinary = differing(before, last)
            val snap = differing(last, now)
            if (snap > allowed) snaps += "panel $panel after $frames frames: $snap px changed on the first frame of the cross-fade (an ordinary tick changed $ordinary px)"
        }
        assertTrue("an outgoing panel jumped as its cross-fade began (more than $allowed of ${w * h} px): $snaps", snaps.isEmpty())
    }

    @Test
    fun aPanelTappedOnFadesOutAsItWasWhenItLeft() {
        renderer.reducedMotion = false
        val menu = onTheFirstPanel()
        var before = IntArray(w * h)
        var last = IntArray(w * h)
        var now = IntArray(w * h)
        // The first panel, tapped as soon as its tap guard lets a tap through (1 s).
        repeat(EndingRules.TAP_GUARD_TICKS - 1) {
            tickAndDraw(menu, now)
            val t = before; before = last; last = now; now = t
        }
        assertEquals("still the first panel", 0, step(menu))
        tickAndDraw(menu, now, tap = true)
        assertEquals("the tap went on", 1, step(menu))
        assertEquals("this frame starts the cross-fade from panel 0", 0, renderer.ending.lastFrom)
        val ordinary = differing(before, last)
        val snap = differing(last, now)
        assertTrue(
            "panel 0 jumped as its cross-fade began: $snap of ${w * h} px changed on the first fade frame after a tap at ${EndingRules.TAP_GUARD_TICKS} ticks (an ordinary tick changed $ordinary px; allowed $allowed)",
            snap <= allowed,
        )
    }

    // The pose, recorded through the hooks the painter is built with.

    /** Where the painter put its sprites and how far it turned things, in drawing order. */
    private class Pose {
        val at = ArrayList<Float>()
        val turns = ArrayList<Float>()
        fun clear() {
            at.clear()
            turns.clear()
        }
    }

    /**
     * A canvas that notes every turn: the panel is drawn into a draw list (#30), and each rotate in it
     * (with or without a pivot, its degrees first) is a turn.
     */
    private class Turns(val pose: Pose) {
        val canvas = com.jaypetez.byrdman.draw.Canvas()

        fun begin(w: Int, h: Int) = canvas.begin(w, h)

        /** Notes the turns of the frame just drawn. */
        fun note() {
            val list = canvas.list
            var fi = 0
            for (k in 0 until list.opCount) {
                val op = list.ops[k]
                if (op == com.jaypetez.byrdman.draw.DrawList.ROTATE || op == com.jaypetez.byrdman.draw.DrawList.ROTATE_AT) pose.turns += list.floats[fi]
                fi += com.jaypetez.byrdman.draw.DrawList.floatsOf(op)
            }
        }
    }

    @Test
    fun theOutgoingPanelKeepsItsPose() {
        val pose = Pose()
        val painter = EndingPainter(
            { _, _, _, cx, bottom, _ ->
                pose.at += cx
                pose.at += bottom
            },
            { _, _, _, cx, bottom, _, degrees, _ ->
                pose.at += cx
                pose.at += bottom
                pose.turns += degrees
            },
        )
        val c = Turns(pose)
        val owned = BooleanArray(com.jaypetez.byrdman.core.Bird.entries.size) { true }
        // The last frame of a panel that goes on by itself is drawn at AUTO_TICKS - 1 (see the test above);
        // the last of one tapped on at once, at TAP_GUARD_TICKS - 1.
        val jumps = ArrayList<String>()
        for (leftAt in listOf(EndingRules.AUTO_TICKS - 1, EndingRules.TAP_GUARD_TICKS - 1)) {
            for (panel in 0 until EndingRules.PANELS.size - 1) {
                pose.clear()
                c.begin(w, h)
                painter.draw(c.canvas, panel, -1, leftAt, w.toFloat(), h.toFloat(), false, owned)
                c.note()
                val at = pose.at.toFloatArray()
                val turns = pose.turns.toFloatArray()
                pose.clear()
                // The next frame: the first of the next panel, cross-fading in over this one.
                c.begin(w, h)
                painter.draw(c.canvas, panel + 1, panel, 0, w.toFloat(), h.toFloat(), false, owned)
                c.note()
                assertEquals("the fade frame draws panel $panel under the next", panel, painter.lastFrom)
                assertTrue("panel $panel is drawn first, whole", pose.at.size >= at.size && pose.turns.size >= turns.size)
                var moved = 0f
                for (i in at.indices) moved = max(moved, abs(pose.at[i] - at[i]) / u)
                var turned = 0f
                for (i in turns.indices) {
                    val d = abs(pose.turns[i] - turns[i]) % 360f
                    turned = max(turned, if (d > 180f) 360f - d else d)
                }
                // A tick moves a piece 0.04 units and turns a gear 0.4 degrees at most.
                if (moved > 0.1f || turned > 1f) {
                    var line = "panel $panel left at $leftAt ticks: on the first fade frame its pieces are $moved units away and turned $turned degrees"
                    if (panel == 1) line += " (hour hand ${turns.last()} -> ${pose.turns[turns.size - 1]} degrees)"
                    jumps += line
                }
            }
        }
        assertTrue("an outgoing panel is not drawn as it was when it left: $jumps", jumps.isEmpty())
    }
}
