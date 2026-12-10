package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.BossLooks
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Entity
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.floor

/**
 * BH-1204c-5: after a death in phase 2 or 3 of the Mecha Crow King's fight (10-5), he waits at his
 * spot again until the bird comes near. DESIGN.md: "The phase reached is the checkpoint ... he wakes
 * in that phase". While he waits, on screen, he should wear the suit of the phase he wakes in (dented
 * for phase 2, cracked for phase 3), not the undamaged phase-1 suit that swaps in one frame as he wakes.
 */
@RunWith(AndroidJUnit4::class)
class KingRespawnSuitRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = java.io.File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    private fun differing(a: IntArray, b: IntArray): Int {
        var n = 0
        for (i in a.indices) if (a[i] != b[i]) n++
        return n
    }

    /** The frame for [g] with no boss drawn (the renderer's own switch). */
    private fun withoutBoss(g: Game): Bitmap {
        renderer.drawBoss = false
        try {
            return draw(g)
        } finally {
            renderer.drawBoss = true
        }
    }

    /** The frame for [g] with the King drawn in suit [name] in his box: the renderer's frame without him, and that picture on it. */
    private fun withSuit(g: Game, king: Entity, name: String): IntArray {
        val bmp = withoutBoss(g)
        val box = g.bossBox(king)
        val look = BossLooks.of(EntityKind.CROW_KING)
        renderer.onAndroid(Canvas(bmp)) { c -> renderer.clock.sprite(c, renderer.clock.indexOf(name), look.left(box), look.bottom(box), look.width, look.height) }
        return pixels(bmp)
    }

    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)
    private fun camX(g: Game) = floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale

    /** Plays the real stage to the King's phase [reached] (0-based), dies there, and watches him wait and wake. */
    private fun waitingSuitAfterADeathIn(reached: Int) {
        val g = Game.stage("10-5")
        val bot = Autopilot()
        var n = 0
        while (!(g.phaseReached == reached && g.boss != null && !g.bossStaggering)) {
            check(n++ < 60 * 300 && g.phase != Phase.FINISHED) { "never reached phase ${reached + 1} (tick ${g.tick}, ${g.phase})" }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
        draw(g)
        val fighting = renderer.clock.drawn.filter { it.startsWith("king") }
        // The last heart is lost standing still under his attacks.
        n = 0
        while (g.phase != Phase.RESPAWNING) {
            check(n++ < 60 * 120) { "never died" }
            g.step(Input.NONE)
            renderer.onTick(g)
        }
        while (g.phase == Phase.RESPAWNING) {
            g.step(Input.NONE)
            renderer.onTick(g)
        }
        assertEquals("back at the arena's flag, running", Phase.RUNNING, g.phase)
        assertEquals("the phase reached is kept", reached, g.phaseReached)
        assertTrue("he waits at his spot again", g.boss == null)
        val king = g.level.entities.first { it.kind == EntityKind.CROW_KING }
        val look = BossLooks.of(EntityKind.CROW_KING)
        val right = "king${reached + 1}"

        // The first frame after the respawn, to the pixel: is he on screen, and in which suit?
        val wing = if ((g.tick / 10) % 2 == 1) "b" else "a"
        val first = draw(g)
        java.io.File(outDir, "king-waiting-after-phase${reached + 1}.png").outputStream().use { first.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val shown = pixels(first)
        val firstDrawn = renderer.clock.drawn.filter { it.startsWith("king") }
        val again = pixels(draw(g))
        val kingPixels = differing(shown, pixels(withoutBoss(g)))
        val fromPhase1 = differing(shown, withSuit(g, king, "king1$wing"))
        val fromRight = differing(shown, withSuit(g, king, right + wing))
        assertEquals("the same frame drawn twice is the same", 0, differing(shown, again))
        assertTrue("the waiting King is on screen ($kingPixels pixels of him)", kingPixels > 0)

        // Every frame until he wakes.
        var waiting = 0
        var onScreen = 0
        var wrong = 0
        val suits = sortedSetOf<String>()
        while (g.boss == null) {
            check(waiting < 60 * 60) { "he never woke" }
            draw(g)
            val drawn = renderer.clock.drawn.filter { it.startsWith("king") }
            val box = g.bossBox(king)
            val left = (look.left(box) - camX(g)) * scale
            val fullyOn = left >= 0f && left + look.width * scale <= 1920f
            waiting++
            if (fullyOn) {
                onScreen++
                suits += drawn
                if (drawn.none { it.startsWith(right) }) wrong++
            }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
        draw(g)
        val woke = renderer.clock.drawn.filter { it.startsWith("king") }
        assertEquals("he wakes in the phase reached", reached, g.bossPhase)
        assertTrue("awake he wears phase ${reached + 1}'s suit: $woke", woke.isNotEmpty() && woke.all { it.startsWith(right) })

        assertEquals(
            "After a death in phase ${reached + 1} (fighting he wore $fighting), the King waited $waiting frames, $onScreen of them " +
                "wholly on screen, wearing $suits (first frame $firstDrawn: $kingPixels pixels of him, $fromPhase1 pixels off the " +
                "phase-1 suit's frame, $fromRight pixels off the $right suit's frame), then woke wearing $woke. Frames on screen in the wrong suit",
            0, wrong,
        )
    }

    @Test
    fun afterADeathInPhase2TheWaitingKingWearsHisDentedSuit() = waitingSuitAfterADeathIn(1)

    @Test
    fun afterADeathInPhase3TheWaitingKingWearsHisCrackedSuit() = waitingSuitAfterADeathIn(2)
}
