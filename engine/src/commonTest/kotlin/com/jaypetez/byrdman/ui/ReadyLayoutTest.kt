package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * The start screen's title and controls panel fit every landscape phone: on screen, under the
 * HUD and the pause and skip buttons, clear of the bird, with every row inside the panel and
 * text bigger than the old two lines (8 art pixels, about 3% of the height).
 */
class ReadyLayoutTest {
    /** A generous stand-in for bold text: every character 0.62 of the text size wide. */
    private val measure: (String) -> Float = { it.length * 0.62f }

    private val screens = listOf(
        1920f to 1080f, 2400f to 1080f, 3200f to 1440f, 1280f to 720f, 960f to 540f,
        854f to 480f, 800f to 480f, 1024f to 768f, 1280f to 960f, 640f to 480f,
    )

    private fun overlaps(a: Button, b: Button) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    private fun playingButtons(w: Float, h: Float): List<Button> =
        Menu(Content.default, Progress()).apply { press("stage:0-1"); tutorialOn = true }.buttons(w, h)

    @Test
    fun fitsEveryScreenClearOfTheHudAndTheBird() {
        for ((w, h) in screens) for (left in listOf(false, true)) {
            val r = ReadyLayout.layout(w, h, left, measure)
            val u = h / 100f
            val what = "${w.toInt()}x${h.toInt()}${if (left) " left-handed" else ""}"
            for (b in listOf(r.title, r.panel)) {
                assertTrue("$what: ${b.id} on screen ($b)", b.left >= 0f && b.top >= 0f && b.right <= w && b.bottom <= h)
                assertTrue("$what: ${b.id} below the HUD", b.top >= ReadyLayout.hudBottom(h))
                for (button in playingButtons(w, h)) assertTrue("$what: ${b.id} clear of ${button.id}", !overlaps(b, button))
            }
            assertTrue("$what: the panel is under the title", r.panel.top >= r.title.bottom)
            assertTrue("$what: the panel is right of the bird", r.panel.left >= ReadyLayout.birdRight(h))
            assertTrue("$what: the outline is on screen too", r.panel.left - r.outline / 2 >= 0f && r.panel.bottom + r.outline / 2 <= h)
            assertTrue("$what: readable text (${r.textSize / u}% of the height)", r.textSize >= 4f * u)
            assertTrue("$what: a big title", r.titleSize >= 9f * u)
            assertEquals(Gesture.entries, r.rows.map { it.gesture })

            var lastBottom = r.panel.top
            for (row in r.rows) {
                val icon = row.icon
                assertEquals("$what: square icon", icon.right - icon.left, icon.bottom - icon.top, 0.01f)
                assertTrue("$what: ${row.gesture} icon inside the panel", icon.left > r.panel.left && icon.top >= r.panel.top && icon.bottom <= r.panel.bottom)
                assertTrue("$what: ${row.gesture} rows in order", icon.top >= lastBottom)
                lastBottom = icon.bottom
                assertTrue("$what: ${row.gesture} text right of its icon", row.textX > icon.right)
                val textRight = row.textX + measure(row.label) * r.textSize
                assertTrue("$what: ${row.gesture} text inside the panel", textRight < r.panel.right)
                assertTrue("$what: ${row.gesture} text beside its icon", row.baseline > icon.top && row.baseline - r.textSize * 0.74f < icon.bottom)
            }
            assertTrue("$what: footer under the rows", r.footerBaseline - r.footerSize * 0.74f >= lastBottom)
            assertTrue("$what: footer inside the panel", r.footerBaseline < r.panel.bottom)
            assertTrue("$what: footer fits across", measure(ReadyLayout.FOOTER) * r.footerSize < r.panel.right - r.panel.left)
            val titleW = measure(ReadyLayout.TITLE) * r.titleSize
            assertEquals("$what: title box fits its text", titleW, r.title.right - r.title.left, 0.5f)
        }
    }

