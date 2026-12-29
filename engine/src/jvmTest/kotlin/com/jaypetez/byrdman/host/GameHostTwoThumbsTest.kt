package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.GameKey
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two thumbs on the iOS app's host: when the followed one lifts, the other is followed from where it is,
 * so its next tiny move is not a swipe (as Android's GameView does).
 */
class GameHostTwoThumbsTest {
    private var now = 1_000_000_000L

    private fun frames(h: GameHost, n: Int) = repeat(n) {
        now += 16_666_667L
        h.frame(now)
    }

    private val ms get() = now / 1_000_000

    /** Stage 1-1 running, thumb 1 at (400, 700) holding a jump, thumb 2 put down at ([x2], [y2]) for the double jump. */
    private fun twoThumbs(x2: Float, y2: Float): GameHost {
        val h = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true)))
        h.layout(2556, 1179, 3f)
        h.pressId("play")
        h.pressId("stage:1-1")
        frames(h, 5)
        h.keyboardKey(GameKey.SPACE, down = true)
        frames(h, 3)
        h.keyboardKey(GameKey.SPACE, down = false)
        frames(h, 90)
        assertEquals(Phase.RUNNING, h.game.phase)
        val jumps = h.jumpsSeen
        h.touchDown(1L, 400f, 700f, ms)
        frames(h, 10)
        assertTrue(h.lastHeld, "thumb 1 holds a jump")
        h.touchDown(2L, x2, y2, ms)
        frames(h, 5)
        assertEquals(jumps + 2, h.jumpsSeen, "a jump and a double jump")
        assertNothingSwiped(h, "before any lift")
        return h
    }

    private fun assertNothingSwiped(h: GameHost, at: String) =
        assertEquals("throws=0 slides=0 held=true", "throws=${h.throwsSeen} slides=${h.slidesSeen} held=${h.lastHeld}", at)

    @Test
    fun controlTheOtherThumbStaysStill() {
        val h = twoThumbs(2100f, 700f)
        h.touchUp(1L, 400f, 700f)
        frames(h, 5)
        assertNothingSwiped(h, "thumb 1 lifted, thumb 2 still")
    }

    @Test
    fun controlAOnePixelMoveWithNoLift() {
        val h = twoThumbs(2100f, 700f)
        h.touchMove(1L, 401f, 700f, ms)
        h.touchMove(2L, 2101f, 700f, ms)
        frames(h, 5)
        assertNothingSwiped(h, "both moved 1 px, both down")
    }

    @Test
    fun theOtherThumbMovingOnePixelAfterTheLiftIsNotAThrow() {
        val h = twoThumbs(2100f, 700f)
        h.touchUp(1L, 400f, 700f)
        frames(h, 2)
        assertNothingSwiped(h, "thumb 1 lifted")
        h.touchMove(2L, 2101f, 700f, ms)
        frames(h, 2)
        assertNothingSwiped(h, "thumb 2 moved 1 px")
    }

    @Test
    fun aLowerThumbMovingOnePixelAfterTheLiftDoesNotLetGoOfTheJump() {
        val h = twoThumbs(400f, 1000f)
        h.touchUp(1L, 400f, 700f)
        frames(h, 2)
        assertNothingSwiped(h, "thumb 1 lifted")
        h.touchMove(2L, 400f, 1001f, ms)
        frames(h, 2)
        assertNothingSwiped(h, "thumb 2 moved 1 px")
    }

    @Test
    fun theOtherThumbMovingOnePixelAfterACancelIsNotAThrow() {
        val h = twoThumbs(2100f, 700f)
        h.touchCancel(1L)
        frames(h, 2)
        h.touchMove(2L, 2101f, 700f, ms)
        frames(h, 2)
        assertNothingSwiped(h, "thumb 1 cancelled, thumb 2 moved 1 px")
    }

    @Test
    fun theOtherThumbCanSwipeAfterACancel() {
        val h = twoThumbs(2100f, 700f)
        h.touchCancel(1L)
        frames(h, 2)
        h.touchMove(2L, 2500f, 700f, ms)
        frames(h, 2)
        assertEquals(1, h.throwsSeen)
    }

    @Test
    fun theOtherThumbIsFollowedFromWhereItMovedTo() {
        val h = twoThumbs(1500f, 700f)
        h.touchMove(2L, 2100f, 700f, ms)
        h.touchUp(1L, 400f, 700f)
        h.touchMove(2L, 2101f, 700f, ms)
        frames(h, 2)
        assertNothingSwiped(h, "thumb 2 had moved before thumb 1 lifted")
    }
}
