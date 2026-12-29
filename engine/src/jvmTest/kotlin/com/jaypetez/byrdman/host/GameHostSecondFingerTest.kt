package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Settings
import kotlin.test.Test
import kotlin.test.assertEquals

/** The iOS app's host, touched as the Swift shell does: a second finger held while a swiped finger rests. */
class GameHostSecondFingerTest {
    private var now = 1_000_000_000L

    private fun frame(h: GameHost) {
        now += 16_666_667L
        h.frame(now)
    }

    private fun ms() = now / 1_000_000

    private fun heldBySecondFinger(swipe: Boolean, then: (GameHost) -> Unit = {}): List<Boolean> {
        val h = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true)))
        h.layout(2556, 1179, 3f)
        h.pressId("play")
        h.pressId("stage:1-1")
        repeat(5) { frame(h) }
        h.touchDown(1L, 1200f, 900f, ms())
        h.touchUp(1L, 1200f, 900f)
        repeat(90) { frame(h) }
        assertEquals(Phase.RUNNING, h.game.phase)
        h.touchDown(1L, 1200f, 700f, ms())
        if (swipe) h.touchMove(1L, 1600f, 700f, ms())
        repeat(6) { frame(h) }
        assertEquals(!swipe, h.lastHeld, "a still finger holds a jump, a swiped one does not")
        h.touchDown(2L, 600f, 700f, ms())
        repeat(2) { frame(h) } // past the released tick a second press starts with
        return List(4) { frame(h); h.lastHeld }.also { then(h) }
    }

    @Test
    fun controlASecondFingerBesideAStillFingerStaysHeld() = assertEquals(List(4) { true }, heldBySecondFinger(swipe = false))

    @Test
    fun aSecondFingerBesideASwipedFingerStaysHeld() = assertEquals(List(4) { true }, heldBySecondFinger(swipe = true))

    @Test
    fun theSecondFingerLiftingLetsGoWhileTheSwipedFingerRests() {
        val held = heldBySecondFinger(swipe = true) { h ->
            h.touchUp(2L, 600f, 700f)
            repeat(2) { frame(h) }
            assertEquals(false, h.lastHeld, "finger 2 lifted, finger 1 resting")
        }
        assertEquals(List(4) { true }, held)
    }
}
