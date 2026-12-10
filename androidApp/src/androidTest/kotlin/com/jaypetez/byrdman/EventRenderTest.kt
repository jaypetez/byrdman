package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.EventDecor
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.ui.EventKey
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.MissionKind
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.SeasonEvent
import com.jaypetez.byrdman.ui.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlinx.datetime.LocalDate
import kotlin.math.floor

/**
 * Seasonal event decorations (batch 34), drawn with a date injected for each event: the title's
 * decorations and banner, a stage with its decorations, the switch off, reduced motion, that no
 * decoration sits where a hazard or pickup could be or wears their colours, and that drawing them
 * never changes the game. Frames go to `frames/` (app files dir) for a person to look at.
 */
@RunWith(AndroidJUnit4::class)
class EventRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val w = 1920
    private val h = 1080

    private val dates = mapOf(
        SeasonEvent.HALLOWEEN to LocalDate(2026, 10, 20),
        SeasonEvent.WINTER to LocalDate(2026, 12, 24),
        SeasonEvent.SPRING to LocalDate(2027, 4, 1),
        SeasonEvent.SUMMER to LocalDate(2027, 7, 1),
        // #154: the four new events.
        SeasonEvent.SNOW_DAY to LocalDate(2027, 2, 10),
        SeasonEvent.BIRDWATCH to LocalDate(2027, 5, 1),
        SeasonEvent.AUTUMN to LocalDate(2027, 9, 25),
        SeasonEvent.BIRTHDAY to com.jaypetez.byrdman.ui.Launch.BIRTHDAY.atYear(2027).let { com.jaypetez.byrdman.ui.Dates.ofEpochDay(it.toEpochDays() + 3) },
    )

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun menuShot(menu: Menu, name: String?): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), menu)
        if (name != null) save(bmp, name)
        return bmp
    }

    private fun gameShot(g: Game, name: String?): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, false)
        if (name != null) save(bmp, name)
        return bmp
    }

    private fun colours(b: Bitmap, l: Int, t: Int, r: Int, bt: Int): Int {
        val seen = HashSet<Int>()
        for (y in t until bt step 3) for (x in l until r step 3) seen += b.getPixel(x, y)
        return seen.size
    }

    private fun menu(e: SeasonEvent, settings: Settings = Settings(tutorialDone = true), p: Progress = Progress.decode("v=6;1-1=3;wallet=300")) =
        Menu(Content.default, p, settings) { dates.getValue(e) }

    private fun stage(): Game {
        val g = Game.stage("1-1")
        val bot = Autopilot()
        repeat(420) { g.step(bot.decide(g)) }
        return g
    }

    @Test
    fun eachEventDecoratesTheTitleAndShowsItsBanner_noneWithTheSwitchOff() {
        for (e in SeasonEvent.entries) {
            val m = menu(e)
            val on = menuShot(m, "event-${e.id}-title")
            assertTrue("${e.id}: decorations drawn", renderer.decorDrawn > EventDecor.SKY_COUNT)
            val card = Menu.eventCard(w.toFloat(), h.toFloat())
            assertTrue("${e.id}: the banner is there", m.buttons(w.toFloat(), h.toFloat()).any { it.id == "event" })
            assertTrue("${e.id}: the banner has text", colours(on, card.left.toInt(), card.top.toInt(), card.right.toInt(), card.bottom.toInt()) > 4)

            val off = menu(e, Settings(tutorialDone = true, eventDecor = false))
            val plain = menuShot(off, "event-${e.id}-title-off")
            assertEquals("${e.id}: no decorations with the switch off", 0, renderer.decorDrawn)
            assertTrue("${e.id}: the banner stays (it leads to the missions)", colours(plain, card.left.toInt(), card.top.toInt(), card.right.toInt(), card.bottom.toInt()) > 4)
            assertFalse("${e.id}: on and off differ", on.sameAs(plain))
        }
        // Between events: nothing at all.
        val none = Menu(Content.default, Progress(), Settings(tutorialDone = true)) { LocalDate(2027, 5, 20) }
        menuShot(none, null)
        assertEquals(0, renderer.decorDrawn)
        assertTrue(none.buttons(w.toFloat(), h.toFloat()).none { it.id == "event" })
    }

    /**
     * Every pixel the decorations change in a stage is in the sky band at the top or inside a
     * plain solid tile (never in the open air where coins, critters and hazards are), and none
     * in the ground wears a hazard's or pickup's colour.
     */
    @Test
    fun stageDecorationsSitOnlyInTheGroundAndTheTopSky_andLookNothingLikeHazards() {
        val g = stage()
        for (e in SeasonEvent.entries) {
            renderer.eventDecor = true
            renderer.event = e
            val on = gameShot(g, "event-${e.id}-stage")
            assertTrue("${e.id}: decorations drawn in the stage", renderer.decorDrawn > EventDecor.SKY_COUNT)
            renderer.eventDecor = false
            val off = gameShot(g, null)
            assertEquals("${e.id}: none with the switch off", 0, renderer.decorDrawn)
            val scale = h / (Config.VIEW_ROWS * Config.TILE)
            val camX = floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale
            var changed = 0
            var inGround = 0
            for (y in 0 until h step 2) for (x in 0 until w step 2) {
                val a = on.getPixel(x, y)
                if (a == off.getPixel(x, y)) continue
                changed++
                if (y < EventDecor.SKY_BAND * h) continue
                // Inside a solid tile (a pixel's slack for the edges of scaled art).
                val solid = listOf(-1, 0, 1).any { dx -> listOf(-1, 0, 1).any { dy ->
                    val wx = (x + dx) / scale + camX
                    val wy = (h - y + dy) / scale
                    g.tileAt(floor(wx / Config.TILE).toInt(), floor(wy / Config.TILE).toInt()) == Tile.SOLID }
                }
                assertTrue("${e.id}: a decoration pixel at $x,$y is not inside the ground", solid)
                assertFalse("${e.id}: %06x at $x,$y looks like a hazard or pickup".format(a and 0xFFFFFF), EventDecor.hazardLike(a))
                inGround++
            }
            assertTrue("${e.id}: decorations changed the frame", changed > 50)
            assertTrue("${e.id}: some in the ground", inGround > 20)
        }
        renderer.event = null
        renderer.eventDecor = true
    }

    @Test
    fun reducedMotionHoldsTheDecorationsStill() {
        val m = menu(SeasonEvent.HALLOWEEN)
        renderer.reducedMotion = true
        val a = menuShot(m, null)
        repeat(90) { renderer.onMenuTick() }
        val b = menuShot(m, "event-halloween-title-reduced-motion")
        assertTrue("still with reduced motion", a.sameAs(b))
        // The check bites: with motion, the bats fly on.
        renderer.reducedMotion = false
        val c = menuShot(m, null)
        repeat(90) { renderer.onMenuTick() }
        assertFalse("moving without it", c.sameAs(menuShot(m, null)))
        // In a stage too: the same game frame at two draw ticks only differs in the winter lights' twinkle without it.
        renderer.reducedMotion = true
        renderer.event = SeasonEvent.WINTER
        val g = stage()
        val s1 = gameShot(g, null)
        assertTrue(s1.sameAs(gameShot(g, null)))
        renderer.event = null
        renderer.reducedMotion = false
    }

    @Test
    fun drawingDecorationsNeverChangesTheGame() {
        val plain = Game.stage("1-2")
        val decorated = Game.stage("1-2")
        val bot1 = Autopilot()
        val bot2 = Autopilot()
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        renderer.event = SeasonEvent.SPRING
        renderer.eventDecor = true
        repeat(900) {
            plain.step(bot1.decide(plain))
            decorated.step(bot2.decide(decorated))
            renderer.onTick(decorated)
            renderer.draw(Canvas(bmp), decorated, false)
        }
        renderer.event = null
        assertEquals(plain.fingerprint(), decorated.fingerprint())
    }

    @Test
    fun eventHatsAndMissionsScreens() {
        val p = Progress.decode("v=6;1-1=3;wallet=300")
        val k = EventKey(SeasonEvent.HALLOWEEN, 2026)
        p.events.observe(k)
        p.events.bump(k, MissionKind.STAGES, 3)
        p.events.bump(k, MissionKind.DEFEATS, 15)
        p.events.bump(k, MissionKind.COINS, 150)
        for (e in SeasonEvent.entries.drop(1)) {
            val key = EventKey(e, 2027)
            p.events.observe(key)
            for (mm in e.missions) p.events.bump(key, mm.kind, mm.goal)
        }
        p.events.observe(k)
        assertEquals(SeasonEvent.entries.size, p.events.hats.size)
        val m = menu(SeasonEvent.HALLOWEEN, p = p)
        m.press("shop")
        m.press("shop:event")
        m.press("item:witch")
        m.press("shopAction")
        assertEquals("witch", p.wardrobe.outfit.hat)
        menuShot(m, "event-hats-shop")
        m.back()
        menuShot(m, "event-title-witch-hat")
        m.press("event")
        menuShot(m, "event-goals-tab")
        val fresh = menu(SeasonEvent.SPRING, p = Progress.decode("v=6;1-1=3"))
        fresh.press("shop")
        fresh.press("shop:event")
        menuShot(fresh, "event-hats-shop-unearned")
        val between = Menu(Content.default, Progress(), Settings(tutorialDone = true)) { LocalDate(2027, 5, 20) }
        between.press("goals")
        between.press("goals:event")
        menuShot(between, "event-goals-tab-between")
    }
}
