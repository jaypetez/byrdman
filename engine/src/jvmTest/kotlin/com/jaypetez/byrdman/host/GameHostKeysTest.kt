package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.GameKey
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.FixedTextMeasurer
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Keyboards and controllers on the iOS app's host (#37), as the Swift shell calls it: a stage played by
 * keys, the touch buttons hidden while keys are used and back on a touch, a controller disconnecting
 * mid-run pausing it, and B and Esc as back on the menus.
 */
class GameHostKeysTest {
    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    private fun host(): GameHost = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true))).also {
        it.layout(2556, 1179, 3f)
    }

    private var now = 1_000_000_000L

    private fun frame(h: GameHost) {
        now += 16_666_667L
        h.frame(now)
    }

    private fun frames(h: GameHost, n: Int) = repeat(n) { frame(h) }

    private fun playing(h: GameHost) = (h.menu.screen as? Screen.Playing)?.takeIf { !it.paused } != null

    private fun paused(h: GameHost) = (h.menu.screen as? Screen.Playing)?.paused == true

    /** A key pressed for a few frames, then let go. */
    private fun tapKey(h: GameHost, key: GameKey, hold: Int = 3) {
        h.keyboardKey(key, down = true)
        frames(h, hold)
        h.keyboardKey(key, down = false)
        frame(h)
    }

    /** Plays on until the bird runs on the ground, not sliding (a slide only starts from there). */
    private fun grounded(h: GameHost) {
        var n = 0
        while (!(h.game.player.onGround && !h.game.player.sliding && h.game.phase == Phase.RUNNING)) {
            check(n++ < 600) { "never on the ground: ${h.game.phase}" }
            frame(h)
        }
    }

    /** Stage 1-1 started and running (its first tap given by a key). */
    private fun started(h: GameHost): GameHost {
        h.pressId("play")
        h.pressId("stage:1-1")
        frames(h, 5)
        tapKey(h, GameKey.SPACE)
        frames(h, 90)
        assertEquals(Phase.RUNNING, h.game.phase)
        return h
    }

    @Test
    fun aStagePlayedByKeysJumpsSlidesAndMovesOn() {
        val h = started(host())
        val t0 = h.ticks
        val jumps = h.jumpsSeen
        tapKey(h, GameKey.SPACE)
        frames(h, 60)
        tapKey(h, GameKey.W)
        frames(h, 60)
        h.controllerKey(0, GameKey.PAD_A, down = true)
        frames(h, 3)
        h.controllerKey(0, GameKey.PAD_A, down = false)
        frames(h, 60)
        assertTrue(h.jumpsSeen >= jumps + 3, "a jump each from Space, W and pad A: ${h.jumpsSeen - jumps}")
        val slides = h.slidesSeen
        grounded(h)
        tapKey(h, GameKey.DOWN)
        grounded(h)
        h.controllerStick(1, 0f, -1f)
        frames(h, 3)
        h.controllerStick(1, 0f, 0f)
        frames(h, 60)
        assertTrue(h.slidesSeen >= slides + 2, "a slide each from Down and a stick pulled down: ${h.slidesSeen - slides}")
        assertTrue(h.ticks > t0 && h.runsStarted == 1, "the same run went on")
    }

    @Test
    fun theTouchButtonsHideWhileKeysAreUsedAndComeBackOnATouch() {
        val h = started(host())
        // started() pressed Space: hidden already. A touch brings them back.
        assertTrue(h.touchButtonsHidden)
        h.touchDown(3L, 1200f, 900f, now / 1_000_000)
        h.touchUp(3L, 1200f, 900f)
        frame(h)
        assertFalse(h.touchButtonsHidden)
        assertTrue(h.renderer.buttonsDrawn > 0, "the pause button is drawn")
        // A key: hidden, and the frame draws none.
        tapKey(h, GameKey.RIGHT)
        assertTrue(h.touchButtonsHidden)
        assertEquals(0, h.renderer.buttonsDrawn)
        // A pushed stick hides them too; a stick at rest does not.
        h.touchDown(3L, 1200f, 900f, now / 1_000_000)
        h.touchUp(3L, 1200f, 900f)
        h.controllerStick(0, 0.1f, 0.1f)
        assertFalse(h.touchButtonsHidden)
        h.controllerStick(0, 0f, 0.9f)
        assertTrue(h.touchButtonsHidden)
        h.controllerStick(0, 0f, 0f)
        // Paused by Esc: the pause menu's buttons are drawn, hidden or not.
        tapKey(h, GameKey.ESCAPE)
        assertTrue(paused(h))
        frame(h)
        assertTrue(h.renderer.buttonsDrawn > 0, "the pause menu shows its buttons")
        // Esc again: the run resumes (its countdown), and the buttons hide again while unpaused.
        tapKey(h, GameKey.ESCAPE)
        assertFalse(paused(h))
        assertEquals(0, h.renderer.buttonsDrawn)
    }

    @Test
    fun aControllerDisconnectingMidRunPausesIt() {
        val h = started(host())
        h.controllerKey(2, GameKey.PAD_A, down = true)
        frames(h, 2)
        assertTrue(h.lastHeld, "pad A holds the jump")
        h.controllerLost(2)
        assertTrue(paused(h), "paused: ${h.menu.screen}")
        assertFalse(h.keys.isDown(GameKey.PAD_A), "its keys let go")
        assertFalse(h.touchButtonsHidden, "nothing is in use now")
        frame(h)
        assertTrue(h.renderer.buttonsDrawn > 0)
        // On the pause menu or the menus a disconnect changes nothing.
        h.controllerLost(2)
        assertTrue(paused(h))
        // Menu on another pad unpauses, as Start does on Android.
        h.controllerKey(0, GameKey.PAD_MENU, down = true)
        h.controllerKey(0, GameKey.PAD_MENU, down = false)
        assertFalse(paused(h))
        frames(h, 300)
        assertTrue(playing(h))
        h.keyboardLost()
        assertTrue(paused(h), "a keyboard dropping mid-run pauses it too")
    }

    @Test
    fun focusLossForgetsHeldKeysSoTheNextPressIsFresh() {
        val h = started(host())
        h.keyboardKey(GameKey.SPACE, down = true)
        frames(h, 2)
        assertTrue(h.lastHeld)
        h.pauseOnFocusLoss()
        assertFalse(h.keys.isDown(GameKey.SPACE), "a release may never come: forgotten")
        // Back, resumed: Space pressed again is a jump (its lost release would have kept it stuck).
        tapKey(h, GameKey.ESCAPE)
        frames(h, 300)
        assertTrue(playing(h) && h.menu.running)
        val jumps = h.jumpsSeen
        frames(h, 60)
        tapKey(h, GameKey.SPACE)
        frames(h, 30)
        assertTrue(h.jumpsSeen > jumps, "a fresh jump")
    }

    @Test
    fun onTheMenusBAndEscAreBackAndThePlayKeysDoNothing() {
        val h = host()
        frame(h)
        h.pressId("play")
        assertTrue(h.menu.screen is Screen.WorldMap)
        assertFalse(h.keyboardKey(GameKey.SPACE, down = true), "the menus stay touch-only")
        h.keyboardKey(GameKey.SPACE, down = false)
        assertTrue(h.menu.screen is Screen.WorldMap)
        h.controllerKey(0, GameKey.PAD_B, down = true)
        h.controllerKey(0, GameKey.PAD_B, down = false)
        assertEquals(Screen.Title, h.menu.screen, "B is back")
        h.pressId("play")
        h.keyboardKey(GameKey.ESCAPE, down = true)
        h.keyboardKey(GameKey.ESCAPE, down = false)
        assertEquals(Screen.Title, h.menu.screen, "Esc is back")
        // On the title neither goes anywhere (iOS has no system back to leave to).
        assertFalse(h.keyboardKey(GameKey.ESCAPE, down = true))
        h.keyboardKey(GameKey.ESCAPE, down = false)
        h.controllerKey(0, GameKey.PAD_B, down = true)
        assertEquals(Screen.Title, h.menu.screen)
    }
}
