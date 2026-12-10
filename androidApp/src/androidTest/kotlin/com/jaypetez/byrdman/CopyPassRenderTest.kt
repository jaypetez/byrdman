package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Assist
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.datetime.LocalDate

/**
 * The launch copy pass (batch 12), drawn for real: nothing of the run prints through the pause
 * menu (#183), assisted Endless says why it set no best (#185), and the Goals EVENT calendar and
 * the info rows are drawn as text, not as buttons (#200).
 */
@RunWith(AndroidJUnit4::class)
class CopyPassRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))

    /** An Endless run played with no input until it ends. */
    private fun endlessOver(assist: Assist = Assist.NONE): Game {
        val g = Game.endless(7L, assist = assist)
        g.step(Input.JUMP)
        var n = 0
        while (g.phase != Phase.GAME_OVER && n++ < 60 * 120) g.step(Input.NONE)
        assertEquals(Phase.GAME_OVER, g.phase)
        return g
    }

    private fun draw(g: Game, paused: Boolean) {
        renderer.paused = paused
        renderer.draw(canvas, g, demo = false)
    }

    @Test
    fun gameOverIsNotDrawnUnderThePauseMenu_183() {
        val g = endlessOver()
        renderer.reset()
        draw(g, paused = false)
        assertTrue("GAME OVER drawn", renderer.bannerDrawn)
        assertEquals(Words.endlessOver(g.score, g.best, assisted = false), renderer.gameOverLinesDrawn)
        draw(g, paused = true)
        assertFalse("no GAME OVER under the pause menu", renderer.bannerDrawn)
        assertTrue(renderer.gameOverLinesDrawn.isEmpty())
    }

    @Test
    fun theCreditsRollIsNotDrawnUnderThePauseMenu_183() {
        val g = Game.stage(Credits.STAGE_ID)
        val bot = Autopilot()
        g.step(Input.JUMP)
        repeat(120) { g.step(bot.decide(g)) }
        assertEquals(Phase.RUNNING, g.phase)
        renderer.reset()
        draw(g, paused = false)
        assertTrue("the roll is drawn while flying", renderer.creditsLinesDrawn > 0)
        draw(g, paused = true)
        assertEquals("no credits line under the pause menu", 0, renderer.creditsLinesDrawn)
    }

    @Test
    fun assistedEndlessGameOverSaysNoRecord_185() {
        val g = endlessOver(Assist(extraHearts = 1))
        renderer.reset()
        draw(g, paused = false)
        assertTrue("${renderer.gameOverLinesDrawn}", Words.ASSISTED_NO_RECORD in renderer.gameOverLinesDrawn)
        val plain = endlessOver()
        draw(plain, paused = false)
        assertFalse("${renderer.gameOverLinesDrawn}", Words.ASSISTED_NO_RECORD in renderer.gameOverLinesDrawn)
    }

    @Test
    fun theEventCalendarIsOnePanelAndMissionsAreCards_200() {
        // Halloween is on: everyone sees the mission cards (events are free since #155), with or
        // without Full Flight. Between events, the calendar is one text panel.
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true)) { LocalDate(2026, 10, 20) }
        m.press("goals")
        m.press("goals:event")
        assertEquals(Screen.Goals("event"), m.screen)
        for (owned in listOf(false, true)) {
            m.setFullFlight(owned)
            renderer.drawMenu(canvas, m)
            assertFalse("Full Flight $owned: the mission cards", renderer.eventCalendarDrawn)
        }
        val between = Menu(Content.default, Progress(), Settings(tutorialDone = true)) { LocalDate(2026, 11, 20) }
        between.press("goals")
        between.press("goals:event")
        renderer.drawMenu(canvas, between)
        assertTrue("between events: the calendar panel", renderer.eventCalendarDrawn)
    }

    @Test
    fun infoRowsAreDrawnAsText_200() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        m.press("settings")
        for ((tab, rows) in listOf("assist" to 1, "about" to 1, "audio" to 0)) {
            m.press("tab:$tab")
            assertEquals(tab, (m.screen as Screen.Settings).tab)
            renderer.drawMenu(canvas, m)
            assertEquals("info rows drawn as text on $tab", rows, renderer.infoRowsDrawn)
        }
    }
}
