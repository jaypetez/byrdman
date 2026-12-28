package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.SafeArea
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.WindowControls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The window controls (#157) as the iOS app hands them to the host: the menus and the HUD lay out below
 * them while they reach into the game's band, the layout follows when only they change, and without them
 * the layout is the one it always was.
 */
class GameHostWindowControlsTest {
    private fun host() = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true)))

    /** 86 x 38 points at 2 px a point, at the window's top left. */
    private val controls = WindowControls(0f, 0f, 172f, 76f)

    @Test
    fun theMenusAndTheHudLayOutBelowTheControls() {
        val h = host()
        h.layout(1280, 960, 2f, controls = controls)
        assertEquals(SafeArea(top = 76f), h.menu.safe)
        assertEquals(h.menu.safe, h.renderer.safe)
        h.pressId("play")
        val back = h.menu.buttons(h.bandWidth, h.bandHeight).first { it.id == "back" }
        assertTrue(back.top >= 76f, "$back")
    }

    @Test
    fun theLayoutFollowsWhenOnlyTheControlsChange() {
        val h = host()
        h.layout(1280, 960, 2f)
        assertEquals(SafeArea.NONE, h.menu.safe)
        h.layout(1280, 960, 2f, controls = controls)
        assertEquals(76f, h.menu.safe.top)
        h.layout(1280, 960, 2f)
        assertEquals(SafeArea.NONE, h.menu.safe)
    }

    @Test
    fun withoutControlsTheSafeAreaIsTheSystems() {
        val plain = host().also { it.layout(2388, 1668, 2f, 0f, 48f, 0f, 40f) }
        val none = host().also { it.layout(2388, 1668, 2f, 0f, 48f, 0f, 40f, WindowControls.NONE) }
        assertEquals(SafeArea(top = 48f, bottom = 40f), plain.menu.safe)
        assertEquals(plain.menu.safe, none.menu.safe)
        // The system's own top inset already clears controls shorter than it.
        val short = host().also { it.layout(2388, 1668, 2f, 0f, 48f, 0f, 40f, WindowControls(0f, 0f, 172f, 40f)) }
        assertEquals(plain.menu.safe, short.menu.safe)
    }

    @Test
    fun aTallWindowsBarAboveTheGameAlreadyClearsThem() {
        val h = host()
        h.layout(1600, 1800, 2f, controls = controls)
        assertTrue(h.bandTop > 76f)
        assertEquals(SafeArea.NONE, h.menu.safe)
    }
}
