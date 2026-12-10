package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** Batch 15 (#189): the ending's panels guard against stray taps, cue a tap, go on by themselves, and SKIP stays small. */
class EndingPacingTest {
    private val content = Content.default
    private val w = 1920f
    private val h = 1080f
    private val finalStage: String = requireNotNull(Progress.finalStageOf(content.stages))

    private fun clear(id: String) = StageResult(id, 1000, 0, 0, 3, 1, 0, 0)

    /** A first clear of the last boss, its results' CONTINUE pressed: the first panel is up. */
    private fun onTheFirstPanel(): Menu {
        val p = Progress().also { p -> for (s in content.stages) if (s.id != finalStage) p.record(clear(s.id)) }
        val m = Menu(content, p)
        m.finished(clear(finalStage))
        m.press("continue")
        assertEquals(Screen.Ending(0, EndingRules.Then.CREDITS), m.screen)
        return m
    }

    private fun Menu.tapMiddle() = tap(w / 2, h / 2, w, h)

    @Test
    fun `a tap in a panel's first second doesn't go on a tap after it does`() {
        val m = onTheFirstPanel()
        // Taps still coming from the fight, the moment the panel is up and just before the second ends.
        m.tapMiddle()
        assertEquals(0, (m.screen as Screen.Ending).step)
        m.tick(EndingRules.TAP_GUARD_TICKS - 1)
        m.tapMiddle()
        assertEquals("still the first panel", 0, (m.screen as Screen.Ending).step)
        m.tick(1)
        m.tapMiddle()
        assertEquals("a second in: on to the next", 1, (m.screen as Screen.Ending).step)
        // The guard starts again with each panel.
        m.tapMiddle()
        assertEquals(1, (m.screen as Screen.Ending).step)
        assertEquals(0L, m.endingPanelTicks)
    }

    @Test
    fun `the tap cue shows after three seconds of a panel`() {
        val m = onTheFirstPanel()
        assertFalse(EndingRules.cueShows(m.endingPanelTicks))
        m.tick(EndingRules.CUE_TICKS - 1)
        assertFalse(EndingRules.cueShows(m.endingPanelTicks))
        m.tick(1)
        assertTrue("3 s in", EndingRules.cueShows(m.endingPanelTicks))
        assertEquals(180, EndingRules.CUE_TICKS)
    }

    @Test
    fun `the story panels go on by themselves after eight seconds and the gold panel waits for a tap`() {
        val m = onTheFirstPanel()
        for (step in 0 until EndingRules.PANELS.size - 1) {
            assertEquals(step, (m.screen as Screen.Ending).step)
            m.tick(EndingRules.AUTO_TICKS - 1)
            assertEquals("not yet", step, (m.screen as Screen.Ending).step)
            m.tick(1)
        }
        assertEquals("the gold Byrdman", EndingRules.PANELS.size - 1, (m.screen as Screen.Ending).step)
        m.tick(EndingRules.AUTO_TICKS * 10)
        assertEquals("waits: the credits flight is a game, started only by a tap", EndingRules.PANELS.size - 1, (m.screen as Screen.Ending).step)
        m.tapMiddle()
        assertEquals(Screen.Playing(Credits.STAGE_ID), m.screen)
        assertEquals(480, EndingRules.AUTO_TICKS)
    }

    @Test
    fun `SKIP is a small button in the corner not the screen's main control`() {
        val m = onTheFirstPanel()
        val u = h / 100f
        val skip = m.buttons(w, h).first { it.id == Menu.ENDING_SKIP }
        val wide = (skip.right - skip.left) / u
        val tall = (skip.bottom - skip.top) / u
        assertTrue("$wide x $tall units", wide <= 16f && tall <= 8f)
        // Still big enough to hit (7 units is about a fingertip on a phone held sideways).
        assertTrue(tall >= 7f && wide >= 12f)
        assertTrue("top right", skip.left > w / 2 && skip.top < h / 4)
    }
}