    @Test
    fun wideScreensKeepFullSizeAndCentreThePanel() {
        val r = ReadyLayout.layout(2400f, 1080f, false, measure)
        assertEquals(4.6f * 10.8f, r.textSize, 0.01f)
        assertEquals(1200f, (r.panel.left + r.panel.right) / 2, 0.5f)
        assertEquals(1200f, (r.title.left + r.title.right) / 2, 0.5f)
        // Narrower, the panel moves right to keep clear of the bird, and the title stays over it.
        val narrow = ReadyLayout.layout(1280f, 960f, false, measure)
        assertTrue(narrow.panel.left >= ReadyLayout.birdRight(960f))
        assertEquals((narrow.panel.left + narrow.panel.right) / 2, (narrow.title.left + narrow.title.right) / 2, 0.5f)
    }

    /**
     * A goal toast shown while a stage waits for its first tap (say, a mission finished just
     * before RETRY) keeps clear of the BYRDMAN title and the controls panel, at any width.
     */
    @Test
    fun toastsKeepClearOfTheStartScreen() {
        for ((w, h) in screens) for (left in listOf(false, true)) {
            val u = h / 100f
            val r = ReadyLayout.layout(w, h, left, measure)
            val menu = Menu(Content.default, Progress()).apply { press("stage:0-1") }
            assertTrue(menu.screen is Screen.Playing)
            for (tutorial in listOf(false, true)) {
                menu.tutorialOn = tutorial
                for (toastW in listOf(30 * u, 60 * u, w)) {
                    val t = GoalsLayout.toastBox(GoalsLayout.toastAvoids(menu, w, h, r), w, h, toastW, playing = true)
                    val what = "${w.toInt()}x${h.toInt()}${if (left) " left-handed" else ""} toast ${toastW.toInt()} wide"
                    assertTrue("$what: clear of the title ($t vs ${r.title})", !overlaps(t, r.title))
                    assertTrue("$what: clear of the panel ($t vs ${r.panel})", !overlaps(t, r.panel))
                    assertTrue("$what: on screen", t.top >= 0f && t.bottom <= h)
                }
            }
        }
        // Not on the start screen, nothing extra is avoided.
        val title = Menu(Content.default, Progress())
        val r = ReadyLayout.layout(1920f, 1080f, false, measure)
        assertEquals(GoalsLayout.toastAvoids(title, 1920f, 1080f), GoalsLayout.toastAvoids(title, 1920f, 1080f, r))
    }

    @Test
    fun cacheKeepsTheLayoutUntilTheScreenOrHandChanges() {
        var measured = 0
        val cache = ReadyLayout.Cache { measured++; measure(it) }
        val a = cache.get(1920f, 1080f, false)
        val calls = measured
        assertTrue(calls > 0)
        assertTrue("same key: same layout", a === cache.get(1920f, 1080f, false))
        assertEquals("nothing measured again", calls, measured)
        val b = cache.get(1920f, 1080f, true)
        assertTrue("other hand: a new layout", b !== a)
        assertEquals("Swipe left to throw a seed", b.rows.last().label)
        val c = cache.get(854f, 480f, true)
        assertTrue("other size: a new layout", c !== b)
        assertEquals(ReadyLayout.layout(854f, 480f, true, measure), c)
        assertTrue(c === cache.get(854f, 480f, true))
    }

    @Test
    fun leftHandedThrowSaysLeft() {
        assertEquals("Swipe right to throw a seed", ReadyLayout.label(Gesture.SWIPE_FORWARD, leftHanded = false))
        assertEquals("Swipe left to throw a seed", ReadyLayout.label(Gesture.SWIPE_FORWARD, leftHanded = true))
        for (g in Gesture.entries - Gesture.SWIPE_FORWARD) assertEquals(ReadyLayout.label(g, false), ReadyLayout.label(g, true))
        val rows = ReadyLayout.layout(1920f, 1080f, true, measure).rows
        assertEquals("Swipe left to throw a seed", rows.single { it.gesture == Gesture.SWIPE_FORWARD }.label)
    }
}
