package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.StoreBrand
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.host.GameHost
import com.jaypetez.byrdman.ui.Events
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import kotlinx.datetime.LocalDate
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The App Store screenshots (#38; `store/listing.md`, "App Store screenshots"): six fixed scenes at the two
 * sizes App Store Connect asks for, played and laid out by the [GameHost] the iOS app runs, in those devices'
 * windows and safe areas, and drawn by [ReferenceBackend], which the app's Metal frames are checked against
 * (`GoldenScenes`, `iosApp`). No Mac and no simulator, and the same pixels every time.
 *
 * `./gradlew :engine:jvmTest --tests '*StoreShotsTest*' -PstoreShots` writes them to `build/store-shots/`.
 * The committed ones are in `store/screenshots/ios/`. A change to the game's look doesn't fail this: the store's
 * pictures are retaken when the owner wants, not with every change.
 */
class StoreShotsTest {
    /** [name] starts each file's name. Sizes and insets in pixels: what CI's simulators report, times [scale]. */
    private class Device(val name: String, val w: Int, val h: Int, val scale: Float, val side: Float, val bottom: Float)

    private val devices = listOf(
        Device("iphone-6.9", 2868, 1320, 3f, side = 62 * 3f, bottom = 20 * 3f),
        Device("ipad-13", 2752, 2064, 2f, side = 0f, bottom = 20 * 2f),
    )

    /** A player partway through the free worlds, as on Play's shots: the save is the one `store/listing.md` gives. */
    private fun host(d: Device): GameHost {
        val menu = Menu(Content.default, Progress.decode(save()), Settings(tutorialDone = true), { 0L }, { DATE })
        menu.setFullFlight(false, Entitlement.NONE, null)
        return GameHost(JvmImages, menu).also { it.layout(d.w, d.h, d.scale, d.side, 0f, d.side, d.bottom) }
    }

    private val shots: Map<String, (GameHost) -> Unit> = linkedMapOf(
        "01-meadows-jump" to { h -> h.startStage("1-1"); h.jumping(150) },
        "02-world-map" to { h ->
            h.pressId("play")
            while ((h.menu.screen as Screen.WorldMap).world > 1) h.pressId("prevWorld")
            h.step(30)
        },
        "03-giant-crow" to { h -> h.startStage("1-5", toBoss = true); h.fighting(150) },
        "04-woods-jump" to { h -> h.startStage("2-1"); h.jumping(400) },
        "05-shop-hats" to { h -> h.pressId("shop"); h.pressId("shop:hats"); h.step(30) },
        "06-title" to { h -> h.step(30) },
    )

    /** The autopilot plays [ticks]; it is off again for the picture, which would say DEMO. */
    private fun GameHost.autoplay(ticks: Int) {
        autopilotEnabled = true
        step(ticks)
        autopilotEnabled = false
    }

    /** The autopilot plays at least [ticks], then on to the top of its next jump of two tiles or more. */
    private fun GameHost.jumping(ticks: Int) {
        autoplay(ticks)
        var n = 0
        var ground = game.player.y
        do {
            if (game.player.onGround) ground = game.player.y
            val rising = game.player.vy > 0f
            autoplay(1)
            check(n++ < 3600) { "no jump in a minute" }
        } while (!rising || game.player.vy > 0f || game.player.onGround || game.player.y < ground + 2 * Config.TILE)
    }

    /** The autopilot plays at least [ticks], then on until the boss isn't drawn faded from a hit. */
    private fun GameHost.fighting(ticks: Int) {
        autoplay(ticks)
        var n = 0
        while (game.bossFlashing) {
            autoplay(1)
            check(n++ < 600) { "the boss is still faded after ten seconds" }
        }
        check(game.boss != null) { "no boss in the picture" }
    }

    private fun draw(d: Device, scene: (GameHost) -> Unit): BufferedImage {
        val brand = StoreBrand.current
        StoreBrand.current = StoreBrand.APP_STORE
        try {
            val h = host(d)
            scene(h)
            assertEquals(0f to 0f, h.bandOriginX to h.bandOriginY, "${d.name}: the game fills the screen, with no bars")
            h.draw()
            val argb = image(d, h)
            // App Store Connect takes no alpha channel.
            return BufferedImage(d.w, d.h, BufferedImage.TYPE_INT_RGB).also { out ->
                out.createGraphics().run { drawImage(argb, 0, 0, null); dispose() }
            }
        } finally {
            StoreBrand.current = brand
        }
    }

    /** What [h] last drew, as it fills [d]'s screen. */
    private fun image(d: Device, h: GameHost) = ReferenceBackend(d.w, d.h).apply { replay(h.canvas.list, h.bandScale) }.image

    @Test
    fun theWholeCanvasIsInThePicture() {
        // A square in the canvas's bottom right corner lands in the picture's: the iPhone's canvas is drawn shrunk.
        for (d in devices) {
            val h = host(d)
            h.draw()
            val w = h.canvas.list.width.toFloat()
            val ht = h.canvas.list.height.toFloat()
            h.canvas.drawRect(w - 20f, ht - 20f, w, ht, Paint().apply { color = MARK })
            val img = image(d, h)
            assertEquals(MARK, img.getRGB(d.w - 5, d.h - 5), "${d.name}: the corner")
            assertTrue(img.getRGB(d.w - 40, d.h - 40) != MARK, "${d.name}: inside the corner")
        }
    }

    @Test
    fun everyShotIsDrawnAtTheStoresSizes() {
        assertNull(Events.at(DATE), "$DATE is in a seasonal event")
        val out = System.getProperty("storeShots")?.let { File(it).apply { mkdirs() } }
        for (d in devices) {
            val seen = HashSet<Int>()
            for ((name, scene) in shots) {
                val img = draw(d, scene)
                val pixels = img.getRGB(0, 0, d.w, d.h, null, 0, d.w)
                assertTrue(seen.add(pixels.contentHashCode()), "${d.name}-$name is the same picture as another")
                assertTrue(pixels.toHashSet().size > 50, "${d.name}-$name is nearly blank")
                if (out != null) ImageIO.write(img, "png", File(out, "${d.name}-$name.png"))
            }
        }
    }

    @Test
    fun theCommittedShotsMeetTheAppStoresRules() {
        val dir = listOf(File(".."), File(".")).map { File(it, "store/screenshots/ios") }.first { it.isDirectory }
        val want = devices.flatMap { d -> shots.keys.map { "${d.name}-$it.png" to d } }.toMap()
        assertEquals(want.keys.sorted(), dir.list()!!.sorted(), "one file for each shot and size")
        for ((name, d) in want) {
            val img = ImageIO.read(File(dir, name))
            assertEquals(d.w to d.h, img.width to img.height, name)
            assertFalse(img.colorModel.hasAlpha(), "$name has alpha")
        }
    }

    private fun save(): String {
        val listing = listOf(File(".."), File(".")).map { File(it, "store/listing.md") }.first { it.isFile }.readText()
        return requireNotNull(Regex("`(v=15;endless=[^`]+)`").find(listing)) { "no save in listing.md" }.groupValues[1]
    }

    private companion object {
        /** The neutral day Play's title shot shows (`store/listing.md`). */
        val DATE = LocalDate(2026, 6, 1)
        const val MARK = 0xFFFF00FF.toInt()
    }
}
