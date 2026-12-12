package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.MissionKind
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.TextFit
import com.jaypetez.byrdman.ui.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The renamed worlds (#152) and boss (#139), drawn for real on a 16:9 and a 4:3 phone and a 16:10
 * and a 4:3 tablet: every world map title fits between the BACK button's margins at 7 units or
 * more (9 where it fits), and no text naming a renamed
 * world (badge cards, the paywall's world list, the bonus hint) is shrunk to fit. Frames are saved
 * to `frames/renames-*.png`.
 */
@RunWith(AndroidJUnit4::class)
class RenamesRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val screens = listOf(1920 to 1080, 1440 to 1080, 2560 to 1600, 2048 to 1536)
    private val renamed = listOf(1, 2, 5, 8, 9).map(Words::worldName)

    /** A menu with every stage up to [lastWorld] cleared, Full Flight owned or not. */
    private fun cleared(lastWorld: Int = 10, fullFlight: Boolean = true): Menu {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        for (s in Content.default.stages.filter { Progress.worldOf(it.id) <= lastWorld }) {
            m.progress.record(StageResult(s.id, 100, 0, 3, 3, 0, 0, 0))
        }
        m.setFullFlight(fullFlight)
        return m
    }

    /** Every world's map open. */
    private fun everything() = cleared()

    private fun draw(m: Menu, w: Int, h: Int, name: String): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), m)
        File(outDir, "renames-$name-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun Menu.tapOn(id: String, w: Int, h: Int) {
        val b = buttons(w.toFloat(), h.toFloat()).single { it.id == id }
        tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w.toFloat(), h.toFloat())
    }

    /**
     * Shrunk texts naming a renamed world, but for the map title, which may shrink (its own test).
     * Badge lines join a name with [Words.NO_BREAK] (`Words.badgeWorld`), so match on plain spaces.
     */
    private fun shrunkNames(texts: List<String> = renderer.shrunk): List<String> = texts.filter { raw ->
        val s = raw.replace(Words.NO_BREAK, ' ')
        renamed.any { s.contains(it, ignoreCase = true) } && renamed.none { s == it.uppercase() }
    }

    @Test
    fun aShrunkBadgeLineIsCaughtThoughItsNameDoesNotBreak() {
        val badge = "3 stars on all of ${Words.badgeWorld(1)}"
        assertTrue("the badge line keeps its name on one line: $badge", Words.NO_BREAK in badge)
        assertEquals(listOf(badge), shrunkNames(listOf(badge, Words.worldName(1).uppercase())))
    }

    @Test
    fun everyWorldMissionFitsItsCardUnshrunk() {
        // The world missions (launch batch 13) name their world: "Finish 3 stages in Buttercup Meadows".
        val missions = Goals.POOL.filter { it.kind == MissionKind.WORLD_STAGES }
        assertEquals(10, missions.size)
        for ((w, h) in screens) {
            val u = h / 100f
            val card = GoalsLayout.cells("missions", w.toFloat(), h.toFloat()).first()
            // #31: the pixel font draws whole steps, and 4.2 units rounds to the nearest one, which on a
            // 1080-pixel screen is 10% over the design's size: the line keeps to the step at or under 4.2
            // units ([PixelFont.atMost]), never smaller, in the room left of the coin.
            val size = com.jaypetez.byrdman.draw.PixelFont.atMost(renderer.MISSION_TEXT_SIZE * u)
            for (m in missions) {
                val line = m.text(m.goal)
                val room = renderer.missionTextRoom(card, "+${m.reward}", u)
                // As fitText judges it (#289): with fake bold's extra ink.
                val wide = TextFit.inked(renderer.menuTextWidth(line, size), size)
                assertTrue("\"$line\" on ${w}x$h: $wide px in $room", wide <= room)
            }
        }
    }

    @Test
    fun everyWorldTitleFitsAcrossTheScreen() {
        for ((w, h) in screens) {
            val m = everything()
            m.tapOn("play", w, h)
            // From the last world back to Training, page by page.
            while (true) {
                val world = (m.screen as Screen.WorldMap).world
                draw(m, w, h, "map-$world")
                val u = h / 100f
                // Clear of BACK on both sides (BACK ends 22 units in, and the title's caps reach up
                // into its rows), and still big: never under 7 units (the old 9, shrunk no more than
                // the 4:3 tablet needs for the longest name).
                val room = w - 2 * renderer.WORLD_TITLE_CLEAR * u
                val back = m.buttons(w.toFloat(), h.toFloat()).single { it.id == "back" }
                assertTrue("BACK ends inside the title's margin", back.right + u <= renderer.WORLD_TITLE_CLEAR * u + 0.01f)
                assertTrue(
                    "${Words.worldName(world)} on ${w}x$h: ${renderer.worldTitleWidth} px in $room",
                    renderer.worldTitleWidth in 1f..(room + u / 2), // text measures a few pixels off its scaled size
                )
                assertTrue("${Words.worldName(world)} on ${w}x$h at ${renderer.worldTitleSize} units", renderer.worldTitleSize >= 7f)
                if (m.buttons(w.toFloat(), h.toFloat()).none { it.id == "prevWorld" }) break
                m.tapOn("prevWorld", w, h)
            }
            assertEquals(Screen.WorldMap(0), m.screen)
        }
    }

    @Test
    fun noTextNamingARenamedWorldIsShrunk() {
        renderer.recordShrunk = true
        try {
            for ((w, h) in screens) {
                // Every achievements page.
                val m = everything()
                m.tapOn("goals", w, h)
                m.tapOn("goals:achievements", w, h)
                for (page in GoalsLayout.ACHIEVEMENT_PAGES.indices) {
                    renderer.shrunk.clear()
                    draw(m, w, h, "badges-$page")
                    assertEquals("badges page $page on ${w}x$h", emptyList<String>(), shrunkNames())
                    if (page < GoalsLayout.ACHIEVEMENT_PAGES.size - 1) m.tapOn(GoalsLayout.NEXT, w, h)
                }
                // The paywall's world list, for a player without Full Flight.
                val free = cleared(lastWorld = 2, fullFlight = false)
                free.press("remix")
                // The grown-up check comes first (#32): answered, the paywall.
                val q = (free.screen as Screen.ParentGate).question
                for (c in q.answer.toString()) free.press("gate:$c")
                free.press("gate:ok")
                assertTrue("the paywall: ${free.screen}", free.screen is Screen.Paywall)
                renderer.shrunk.clear()
                draw(free, w, h, "paywall")
                assertEquals("paywall on ${w}x$h", emptyList<String>(), shrunkNames())
                // World 1's map with its locked bonus card and its hint.
                val fresh = cleared(lastWorld = 0)
                fresh.tapOn("play", w, h)
                while ((fresh.screen as Screen.WorldMap).world < 1) fresh.tapOn("nextWorld", w, h)
                assertEquals(Screen.WorldMap(1), fresh.screen)
                renderer.shrunk.clear()
                draw(fresh, w, h, "bonus-hint")
                assertEquals("bonus hint on ${w}x$h", emptyList<String>(), shrunkNames())
            }
        } finally {
            renderer.recordShrunk = false
        }
    }
}
