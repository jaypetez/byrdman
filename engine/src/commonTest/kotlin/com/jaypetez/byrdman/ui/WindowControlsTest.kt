package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertSame
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * iPadOS 26's window controls (#157): a resizable window's close, minimise and full-screen buttons sit
 * over its top-left corner (top right in a right-to-left layout), where every menu's BACK and the title's
 * GOALS are. Given a stand-in for where the iOS app says they are, no button on any screen is under them;
 * with none, every layout is exactly as before.
 */
class WindowControlsTest {
    /** iPad windows in pixels at 2 px a point: the smallest, an 11-inch iPad, a short wide one. */
    private val windows = listOf(1280f to 960f, 2388f to 1668f, 2732f to 1200f)

    /** A stand-in for the controls: 86 x 38 points (generous) at the [left] or right top corner of a [w] px wide window. */
    private fun controls(w: Float, left: Boolean) =
        if (left) WindowControls(0f, 0f, 172f, 76f) else WindowControls(w - 172f, 0f, w, 76f)

    private fun overlaps(b: Button, l: Float, t: Float, r: Float, bottom: Float) = b.left < r && l < b.right && b.top < bottom && t < b.bottom

    @Test
    fun `no button on any screen is under the window controls - 157`() {
        var backs = 0
        var goals = 0
        val bad = ArrayList<String>()
        for (textSize in listOf(TextSize.NORMAL, TextSize.LARGEST)) for (entry in EveryScreen.all(textSize = textSize)) {
            for ((w, h) in windows) for (left in listOf(true, false)) {
                val bw = Viewport.gameWidth(w, h)
                val bh = Viewport.gameHeight(w, h)
                val bl = (w - bw) / 2f
                val bt = (h - bh) / 2f
                val c = controls(w, left)
                val m = entry.open()
                m.safe = c.clear(SafeArea.NONE, bl, bt, bw, bh)
                for (b in m.buttons(bw, bh)) {
                    if (b.id == "back") backs++
                    if (b.id == "goals") goals++
                    if (!m.safe.holds(b, bw, bh)) bad += "${entry.name} ${w.toInt()}x${h.toInt()} ${if (left) "left" else "right"}: ${b.id} outside the safe area ${m.safe} at $b"
                    if (overlaps(b, c.left - bl, c.top - bt, c.right - bl, c.bottom - bt)) {
                        bad += "${entry.name} ${w.toInt()}x${h.toInt()} ${if (left) "left" else "right"}: ${b.id} at $b"
                    }
                }
            }
        }
        assertTrue("BACK was checked", backs > 0)
        assertTrue("GOALS was checked", goals > 0)
        assertTrue("under the window controls:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun `without the change BACK and GOALS are under the controls - 157`() {
        // The case the fix is for: on the smallest window, the plain layout puts BACK and GOALS under the stand-in.
        val (w, h) = windows.first()
        val c = controls(w, left = true)
        val title = EveryScreen.menu()
        val map = EveryScreen.menu().apply { press("play") }
        val goals = title.buttons(w, h).first { it.id == "goals" }
        val back = map.buttons(w, h).first { it.id == "back" }
        assertTrue("$goals", overlaps(goals, c.left, c.top, c.right, c.bottom))
        assertTrue("$back", overlaps(back, c.left, c.top, c.right, c.bottom))
    }

    @Test
    fun `no controls change nothing - 157`() {
        val safe = SafeArea(left = 40f, top = 24f, right = 40f, bottom = 40f)
        assertSame(safe, WindowControls.NONE.clear(safe, 0f, 0f, 1280f, 960f))
        assertSame(safe, WindowControls(0f, 0f, 0f, 76f).clear(safe, 0f, 0f, 1280f, 960f))
        assertSame(SafeArea.NONE, WindowControls.NONE.clear(SafeArea.NONE, 0f, 0f, 1280f, 960f))
    }

    @Test
    fun `controls the bar above a tall window clears change nothing - 157`() {
        // A window taller than 4:3: the game's band starts 300 px down, below the controls.
        val w = 1600f
        val h = 1800f
        val bh = Viewport.gameHeight(w, h)
        val bt = (h - bh) / 2f
        assertTrue(bt > 76f)
        assertSame(SafeArea.NONE, controls(w, left = true).clear(SafeArea.NONE, 0f, bt, w, bh))
        // A wider than 21:9 window: the band starts right of controls at the top left.
        val ww = 3000f
        val wh = 800f
        val bw = Viewport.gameWidth(ww, wh)
        val bl = (ww - bw) / 2f
        assertTrue(bl > 172f)
        assertSame(SafeArea.NONE, controls(ww, left = true).clear(SafeArea.NONE, bl, 0f, bw, wh))
    }

    @Test
    fun `controls inside the band push the safe top below them only - 157`() {
        val safe = SafeArea(left = 10f, top = 20f, right = 30f, bottom = 40f)
        assertEquals(SafeArea(left = 10f, top = 76f, right = 30f, bottom = 40f), WindowControls(0f, 0f, 172f, 76f).clear(safe, 0f, 0f, 1280f, 960f))
        // A safe top already below them is kept.
        assertSame(safe, WindowControls(0f, 0f, 172f, 16f).clear(safe, 0f, 0f, 1280f, 960f))
        // A window shrunk below the minimum (the band laid out twice as big): the controls scale with it.
        assertEquals(152f, WindowControls(0f, 0f, 172f, 76f).clear(SafeArea.NONE, 0f, 0f, 1280f, 960f, bandScale = 0.5f).top, 0.001f)
    }
}
