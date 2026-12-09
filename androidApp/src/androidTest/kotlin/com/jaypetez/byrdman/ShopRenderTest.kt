package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.ByrdmanSprites
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Outfit
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.ShopKind
import com.jaypetez.byrdman.ui.ShopLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Frames of the shop (both tabs, buying, at 16:9 and 4:3), of the title and results in an outfit,
 * and of the bird in a stage wearing every hat and every skin, saved as PNGs (app files dir,
 * `frames/`) for a person to look at. The stage frames also check the bird and his hat are drawn
 * where they belong: feet on the ground, centred on the hitbox, the hat on top.
 */
@RunWith(AndroidJUnit4::class)
class ShopRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun colours(b: Bitmap): Int {
        val seen = HashSet<Int>()
        for (y in 0 until b.height step 6) for (x in 0 until b.width step 6) seen += b.getPixel(x, y)
        return seen.size
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun shot(menu: Menu, name: String, w: Int = 1920, h: Int = 1080): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), menu)
        save(bmp, name)
        return bmp
    }

    @Test
    fun shopEveryTabBuyingAndTheOutfitOnTitleAndResults() {
        for ((w, h, tag) in listOf(Triple(1920, 1080, ""), Triple(1440, 1080, "-4x3"))) {
            val p = Progress.decode("v=2;0-1=3;wallet=1200")
            val menu = Menu(Content.default, p)
            p.wardrobe.buy(ShopKind.SKIN.item("robin")!!, p.goals)
            p.wardrobe.equip(ShopKind.SKIN.item("robin")!!)
            p.wardrobe.buy(ShopKind.HAT.item("cap")!!, p.goals)
            menu.press("shop")
            menu.press("item:cardinal")
            assertTrue("shop skins", colours(shot(menu, "shop-skins$tag", w, h)) > 10)
            menu.press("shopAction")
            assertTrue("shop confirm", colours(shot(menu, "shop-confirm$tag", w, h)) > 10)
            menu.press("shop:hats")
            menu.press("item:cap")
            menu.press("shopAction")
            menu.press("item:crown")
            assertTrue("shop hats", colours(shot(menu, "shop-hats$tag", w, h)) > 10)
            menu.press("back")
            assertTrue("title", colours(shot(menu, "title-outfit$tag", w, h)) > 10)
            val g = Game.stage("0-1")
            val bot = Autopilot()
            while (g.phase != Phase.FINISHED) g.step(bot.decide(g))
            menu.finished(g.result!!)
            assertTrue("results", colours(shot(menu, "results-outfit$tag", w, h)) > 10)
        }
    }

    private fun render(g: Game, outfit: Outfit, player: Boolean = true): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.outfit = outfit
        renderer.drawPlayer = player
        try {
            renderer.draw(Canvas(bmp), g, demo = false)
        } finally {
            renderer.drawPlayer = true
        }
        return bmp
    }

    /** The box of the pixels that differ between [a] and [b], near the player (left, top, right, bottom), or null. */
    private fun diffBox(a: Bitmap, b: Bitmap): IntArray? {
        var minX = Int.MAX_VALUE; var maxX = -1; var minY = Int.MAX_VALUE; var maxY = -1
        for (y in 0 until a.height) for (x in 0 until 900) {
            if (a.getPixel(x, y) != b.getPixel(x, y)) {
                minX = minOf(minX, x); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y)
            }
        }
        return if (maxY < 0) null else intArrayOf(minX, minY, maxX + 1, maxY + 1)
    }

    /**
     * Draws [g] with Byrdman in [outfit], and checks:
     *  - every pixel of the bird and of the hat, at exactly the spot worked out from the plain frame
     *    ([BirdCheck.assertWorn]);
     *  - with the player against without: the bird stands on his feet, centred on his hitbox;
     *  - with the hat against the same skin bare-headed: everything that changed lies inside the
     *    hat's place (over the middle of the head, from the band above the eyes up), and reaches
     *    its top row, so the hat is neither shifted nor drawn anywhere else.
     */
    private fun assertDressedBird(g: Game, outfit: Outfit, name: String) {
        val with = render(g, outfit)
        save(with, name)
        assertEquals(outfit, renderer.lastDrawnOutfit)
        BirdCheck.assertWorn(with, g, outfit.skin, outfit.hat, name)

        val body = diffBox(with, render(g, outfit, player = false))
        assertTrue("$name: the player is drawn", body != null)
        val scale = with.height / 270f
        assertEquals("$name: feet on the ground line", with.height - g.player.y * scale, body!![3].toFloat(), 2f)
        val playerCentre = Config.PLAYER_SCREEN_X * scale + Config.PLAYER_W / 2 * scale
        assertEquals("$name: centred on the hitbox", playerCentre, (body[0] + body[2]) / 2f, 2 * scale + 1f)

        if (outfit.hat == Cosmetics.NO_HAT.id) return
        val hat = diffBox(with, render(g, outfit.copy(hat = Cosmetics.NO_HAT.id)))
        assertTrue("$name: the hat changes something", hat != null)
        val want = BirdCheck.hatBox(g, with.height, outfit.hat)
        val got = "(${hat!!.joinToString()}) want ($want)"
        assertTrue("$name: hat pixels only in the hat's place $got", hat[0] >= want.left - 1 && hat[1] >= want.top - 1 && hat[2] <= want.right + 1 && hat[3] <= want.bottom + 1)
        assertEquals("$name: hat's top edge $got", want.top, hat[1].toFloat(), 1.5f)
    }

    /** 0-1 started with a tap and run a little, back on the ground. */
    private fun running(): Game {
        val g = Game.stage("0-1")
        g.step(com.jaypetez.byrdman.core.Input.JUMP)
        var i = 0
        do g.step(com.jaypetez.byrdman.core.Input.NONE) while (!g.player.onGround || ++i < 20)
        return g
    }

    @Test
    fun theBirdInAStageWearingEveryHatAndEverySkin() {
        val g = Game.stage("0-1")
        // A few steps in: standing and running on the ground.
        repeat(30) { g.step(com.jaypetez.byrdman.core.Input.NONE) }
        assertTrue(g.player.onGround)
        try {
            for (hat in Cosmetics.ALL_HATS) assertDressedBird(g, Outfit("classic", hat.id), "hat-${hat.id}")
            for (skin in Cosmetics.SKINS) assertDressedBird(g, Outfit(skin.id, "tophat"), "skin-${skin.id}")
            // In the air and sliding too, every hat: it stays on the head.
            val jump = running()
            assertTrue(jump.player.onGround)
            jump.step(com.jaypetez.byrdman.core.Input.JUMP)
            repeat(3) { jump.step(com.jaypetez.byrdman.core.Input.JUMP) }
            assertTrue(!jump.player.onGround && jump.player.vy > 0f)
            assertEquals("jump", BirdCheck.frameOf(jump))
            val slide = running()
            slide.step(com.jaypetez.byrdman.core.Input.SLIDE)
            slide.step(com.jaypetez.byrdman.core.Input.SLIDE)
            assertTrue(slide.player.sliding)
            for (hat in Cosmetics.ALL_HATS.drop(1)) {
                assertDressedBird(jump, Outfit("golden", hat.id), "hat-${hat.id}-jump")
                assertDressedBird(slide, Outfit("raven", hat.id), "hat-${hat.id}-slide")
            }
        } finally {
            renderer.outfit = Outfit()
        }
        assertEquals(listOf("skins", "hats", "power-ups", "event", "feathers"), ShopLayout.TABS)
    }
}
